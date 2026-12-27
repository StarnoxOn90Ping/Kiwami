package nox.kiwami.home

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.initActivity
import nox.kiwami.media.LargeCard
import nox.kiwami.media.Media
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.cardBold
import nox.kiwami.media.user.ListViewModel
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.themes.ThemeManager
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.ui.theme.KiwamiTheme

class HomeLibraryActivity : AppCompatActivity() {
    internal var child by mutableStateOf<HomeLayer?>(null)
    private val model: ListViewModel by viewModels()
    private val anime by lazy { intent.getBooleanExtra("anime", true) }
    private var lists by mutableStateOf<Map<String, List<Media>>>(emptyMap(), neverEqualPolicy())
    private var loading by mutableStateOf(true)
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        val cards = MediaAdaptor(0, null, this, true)
        model.getLists().observe(this) { lists = it.orEmpty() }
        val live = Refresh.activity.getOrPut(hashCode()) { MutableLiveData(true) }
        live.observe(this) { if (it) reload() }
        val root = ComposeView(this)
        setContentView(root)
        root.setContent {
            KiwamiTheme {
                HomePanel {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val progress = child?.progress ?: 0f
                        scaleX = 1f - progress * .055f
                        scaleY = scaleX
                    }) { Library(cards) }
                }
            }
        }
    }

    private fun reload(order: String? = null) {
        request?.cancel()
        loading = true
        val user = intent.getIntExtra("userId", 0)
        request = lifecycleScope.launch {
            withContext(Dispatchers.IO) { model.loadLists(anime, user, order) }
            loading = false
            Refresh.activity[hashCode()]?.postValue(false)
        }
    }

    override fun onDestroy() {
        Refresh.activity.remove(hashCode())
        super.onDestroy()
    }

    @Composable
    private fun Library(cards: MediaAdaptor) {
        val colors = Kiwami.colors
        val title = stringResource(if (anime) R.string.anime_list else R.string.manga_list)
        val owner = intent.getStringExtra("username")?.takeIf { it.isNotBlank() }
        var searching by rememberSaveable { mutableStateOf(false) }
        var query by rememberSaveable { mutableStateOf("") }
        var menu by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        val groups = lists
        val names = remember(groups) { groups.keys.toList() }
        val pager = rememberPagerState { names.size }
        val categories = rememberLazyListState()
        val labels = stringArrayResource(R.array.keys)
        val defaults = remember { listOf("Reading", "Watching", "Completed", "Paused", "Dropped",
            "Planning", "Favourites", "Rewatching", "Rereading", "All") }
        val grid = remember { PrefManager.getVal<Boolean>(PrefName.ListGrid) }
        LaunchedEffect(pager.currentPage, names.size) {
            if (pager.currentPage in names.indices) categories.animateScrollToItem(pager.currentPage)
        }
        Column(Modifier.fillMaxSize().background(colors.background).navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onBackPressedDispatcher.onBackPressed() }) {
                    Icon(painterResource(R.drawable.ic_round_close_24), stringResource(R.string.close), tint = colors.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, color = colors.onSurface, fontSize = 21.sp, fontFamily = cardBold, maxLines = 1)
                    if (owner != null) Text(owner, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = {
                    searching = !searching
                    if (!searching) query = ""
                }) {
                    Icon(painterResource(R.drawable.ic_round_search_24), stringResource(R.string.search), tint = colors.onSurface)
                }
                IconButton(onClick = {
                    names.getOrNull(pager.currentPage)?.let { groups[it] }?.filter { matches(it, query) }
                        ?.randomOrNull()?.let { cards.openBitmapCard(it, null, fromHome = true) }
                }) {
                    Icon(painterResource(R.drawable.ic_shuffle_24), stringResource(R.string.random_selection), tint = colors.primary)
                }
            }
            if (searching) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = true, label = { Text(stringResource(R.string.search)) })
            Row(Modifier.padding(horizontal = 12.dp)) {
                TextButton(onClick = { menu = R.string.sort }) { Text(stringResource(R.string.sort), color = colors.primary) }
                TextButton(onClick = { menu = R.string.filter }) { Text(stringResource(R.string.filter), color = colors.primary) }
                TextButton(onClick = { reload() }) { Text(stringResource(R.string.refresh), color = colors.primary) }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.primary)
            LazyRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), state = categories,
                contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(names.size) { i ->
                    val name = names[i]
                    val text = labels.getOrNull(defaults.indexOf(name)) ?: name
                    val active = pager.currentPage == i
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(i) } },
                        modifier = Modifier.background(if (active) colors.primary else colors.card, RoundedCornerShape(14.dp))) {
                        Text("$text (${groups[name]?.size ?: 0})", color = if (active) colors.onPrimary else colors.onSurface)
                    }
                }
            }
            if (!loading && names.isEmpty()) EmptyLibrary()
            if (names.isNotEmpty()) HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val rows = groups[names[page]].orEmpty()
                val filtered by produceState<List<Media>>(if (query.isBlank()) rows else emptyList(), rows, query) {
                    value = if (query.isBlank()) rows else withContext(Dispatchers.Default) { rows.filter { matches(it, query) } }
                }
                val entries = remember(filtered) { filtered.mapIndexed { i, item ->
                    HomeEntry((item.id.toLong() shl 32) or i.toLong(), item)
                } }
                if (entries.isEmpty()) EmptyLibrary()
                else LazyVerticalGrid(if (grid) GridCells.Adaptive(114.dp) else GridCells.Fixed(1),
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries.size, key = { entries[it].key }) { index ->
                        val entry = entries[index]
                        if (grid) HomeTile(entry, cards, null, fromHome = true)
                        else WideTile(entry, cards)
                    }
                }
            }
        }
        if (menu != 0) Options(menu, { menu = it })
    }

    private fun matches(media: Media, text: String) = text.isBlank() ||
        media.userPreferredName.contains(text, true) || media.nameRomaji.contains(text, true) ||
        media.name?.contains(text, true) == true || media.synonyms.any { it.contains(text, true) }

    @Composable
    private fun EmptyLibrary() {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.home_empty_title), color = Kiwami.colors.onSurface)
        }
    }

    @Composable
    private fun WideTile(entry: HomeEntry, cards: MediaAdaptor) {
        val media = entry.media
        val info = remember(entry) { cards.cardInfo(media) }
        val art = remember { HomeArt() }
        val cover = rememberHomeBitmap(cards, media.cover, 108.dp, 160.dp)
        val banner = rememberHomeBitmap(cards, info.banner, 360.dp, 152.dp, blurred = true)
        LargeCard(info, Modifier.fillMaxWidth().combinedClickable(
            onClick = { cards.openBitmapCard(media, cover.value, fromHome = true, art = art.capture(cover.value)) },
            onLongClick = { cards.editCard(media) }),
            { HomeImage(cover, it.onGloballyPositioned { coords -> art.coordinates = coords }) },
            { HomeImage(banner, Modifier.fillMaxWidth().height(152.dp)) })
    }

    @Composable
    private fun Options(menu: Int, change: (Int) -> Unit) {
        val sorts = listOf(R.string.sort_by_score, R.string.sort_by_title, R.string.sort_by_release_date, R.string.sort_by_last_updated)
        val choices = when (menu) {
            R.string.sort -> sorts.map { stringResource(it) }
            R.string.filter -> listOf(stringResource(R.string.all), stringResource(R.string.genres), stringResource(R.string.tags))
            else -> remember(menu) { if (menu == R.string.genres) model.getAllGenres() else model.getAllTags() }
        }
        AlertDialog(onDismissRequest = { change(0) }, containerColor = Kiwami.colors.surface,
            title = { Text(stringResource(menu), color = Kiwami.colors.onSurface) },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(choices.size) { i ->
                        TextButton(onClick = {
                            when (menu) {
                                R.string.sort -> {
                                    val order = listOf("score", "title", "release", "updatedAt")[i]
                                    PrefManager.setVal(if (anime) PrefName.AnimeListSortOrder else PrefName.MangaListSortOrder, order)
                                    reload(order)
                                }
                                R.string.filter -> if (i == 0) model.unfilterLists() else {
                                    change(if (i == 1) R.string.genres else R.string.tags)
                                    return@TextButton
                                }
                                R.string.genres -> model.filterLists(choices[i])
                                else -> model.filterListsByTag(choices[i])
                            }
                            change(0)
                        }, modifier = Modifier.fillMaxWidth()) { Text(choices[i], color = Kiwami.colors.primary) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { change(0) }) { Text(stringResource(R.string.close)) } })
    }
}
