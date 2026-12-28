package nox.kiwami.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import nox.kiwami.R
import nox.kiwami.home.streak.CardFirePainter
import nox.kiwami.home.streak.StreakManager
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.cardBold
import nox.kiwami.media.cardSemi
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.ui.theme.Kiwami

private class FireStyle(snapshot: StreakManager.Snapshot) {
    val show = PrefManager.getVal<Boolean>(PrefName.StreakShow)
    val lines = PrefManager.getVal<Boolean>(PrefName.StreakLines)
    val animated = PrefManager.getVal<Boolean>(PrefName.StreakFireAnimated) && ValueAnimator.areAnimatorsEnabled()
    val sparks = PrefManager.getVal<Boolean>(PrefName.StreakSparks)
    val stage = StreakManager.stageOf(snapshot.count)
    val buttons = show && stage >= StreakManager.BUTTON_FIRE_STAGE && PrefManager.getVal<Boolean>(PrefName.StreakButtonFire)
    val dim = when (snapshot.status) {
        StreakManager.Status.ACTIVE -> 0f
        StreakManager.Status.GRACE, StreakManager.Status.AT_RISK -> .45f
        else -> 1f
    }
}

@Composable
internal fun HomeHeader(state: HomeHeaderState, cards: MediaAdaptor, visible: Boolean, scrolling: Boolean) {
    val colors = Kiwami.colors
    val style = remember(state.streak, visible) { FireStyle(state.streak) }
    val frame = remember { mutableLongStateOf(0L) }
    val running = visible && !scrolling && ValueAnimator.areAnimatorsEnabled() &&
        androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val page = state.pill.page
    val animate = running && (page != null || style.show && style.animated)
    LaunchedEffect(animate) {
        if (animate) while (isActive) {
            withFrameMillis { time ->
                if (time - frame.longValue >= 32) frame.longValue = time
            }
        }
    }
    LaunchedEffect(visible) {
        if (visible) while (isActive) {
            delay(1000)
            state.pill.tick()
        }
    }
    val width = LocalConfiguration.current.screenWidthDp.dp
    val inset = with(LocalDensity.current) { statusBarHeight.toDp() }
    val intro = remember(state) { Animatable(if (state.introPlayed) 1f else 0f) }
    LaunchedEffect(state) {
        if (!state.introPlayed) {
            state.introPlayed = true
            intro.animateTo(1f, tween(420))
        }
    }
    Column {
        Box(Modifier.fillMaxWidth()) {
            Column {
                CinematicContinue(state, cards, width, inset, running)
                if (state.showLists) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (index in 0..1) {
                            val url = state.listImages.getOrNull(index) ?: if (index == 0)
                                "https://bit.ly/31bsIHq" else "https://bit.ly/2ZGfcuG"
                            val image = rememberHomeBitmap(cards, url, width / 2, 60.dp)
                            val shape = RoundedCornerShape(16.dp)
                            Box(Modifier.weight(1f).height(60.dp)) {
                                Box(Modifier.fillMaxSize().clip(shape).background(colors.card)
                                    .clickable { state.openList(index == 0) }, contentAlignment = Alignment.Center) {
                                    HomeImage(image, Modifier.matchParentSize())
                                    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
                                        colors.surface, colors.surface.copy(alpha = .85f), colors.surface.copy(alpha = .24f)))))
                                    Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp)) {
                                        Text(stringResource(if (index == 0) R.string.anime_list else R.string.manga_list),
                                            color = colors.onSurface, fontFamily = cardBold, fontSize = 14.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val count = if (index == 0) state.counts.first else state.counts.second
                                        Text(stringResource(if (index == 0) R.string.home_watching_count else R.string.home_reading_count, count),
                                            color = colors.onSurface, fontFamily = cardSemi, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                                if (style.buttons) ButtonFire(style, frame, scrolling, Modifier.matchParentSize())
                            }
                        }
                    }
                }
                if (page != null) Announcement(state.pill, page, frame, running)
                Spacer(Modifier.height(16.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = inset + 10.dp, start = 16.dp, end = 16.dp)
                .graphicsLayer { alpha = intro.value }, verticalAlignment = Alignment.CenterVertically) {
                ProfileButtons(state, cards)
                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    val greeting = remember(visible) {
                        when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
                            in 5..11 -> R.string.home_morning
                            in 12..17 -> R.string.home_afternoon
                            else -> R.string.home_evening
                        }
                    }
                    Text(stringResource(greeting), color = colors.onSurface, fontSize = 11.sp, maxLines = 1)
                    Text(state.username ?: stringResource(R.string.guest_name), color = colors.onSurface,
                        fontFamily = cardBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (style.show) Streak(state, style, frame, Modifier.clip(CircleShape)
                    .background(colors.background.copy(alpha = .72f))
                    .border(1.dp, colors.primary.copy(alpha = .5f), CircleShape))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(52.dp).clip(CircleShape).background(colors.background.copy(alpha = .3f))
                    .border(1.dp, colors.onSurface.copy(alpha = .32f), CircleShape)
                    .clickable(onClick = state::search), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_round_search_24), stringResource(R.string.search), tint = colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun ProfileButtons(state: HomeHeaderState, cards: MediaAdaptor) {
    val colors = Kiwami.colors
    val circle = Modifier.size(52.dp).clip(CircleShape).background(colors.background.copy(alpha = .3f))
        .border(1.dp, colors.onSurface.copy(alpha = .22f), CircleShape)
    Box {
        val avatar = rememberHomeBitmap(cards, state.avatar, 52.dp, 52.dp, state.avatarVersion)
        Box(circle.then(if (state.social && state.stories?.any { user ->
            user.activity.any { it.id.toString() !in state.seen }
        } == true) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier).combinedClickable(onClick = state::openSettings, onLongClick = state::profile),
            contentAlignment = Alignment.Center) {
            if (avatar.value == null) Icon(painterResource(R.drawable.ic_round_person_24),
                stringResource(R.string.settings), tint = colors.onSurface)
            else HomeImage(avatar, Modifier.matchParentSize(), stringResource(R.string.settings))
        }
        if (state.unread > 0) Box(Modifier.align(Alignment.BottomEnd).background(colors.error, CircleShape)
            .sizeIn(minWidth = 18.dp, minHeight = 18.dp), contentAlignment = Alignment.Center) {
            Text(state.unread.toString(), color = colors.onError, fontSize = 12.sp, fontFamily = cardSemi)
        }
    }
}

