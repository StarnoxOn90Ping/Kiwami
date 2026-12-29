package nox.kiwami.home

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.media.*
import nox.kiwami.navBarHeight
import nox.kiwami.ui.theme.Kiwami

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoveryFeed(feed: DiscoveryState) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val active = nox.kiwami.bottomBarOrNull?.layer == null && LocalLifecycleOwner.current.lifecycle.currentStateAsState().value == Lifecycle.State.RESUMED
    val pulse = nox.kiwami.ui.components.rememberShimmerPhase(nox.kiwami.ui.components.KiwamiMotion(active, 1.33f))
        ?: remember { mutableFloatStateOf(0f) }
    val colors = Kiwami.colors
    val inset = with(LocalDensity.current) { navBarHeight.toDp() }
    val showTop by remember { derivedStateOf { list.firstVisibleItemIndex > feed.rows.size + 2 } }
    PullToRefreshBox(isRefreshing = feed.refreshing, onRefresh = { feed.refresh() },
        modifier = Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(Modifier.fillMaxSize(), state = list,
            contentPadding = PaddingValues(bottom = 160.dp + inset)) {
            item("carousel") {
                DiscoveryCarousel(feed.trendingItems, feed.large, active && !list.isScrollInProgress)
            }
            item("actions") { Actions(feed) }
            items(feed.rows, key = { it.title }, contentType = { "shelf" }) { row ->
                ShelfRow(feed, row, pulse)
            }
            item("popular") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(stringResource(if (feed.anime) R.string.popular_anime else R.string.popular_manga),
                        color = colors.onSurface, fontFamily = cardSemi, fontSize = 18.sp)
                    if (Anilist.token != null) {
                        Row(Modifier.fillMaxWidth().clickable(enabled = !feed.loading) { feed.toggle(!feed.include) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.include_media_in_list), Modifier.weight(1f),
                                color = colors.onSurface, fontSize = 14.sp)
                            Switch(checked = feed.include, onCheckedChange = feed::toggle, enabled = !feed.loading,
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary))
                        }
                    }
                }
            }
            items(feed.popularItems, key = { it.key }, contentType = { "popularCard" }) { entry ->
                PopularCard(entry, feed.large, pulse)
            }
            item("more") {
                if (feed.more) {
                    Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                    LaunchedEffect(active, feed.popularItems.size) {
                        if (active) feed.nextPage()
                    }
                }
            }
        }
        AnimatedVisibility(showTop, Modifier.align(Alignment.BottomCenter).padding(bottom = inset + 104.dp)) {
            IconButton(onClick = { scope.launch {
                if (list.firstVisibleItemIndex > 4) list.scrollToItem(4)
                list.animateScrollToItem(0)
            } }, modifier = Modifier.background(colors.background, CircleShape)) {
                Icon(painterResource(R.drawable.ic_round_arrow_back_ios_new_24),
                    stringResource(R.string.discovery_scroll_top), Modifier.rotate(90f), tint = colors.onSurface)
            }
        }
    }
}

@Composable
private fun ShelfRow(feed: DiscoveryState, row: DiscoveryRow, pulse: State<Float>?) {
    val entries = row.items
    if (entries != null && entries.isEmpty() && row.title == R.string.updated) return
    val colors = Kiwami.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(row.title), Modifier.weight(1f), color = colors.onSurface,
                fontFamily = cardSemi, fontSize = 18.sp)
            Text(stringResource(R.string.see_all), Modifier.clickable(enabled = !entries.isNullOrEmpty()) {
                feed.seeAll(row)
            }.padding(vertical = 12.dp), color = colors.primary, fontSize = 13.sp)
        }
        if (entries == null) {
            Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        } else {
            LazyRow(Modifier.fillMaxWidth().heightIn(min = 250.dp), contentPadding = PaddingValues(horizontal = 20.dp)) {
                items(entries, key = { it.key }, contentType = { "poster" }) { HomeTile(it, feed.cards, pulse, panel = true) }
            }
        }
    }
}

