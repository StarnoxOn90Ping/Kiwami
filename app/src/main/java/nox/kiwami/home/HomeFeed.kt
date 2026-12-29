package nox.kiwami.home

import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import nox.kiwami.ui.components.KiwamiMotion
import nox.kiwami.ui.components.rememberShimmerPhase
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.bottomBarOrNull
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.media.*
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.ui.components.KiwamiSkeleton
import nox.kiwami.ui.theme.Kiwami

internal class HomeEntry(val key: Long, val media: Media)

internal class HomeShelf(
    val index: Int,
    val title: Int,
    source: LiveData<ArrayList<Media>>,
    owner: LifecycleOwner
) {
    var entries by mutableStateOf<List<HomeEntry>?>(null)
        private set

    init {
        source.observe(owner) { list ->
            if (list != null) {
                val occurrences = HashMap<Int, Int>()
                entries = list.map { media ->
                    val occurrence = occurrences[media.id] ?: 0
                    occurrences[media.id] = occurrence + 1
                    HomeEntry((media.id.toLong() shl 32) or occurrence.toLong(), media)
                }
            }
        }
    }
}

internal class HomeFeedState(
    private val model: AnilistHomeViewModel,
    private val owner: LifecycleOwner,
    private val activity: FragmentActivity
) {
    val cards = MediaCardActions(activity, 0)
    val hidden = HomeShelf(-1, R.string.hidden, model.getHidden(), owner)
    private val shelves = listOf(
        HomeShelf(0, R.string.continue_watching, model.getAnimeContinue(), owner),
        HomeShelf(1, R.string.fav_anime, model.getAnimeFav(), owner),
        HomeShelf(2, R.string.planned_anime, model.getAnimePlanned(), owner),
        HomeShelf(3, R.string.continue_reading, model.getMangaContinue(), owner),
        HomeShelf(4, R.string.fav_manga, model.getMangaFav(), owner),
        HomeShelf(5, R.string.planned_manga, model.getMangaPlanned(), owner),
        HomeShelf(6, R.string.recommended, model.getRecommendation(), owner),
        HomeShelf(8, R.string.missing_sequels, model.getMissingSequels(), owner)
    ).associateBy { it.index }
    var visible by mutableStateOf<List<HomeShelf>>(emptyList())
        private set
    var showHidden by mutableStateOf(false)
    var empty by mutableStateOf(false)
        private set

    init {
        refreshLayout()
    }

    fun refreshLayout() {
        val flags = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout)
        val order = PrefManager.getVal<List<Int>>(PrefName.HomeLayoutOrder)
        val connected = TrackerAccounts.anilistConnected
        val trackerOnly = setOf(1, 4, 8)
        visible = (order + shelves.keys).distinct().mapNotNull { index ->
            shelves[index]?.takeIf {
                flags.getOrElse(index) { true } && (connected || index !in trackerOnly)
            }
        }
        empty = visible.isEmpty() && !flags.getOrElse(9) { true } &&
            !(connected && flags.getOrElse(7) { true })
    }

    fun toggleHidden() {
        if (hidden.entries.isNullOrEmpty()) snackString(activity.getString(R.string.no_hidden_items))
        else showHidden = !showHidden
    }

    fun more(shelf: HomeShelf) {
        val items = shelf.entries ?: return
        if (items.isEmpty()) return
        MediaListViewActivity.passedMedia = items.mapTo(ArrayList()) { it.media }
        val intent = Intent(activity, MediaListViewActivity::class.java)
            .putExtra("title", activity.getString(shelf.title))
        if (shelf.index == 6) {
            intent.putExtra("type", "RECOMMENDED").putExtra("page", model.recommendationPage)
        }
        activity.startActivity(intent)
    }

    fun nextPage() {
        if (model.recommendationHasNextPage && !model.recommendationLoading) {
            owner.lifecycleScope.launch(Dispatchers.IO) { model.loadMoreRecommendations() }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun HomeFeed(
    header: HomeHeaderState,
    feed: HomeFeedState,
    bottomInset: Int,
    refresh: () -> Unit
) {
    val scroll = rememberLazyListState()
    val exposed = nox.kiwami.bottomBarOrNull?.layer == null
    val pulse = rememberShimmerPhase(KiwamiMotion(exposed, 1.33f)) ?: remember { mutableFloatStateOf(0f) }
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value == Lifecycle.State.RESUMED
    LaunchedEffect(scroll, resumed) {
        if (resumed) feed.refreshLayout()
    }
    LaunchedEffect(scroll, resumed) {
        if (!resumed) return@LaunchedEffect
        snapshotFlow { scroll.canScrollBackward && !scroll.canScrollForward }
            .distinctUntilChanged().collect { end ->
                bottomBarOrNull?.atEnd = end
            }
    }
    LaunchedEffect(feed.showHidden) {
        if (feed.showHidden && scroll.firstVisibleItemIndex > 1) scroll.scrollToItem(1)
    }
    val heroLimit = with(LocalDensity.current) { 285.dp.roundToPx() }
    val heroVisible by remember(scroll, heroLimit) {
        derivedStateOf { scroll.firstVisibleItemIndex == 0 && scroll.firstVisibleItemScrollOffset < heroLimit }
    }
    val sections = feed.visible
    if (resumed && exposed && heroVisible && !scroll.isScrollInProgress) {
        val first = sections.firstOrNull()?.entries?.firstOrNull()?.media
        WarmDetailBanner(feed.cards, first?.banner, first?.id)
    }
    val storyAnchor = sections.firstOrNull { it.index == 3 } ?: sections.getOrNull(1) ?: sections.firstOrNull()
    val visible by remember { derivedStateOf { scroll.firstVisibleItemIndex == 0 } }
    PullToRefreshBox(isRefreshing = header.refreshing, onRefresh = refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = scroll,
            contentPadding = PaddingValues(bottom = 128.dp + with(LocalDensity.current) { bottomInset.toDp() })
        ) {
            item(key = "profile", contentType = "profile") {
                HomeHeader(header, feed.cards, exposed && resumed && visible, scroll.isScrollInProgress || !heroVisible)
            }
            if (feed.showHidden && !feed.hidden.entries.isNullOrEmpty()) {
                item(key = -1, contentType = "shelf") { Shelf(feed.hidden, feed, pulse) }
            }
            items(sections, key = { it.index }, contentType = { "shelf" }) { shelf ->
                Shelf(shelf, feed, pulse)
                if (shelf === storyAnchor) {
                    HomeSlot(header, feed.cards, friendsOnly = true)
                }
            }
            if (feed.empty) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyLogo()
                        Text(stringResource(R.string.app_name), color = Kiwami.colors.primary, fontSize = 64.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Shelf(shelf: HomeShelf, feed: HomeFeedState, pulse: State<Float>?) {
    val entries = shelf.entries
    val colors = Kiwami.colors
    val scroll = rememberLazyListState()
    val toggle = if (shelf.index == 0 || shelf.index == -1) {
        Modifier.combinedClickable(onClick = {}, onLongClick = { feed.toggleHidden() })
    } else Modifier
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(4.dp, 19.dp).background(colors.primary, RoundedCornerShape(2.dp)))
            Text(stringResource(shelf.title), Modifier.weight(1f).then(toggle).padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
                color = colors.onSurface, fontFamily = cardSemi, fontSize = 17.5.sp)
            Text(stringResource(R.string.see_all), Modifier.clickable(enabled = !entries.isNullOrEmpty()) {
                feed.more(shelf)
            }.padding(vertical = 10.dp), style = Kiwami.typography.body, color = colors.primary, fontSize = 12.5.sp)
        }
        when {
            entries == null -> Row(Modifier.padding(start = 20.dp)) {
                repeat(6) {
                    Column(Modifier.width(114.dp).padding(6.dp)) {
                        KiwamiSkeleton(null, Modifier.size(102.dp, 154.dp))
                        KiwamiSkeleton(null, Modifier.padding(top = 10.dp).width(102.dp).height(12.dp))
                        KiwamiSkeleton(null, Modifier.padding(top = 6.dp).width(54.dp).height(8.dp))
                    }
                }
            }
            entries.isEmpty() -> EmptyShelf(shelf.index)
            else -> {
                LazyRow(state = scroll, contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.fillMaxWidth()) {
                    items(entries, key = { it.key }, contentType = { "media" }) { entry ->
                        HomeTile(entry, feed.cards, pulse, fromHome = true)
                    }
                }
                if (shelf.index == 6 && LocalLifecycleOwner.current.lifecycle.currentStateAsState().value == Lifecycle.State.RESUMED) {
                    LaunchedEffect(scroll, entries.size) {
                        snapshotFlow { scroll.layoutInfo.visibleItemsInfo.lastOrNull()?.index == entries.lastIndex }
                            .collect { if (it) feed.nextPage() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeTile(entry: HomeEntry, cards: MediaCardActions, pulse: State<Float>?, fromHome: Boolean = false, panel: Boolean = fromHome) {
    val info = remember(entry) { cards.cardInfo(entry.media) }
    val image = rememberHomeBitmap(cards, entry.media.cover, 102.dp, 154.dp)
    var lastClick by remember(entry.key) { mutableLongStateOf(-1000L) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) .97f else 1f, tween(105), label = "Card press")
    CompactCard(info, Modifier.width(114.dp).graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }.combinedClickable(
        interactionSource = interaction,
        indication = null,
        onClick = {
            val now = SystemClock.elapsedRealtime()
            if (now - lastClick >= 1000L) {
                lastClick = now
                cards.openBitmapCard(entry.media, image.value, panel)
            }
        },
        onLongClick = { cards.editCard(entry.media) }
    ), pulse, home = fromHome) { frame ->
        HomeImage(image, frame)
    }
}

@Composable
private fun EmptyShelf(index: Int) {
    val colors = Kiwami.colors
    val message = when (index) {
        1, 4 -> R.string.empty_fav
        6 -> R.string.get_recommendations
        8 -> R.string.no_missing_sequels
        else -> null
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        if (message != null) {
            Text(stringResource(message), color = colors.onSurfaceVariant, style = Kiwami.typography.body)
        } else {
            val anime = index < 3
            Row(Modifier.fillMaxWidth().background(colors.card, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (anime) R.drawable.ic_round_movie_filter_24 else R.drawable.ic_round_import_contacts_24),
                    null, Modifier.size(28.dp), tint = colors.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(stringResource(R.string.home_empty_title), color = colors.onSurface, fontFamily = cardBold, fontSize = 15.sp)
                    Text(stringResource(R.string.home_empty_subtitle), color = colors.onSurfaceVariant, fontSize = 12.sp)
                }
                OutlinedButton(onClick = { bottomBarOrNull?.selectTabAt(if (anime) 0 else 2) }) {
                    Text(stringResource(if (anime) R.string.browse_anime else R.string.browse_manga),
                        color = colors.primary, fontSize = 12.sp)
                }
            }
        }
    }
}