@Composable
private fun Streak(state: HomeHeaderState, style: FireStyle, frame: State<Long>, modifier: Modifier) {
    if (!style.show) {
        Spacer(modifier)
        return
    }
    val haptic = LocalHapticFeedback.current
    val flare = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val count by animateIntAsState(state.streak.count, tween(800), label = "Streak")
    val ink = Kiwami.colors.onSurface
    val accent = Kiwami.colors.primary
    var showLine by remember { mutableStateOf(false) }
    LaunchedEffect(showLine) {
        if (showLine) {
            delay(3000)
            showLine = false
        }
    }
    Row(modifier.clickable {
        showLine = style.lines
        if (PrefManager.getVal<Boolean>(PrefName.StreakHaptics)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (ValueAnimator.areAnimatorsEnabled()) scope.launch {
            flare.snapTo(1f)
            flare.animateTo(0f, tween(480))
        }
    }.padding(start = 5.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        LiveFlame(frame, style.animated, style.sparks, style.dim, flare.asState())
        Text(count.toString(), color = if (style.dim == 1f) ink.copy(alpha = .55f) else accent,
            fontFamily = cardBold, fontSize = 16.sp, modifier = Modifier.graphicsLayer {
                if (style.animated && style.dim < 1f) alpha = .9f + .1f * kotlin.math.sin(frame.value / 290f)
            })
    }
    if (showLine) androidx.compose.ui.window.Popup(
        alignment = Alignment.BottomCenter,
        offset = androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { 52.dp.roundToPx() }),
        onDismissRequest = { showLine = false }
    ) {
        Text(state.message, Modifier.widthIn(max = 220.dp).background(Kiwami.colors.surface, RoundedCornerShape(12.dp))
            .padding(12.dp), color = ink, fontSize = 12.sp)
    }
}

@Composable
private fun ButtonFire(style: FireStyle, frame: State<Long>, scrolling: Boolean, modifier: Modifier) {
    val density = LocalDensity.current.density
    val fire = remember(style, density) {
        CardFirePainter(density).apply {
            setStage(style.stage)
            setAnimated(style.animated)
            setDim(style.dim)
            setBoost(StreakManager.intensityBoost())
            setSparks(style.sparks)
            setHeadroom(28f * density)
            setCornerRadius(16f * density)
            ignite()
        }
    }
    LaunchedEffect(scrolling, fire) { if (scrolling) fire.abortIgnition() }
    Canvas(modifier) {
        if (style.animated) frame.value
        fire.draw(drawContext.canvas.nativeCanvas, size.width.toInt(), size.height.toInt())
    }
}

@Composable
internal fun EmptyLogo() {
    var turns by remember { mutableIntStateOf(0) }
    val angle = animateFloatAsState(turns * 360f, tween(600), label = "Logo")
    Image(painterResource(R.drawable.kiwami_icon_round), stringResource(R.string.app_name),
        Modifier.fillMaxWidth().height(480.dp).padding(32.dp).graphicsLayer { rotationZ = angle.value }.clickable { turns++ })
}

@Composable
private fun CinematicContinue(
    state: HomeHeaderState,
    cards: MediaAdaptor,
    width: androidx.compose.ui.unit.Dp,
    inset: androidx.compose.ui.unit.Dp,
    running: Boolean
) {
    val rows = state.recent
    val colors = Kiwami.colors
    val gallery = state.style == 0
    val stack = state.style == 2
    val height = (width * (if (gallery) .94f else .83f)).coerceIn(312.dp, 390.dp) + inset
    val shade = remember(colors) {
        Brush.verticalGradient(listOf(colors.background.copy(alpha = .78f),
            colors.background.copy(alpha = .12f), colors.background.copy(alpha = .52f), colors.background))
    }
    if (rows.isEmpty()) {
        val banner = rememberHomeBitmap(cards, state.banner, width, 148.dp + inset, state.bannerVersion)
        Box(Modifier.fillMaxWidth().height(148.dp + inset)) {
            HomeImage(banner, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(shade))
        }
        return
    }
    val count = rows.size
    val motion = ValueAnimator.areAnimatorsEnabled()
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    key(rows.map { it.id to (it.anime != null) }) {
        val scope = rememberCoroutineScope()
        val pager = rememberPagerState(initialPage = if (count > 1) count * 2 else 0) {
            if (count > 1) count * 5 else 1
        }
        val dragging by pager.interactionSource.collectIsDraggedAsState()
        val active = running && focused && !dragging && count > 1
        val moving = pager.isScrollInProgress
        LaunchedEffect(active, moving, pager.settledPage) {
            if (count == 1 || moving || dragging) return@LaunchedEffect
            val current = pager.settledPage
            if (current !in count until count * 4) {
                pager.scrollToPage(count * 2 + current % count)
            } else if (active) {
                delay(6000)
                if (!pager.isScrollInProgress && pager.currentPage == current) {
                    scope.launch { pager.animateScrollToPage(current + 1, animationSpec = tween(680)) }
                }
            }
        }
        val ready = ArrayList<State<android.graphics.Bitmap?>>(count)
        for (media in rows) {
            val cover = media.cover?.takeIf { it.isNotBlank() }
            ready.add(rememberHomeBitmap(cards, cover ?: media.banner,
                if (gallery) width else width * .42f, if (gallery) height else 218.dp,
                fallbackUrl = media.banner?.takeIf { cover != null && it != cover },
                cinematic = true, highRes = media.cinematicCover))
        }
        Box(Modifier.fillMaxWidth().height(height)) {
            ready.forEachIndexed { index, image ->
                HomeImage(image, Modifier.matchParentSize().graphicsLayer {
                    val page = pager.currentPage % count
                    val distance = abs(page - index + pager.currentPageOffsetFraction)
                    val blend = (1f - minOf(distance, count - distance)).coerceIn(0f, 1f)
                    alpha = .32f * if (motion) blend else if (page == index) 1f else 0f
                })
            }
            Box(Modifier.matchParentSize().background(shade))
            HorizontalPager(state = pager,
                contentPadding = PaddingValues(horizontal = if (gallery && count > 1) width * .105f else 0.dp),
                pageSpacing = if (gallery) 10.dp else 0.dp,
                modifier = Modifier.fillMaxSize().padding(top = inset + 87.dp, bottom = 6.dp)) { page ->
                val index = page % count
                val media = rows[index]
                val anime = media.anime != null
                val image = ready[index]
                val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters ?: state.entry?.takeIf { index == 0 }?.last
                val number = state.number?.takeIf { index == 0 } ?: media.userProgress?.let { done ->
                    (done + 1).coerceAtMost(total?.takeIf { it > 0 } ?: Int.MAX_VALUE)
                }
                val trackingOnly = state.trackingOnly
                val open: () -> Unit = {
                    if (!pager.isScrollInProgress) {
                        if (page == pager.currentPage) {
                            cards.openBitmapCard(media.copy(cameFromContinue = false), image.value, fromHome = true)
                        } else scope.launch {
                            if (motion) pager.animateScrollToPage(page, animationSpec = tween(420))
                            else pager.scrollToPage(page)
                        }
                    }
                }
                val left = if (gallery) 14.dp else width * (if (stack) .56f else .44f)
                val coverWidth = width * .34f
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val distance = if (motion) abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f) else 0f
                    scaleY = 1f - distance * .11f
                    alpha = 1f - distance * .36f
                }.clip(RoundedCornerShape(if (gallery) 21.dp else 0.dp))
                    .combinedClickable(onClick = open, onLongClick = { cards.editCard(media) })) {
                    if (gallery) {
                        HomeImage(image, Modifier.matchParentSize().graphicsLayer {
                            val offset = if (motion) (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f) else 0f
                            scaleX = 1f + abs(offset) * .18f
                            scaleY = scaleX
                            translationX = size.width * offset * .08f
                        }, alignment = androidx.compose.ui.BiasAlignment(0f, -.5f))
                        Box(Modifier.matchParentSize().background(shade))
                    } else {
                        for (depth in (if (stack) count - 1 else 0) downTo 0) {
                            val poster = if (depth == 0) image else ready[(index + depth) % count]
                            HomeImage(poster, Modifier.align(Alignment.CenterStart)
                                .padding(start = width * (if (stack) .09f else .05f))
                                .width(coverWidth).heightIn(max = 205.dp).fillMaxHeight(.92f)
                                .graphicsLayer {
                                    if (stack) {
                                        val turn = if (motion) (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f) else 0f
                                        rotationZ = -5f + depth * 8f + turn * 14f
                                        translationX = size.width * depth * .105f
                                        translationY = -size.height * depth * .035f
                                        scaleX = 1f - depth * .065f
                                        scaleY = scaleX
                                        alpha = 1f - depth * .17f
                                    }
                                }.clip(RoundedCornerShape(14.dp)))
                        }
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(start = left,
                        end = if (gallery) 68.dp else 14.dp, bottom = if (gallery) 16.dp else 72.dp)
                        .graphicsLayer {
                            val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction)
                            alpha = if (motion) (1f - distance * 1.4f).coerceIn(0f, 1f)
                                else if (pager.currentPage == page) 1f else 0f
                            if (motion) translationY = distance * 24.dp.toPx()
                        }) {
                        Text(stringResource(if (anime) R.string.continue_watching else R.string.continue_reading).uppercase(),
                            fontFamily = cardBold, color = colors.primary, letterSpacing = 1.4.sp, fontSize = 10.sp)
                        Text(media.userPreferredName, color = colors.onSurface, fontFamily = cardBold,
                            fontSize = if (stack) 20.sp else 22.sp, lineHeight = 25.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (number != null) {
                            val label = stringResource(if (anime) R.string.numbers_episode else R.string.numbers_chapter, number.toString())
                            Text(if (total == null) label else "$label / $total", Modifier.padding(top = 5.dp),
                                fontSize = 12.sp, fontFamily = cardSemi, color = colors.onSurface)
                        }
                        if (total != null && total > 0 && number != null) {
                            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(3.dp).clip(CircleShape)
                                .background(colors.onSurface.copy(alpha = .24f))) {
                                Box(Modifier.fillMaxWidth((number.toFloat() / total).coerceIn(0f, 1f))
                                    .fillMaxHeight().background(colors.primary))
                            }
                        }
                    }
                    val action = if (trackingOnly) media.userPreferredName else stringResource(if (anime) R.string.continue_watching else R.string.continue_reading)
                    val shape = if (state.style == 1) RoundedCornerShape(14.dp) else CircleShape
                    val button = if (gallery) Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 22.dp)
                        else Modifier.align(Alignment.BottomStart).padding(start = left, end = 16.dp, bottom = 12.dp)
                    Row(button.then(if (state.style == 1) Modifier.fillMaxWidth().height(46.dp) else Modifier.size(46.dp))
                        .graphicsLayer {
                            val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction)
                            alpha = if (motion) (1f - distance * 1.4f).coerceIn(0f, 1f)
                                else if (pager.currentPage == page) 1f else 0f
                        }
                        .clip(shape).background(colors.primary).clickable(enabled = !moving) {
                            if (trackingOnly || page != pager.currentPage) open()
                            else if (index == 0 && state.entry != null) state.resumeMedia()
                            else cards.openBitmapCard(media.copy(cameFromContinue = true), image.value,
                                fromHome = true, resume = true)
                        }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(if (trackingOnly) R.drawable.ic_round_info_24 else if (anime) R.drawable.ic_round_play_arrow_24 else R.drawable.ic_round_import_contacts_24),
                            action, tint = colors.onPrimary)
                        if (state.style == 1) Text(stringResource(if (trackingOnly) R.string.info else R.string.home_resume_action),
                            Modifier.padding(start = 6.dp), color = colors.onPrimary, fontFamily = cardSemi, fontSize = 14.sp)
                    }
                }
            }
        }
        if (count > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(count) { i ->
                val selected = pager.currentPage % count == i
                val length = animateFloatAsState(if (selected) 1f else 6f / 22f,
                    if (motion) tween(260) else snap(), label = "Recent title")
                Box(Modifier.size(32.dp, 32.dp).clickable(onClickLabel = rows[i].userPreferredName) {
                    scope.launch {
                        val current = pager.currentPage
                        val forward = (i - current % count + count) % count
                        val target = (current + if (forward > count / 2) forward - count else forward)
                            .coerceIn(0, pager.pageCount - 1)
                        if (motion) pager.animateScrollToPage(target, animationSpec = tween(520)) else pager.scrollToPage(target)
                    }
                }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(22.dp, 5.dp).graphicsLayer { scaleX = length.value }.background(
                        if (selected) colors.primary else colors.onSurface.copy(alpha = .35f), CircleShape))
                }
            }
        } else Spacer(Modifier.height(12.dp))
    }
}