@Composable
internal fun PopularCard(entry: HomeEntry, cards: MediaCardActions, pulse: State<Float>?, panel: Boolean = true) {
    val info = remember(entry) { cards.cardInfo(entry.media) }
    val cover = rememberHomeBitmap(cards, entry.media.cover, 108.dp, 160.dp)
    val banner = rememberHomeBitmap(cards, info.banner, 110.dp, 110.dp, blurred = true)
    LargeCard(info, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(28.dp)).combinedClickable(
            onClick = { cards.openBitmapCard(entry.media, cover.value, fromHome = panel) },
            onLongClick = { cards.editCard(entry.media) }
        ), { HomeImage(cover, it) }, pulse) {
        HomeImage(banner, Modifier.fillMaxWidth().height(152.dp))
    }
}

@Composable
private fun Actions(feed: DiscoveryState) {
    val colors = Kiwami.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (feed.anime) {
                BoxWithConstraints(Modifier.weight(1f).height(48.dp).background(colors.surface, CircleShape)
                    .border(1.dp, colors.divider, CircleShape).padding(4.dp)) {
                    val step = maxWidth / 9
                    val offset by animateDpAsState(step * listOf(0, 3, 7)[feed.season], label = "Season position")
                    val width by animateDpAsState(step * listOf(3, 4, 2)[feed.season], label = "Season size")
                    Box(Modifier.offset(x = offset).width(width).fillMaxHeight().background(colors.primary, CircleShape))
                    Row(Modifier.fillMaxSize()) {
                        listOf(R.string.previous_season_short, R.string.this_season, R.string.next_season_short)
                            .forEachIndexed { index, title ->
                                Box(Modifier.weight(listOf(3f, 4f, 2f)[index]).fillMaxHeight().clip(CircleShape)
                                    .combinedClickable(onClick = { feed.select(index) }, onLongClick = { feed.search(index) }),
                                    contentAlignment = Alignment.Center) {
                                    Text(stringResource(title), color = if (feed.season == index) colors.onPrimary else colors.onSurfaceVariant,
                                        fontFamily = cardBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                    }
                }
            }
            Row(Modifier.then(if (feed.anime) Modifier.size(48.dp) else Modifier.fillMaxWidth().height(48.dp))
                .clip(CircleShape).background(colors.surface).clickable { feed.search() },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_round_search_24), stringResource(R.string.search),
                    Modifier.size(22.dp), tint = colors.primary)
                if (!feed.anime) Text(stringResource(R.string.search_manga), Modifier.padding(start = 10.dp),
                    color = colors.onSurfaceVariant, fontSize = 15.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val base = "https://s4.anilist.co/file/anilistcdn/media/"
            Shortcut(feed, R.string.genres, R.drawable.ic_round_filter_list_24,
                base + if (feed.anime) "anime/banner/16498-8jpFCOcDmneX.jpg" else "manga/banner/105778-wk5qQ7zAaTGl.jpg") {
                feed.host.startActivity(Intent(feed.host, GenreActivity::class.java).putExtra("type", feed.type))
            }
            if (feed.anime) {
                Shortcut(feed, R.string.release_calendar, R.drawable.ic_round_calendar_today_24,
                    base + "anime/banner/30002-3TuoSMl20fUX.jpg") {
                    feed.host.startActivity(Intent(feed.host, CalendarActivity::class.java))
                }
            } else {
                Shortcut(feed, R.string.top_score, R.drawable.ic_round_star_24,
                    base + "manga/banner/30002-3TuoSMl20fUX.jpg") { feed.search(top = true) }
            }
        }
    }
}

@Composable
private fun RowScope.Shortcut(feed: DiscoveryState, label: Int, icon: Int, url: String, action: () -> Unit) {
    val image = rememberHomeBitmap(feed.cards, url, 180.dp, 68.dp)
    val colors = Kiwami.colors
    Box(Modifier.weight(1f).height(68.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = action),
        contentAlignment = Alignment.Center) {
        HomeImage(image, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(colors.background.copy(alpha = .6f)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = colors.onSurface)
            Text(stringResource(label), Modifier.padding(start = 6.dp), fontFamily = cardSemi,
                color = colors.onSurface, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
