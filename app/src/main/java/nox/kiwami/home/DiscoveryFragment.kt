package nox.kiwami.home

import android.content.Intent
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.connections.anilist.*
import nox.kiwami.media.*
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.ui.theme.KiwamiTheme

private fun List<Media>.entries(): List<HomeEntry> {
    val seen = HashMap<Int, Int>()
    return map {
        val n = seen[it.id] ?: 0
        seen[it.id] = n + 1
        HomeEntry((it.id.toLong() shl 32) or n.toLong(), it)
    }
}

internal class DiscoveryRow(val title: Int, source: LiveData<MutableList<Media>>, owner: LifecycleOwner) {
    var items by mutableStateOf<List<HomeEntry>?>(null)
        private set
    init {
        source.observe(owner) { if (it != null) items = it.entries() }
    }
}

internal class DiscoveryState(
    val host: FragmentActivity,
    owner: LifecycleOwner,
    val anime: Boolean,
    val rows: List<DiscoveryRow>,
    trending: LiveData<MutableList<Media>>,
    popular: LiveData<AniMangaSearchResults?>,
    private val results: AniMangaSearchResults,
    private val accept: (AniMangaSearchResults) -> Boolean,
    private val loadAll: suspend (Boolean, Boolean) -> Unit,
    private val loadPopular: suspend (Boolean) -> Unit,
    private val next: suspend () -> Unit,
    private val seasonIndex: () -> Int,
    private val changeSeason: suspend (Int) -> Unit
) {
    val cards = MediaAdaptor(0, null, host)
    val large = MediaAdaptor(1, null, host)
    val type = if (anime) "ANIME" else "MANGA"
    private val pref = if (anime) PrefName.PopularAnimeList else PrefName.PopularMangaList
    private val scope = owner.lifecycleScope
    private var request: Job? = null
    private var seasons: Job? = null
    var include by mutableStateOf(PrefManager.getVal<Boolean>(pref))
        private set
    var season by mutableIntStateOf(seasonIndex())
        private set
    var trendingItems by mutableStateOf(emptyList<HomeEntry>())
        private set
    var popularItems by mutableStateOf(results.results.entries())
        private set
    var more by mutableStateOf(results.hasNextPage)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set

    init {
        trending.observe(owner) {
            if (it != null) {
                season = seasonIndex()
                trendingItems = it.entries()
            }
        }
        popular.observe(owner) { page ->
            if (page != null && accept(page)) {
                if (page.page == 1) results.results.clear()
                results.results.addAll(page.results)
                results.onList = page.onList
                results.hasNextPage = page.hasNextPage
                results.page = page.page
                popularItems = results.results.entries()
                more = page.hasNextPage && page.results.isNotEmpty()
                if (!page.hasNextPage) snackString(host.getString(R.string.jobless_message))
            }
        }
    }

    fun refresh(pull: Boolean = true, done: () -> Unit = {}) {
        if (refreshing) return
        request?.cancel()
        seasons?.cancel()
        refreshing = pull
        loading = true
        val onList = include
        request = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    Anilist.userid = PrefManager.getNullableVal<String>(PrefName.AnilistUserId, null)?.toIntOrNull()
                    getUserId(host) {}
                    loadAll(onList, pull)
                }
                done()
            } finally {
                refreshing = false
                loading = false
            }
        }
    }

    fun toggle(value: Boolean) {
        if (loading || refreshing || value == include) return
        include = value
        PrefManager.setVal(pref, value)
        loading = true
        request = scope.launch {
            try {
                withContext(Dispatchers.IO) { loadPopular(value) }
            } finally {
                loading = false
            }
        }
    }

    fun nextPage() {
        if (loading || !more || popularItems.isEmpty()) return
        loading = true
        request = scope.launch {
            try {
                withContext(Dispatchers.IO) { next() }
            } finally {
                loading = false
            }
        }
    }

    fun select(index: Int) {
        if (index == season) return
        season = index
        seasons?.cancel()
        seasons = scope.launch(Dispatchers.IO) { changeSeason(index) }
    }

    fun search(index: Int? = null, top: Boolean = false) {
        val intent = Intent(host, SearchActivity::class.java).putExtra("type", type)
        if (index != null) {
            val (name, year) = Anilist.currentSeasons[index]
            intent.putExtra("season", name).putExtra("seasonYear", year.toString()).putExtra("search", true)
        }
        if (top) intent.putExtra("sortBy", Anilist.sortBy[0]).putExtra("search", true)
        host.startActivity(intent)
    }

    fun seeAll(row: DiscoveryRow) {
        MediaListViewActivity.passedMedia = row.items.orEmpty().mapTo(ArrayList()) { it.media }
        host.startActivity(Intent(host, MediaListViewActivity::class.java).putExtra("title", host.getString(row.title)))
    }
}

abstract class DiscoveryFragment : Fragment() {
    internal abstract fun state(): DiscoveryState
    protected abstract val loaded: Boolean
    protected abstract val screenId: Int

    override fun onCreateView(inflater: android.view.LayoutInflater, container: android.view.ViewGroup?,
                              savedInstanceState: android.os.Bundle?) = ComposeView(requireContext()).apply {
        id = screenId
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    }

    override fun onViewCreated(view: View, savedInstanceState: android.os.Bundle?) {
        val feed = state()
        val refresh = Refresh.activity.getOrPut(hashCode()) { MutableLiveData(false) }
        refresh.observe(viewLifecycleOwner) {
            if (it) feed.refresh(false) { refresh.value = false }
        }
        (view as ComposeView).setContent {
            KiwamiTheme { DiscoveryFeed(feed) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!loaded) Refresh.activity[hashCode()]?.value = true
    }

    override fun onDestroyView() {
        Refresh.activity.remove(hashCode())
        super.onDestroyView()
    }
}
