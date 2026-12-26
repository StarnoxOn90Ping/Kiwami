package nox.kiwami.home

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import nox.kiwami.R
import nox.kiwami.home.pill.InfoPillController
import nox.kiwami.home.pill.SleepyCatPainter
import nox.kiwami.home.streak.CardFirePainter
import nox.kiwami.home.streak.FirePainter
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
    val running = visible && !scrolling && ValueAnimator.areAnimatorsEnabled()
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
    val banner = rememberHomeBitmap(cards, state.banner, width, 252.dp + inset, state.bannerVersion)
    val intro = remember(state) { Animatable(if (state.introPlayed) 1f else 0f) }
    LaunchedEffect(state) {
        if (!state.introPlayed) {
            state.introPlayed = true
            intro.animateTo(1f, tween(420))
        }
    }
    Column {
        Box(Modifier.fillMaxWidth()) {
            HomeImage(banner, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                colors.background.copy(alpha = .28f), colors.background.copy(alpha = .56f), colors.background
            ))))
            Column(Modifier.fillMaxWidth().padding(top = inset).graphicsLayer {
                alpha = intro.value
                translationY = (1f - intro.value) * 12.dp.toPx()
            }) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp).heightIn(min = 64.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Streak(state, style, frame, Modifier.weight(1f))
                    ProfileButtons(state, cards)
                }
                if (state.showLists) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (index in 0..1) {
                            val url = state.listImages.getOrNull(index) ?: if (index == 0)
                                "https://bit.ly/31bsIHq" else "https://bit.ly/2ZGfcuG"
                            val image = rememberHomeBitmap(cards, url, width / 2, 72.dp)
                            val shape = RoundedCornerShape(16.dp)
                            Box(Modifier.weight(1f).height(72.dp)) {
                                Box(Modifier.fillMaxSize().clip(shape).background(colors.card)
                                    .clickable { state.openList(index == 0) }, contentAlignment = Alignment.Center) {
                                    HomeImage(image, Modifier.matchParentSize())
                                    Box(Modifier.matchParentSize().background(colors.background.copy(alpha = .48f)))
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(stringResource(if (index == 0) R.string.anime_list else R.string.manga_list).uppercase(),
                                            color = colors.onSurface, fontFamily = cardBold, fontSize = 16.sp, maxLines = 1)
                                        Box(Modifier.width(64.dp).height(2.dp).background(colors.primary))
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
        }
        HomeSlot(state, cards)
    }
}

@Composable
private fun ProfileButtons(state: HomeHeaderState, cards: MediaAdaptor) {
    val colors = Kiwami.colors
    val circle = Modifier.size(52.dp).clip(CircleShape).background(colors.background.copy(alpha = .3f))
        .border(1.dp, colors.onSurface.copy(alpha = .22f), CircleShape)
    Box(circle.clickable(onClick = state::search), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_round_search_24), stringResource(R.string.search), tint = colors.onSurface)
    }
    Spacer(Modifier.width(10.dp))
    Box {
        val avatar = rememberHomeBitmap(cards, state.avatar, 52.dp, 52.dp, state.avatarVersion)
        Box(circle.combinedClickable(onClick = state::openSettings, onLongClick = state::profile),
            contentAlignment = Alignment.Center) {
            if (avatar.value == null) Icon(painterResource(R.drawable.ic_round_settings_24),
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
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val painter = remember(style, density) {
        FirePainter(density).apply {
            setStage(style.stage)
            setAnimated(style.animated)
            setSparks(style.sparks)
            setDim(style.dim)
            setBoost(StreakManager.intensityBoost())
        }
    }
    val count by animateIntAsState(state.streak.count, tween(800), label = "Streak")
    val ink = Kiwami.colors.onSurface
    val accent = Kiwami.colors.primary
    Row(modifier.clickable {
        if (PrefManager.getVal<Boolean>(PrefName.StreakHaptics)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        painter.flare()
    }, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(52.dp, 60.dp)) {
            if (style.animated) frame.value
            painter.draw(drawContext.canvas.nativeCanvas, size.width.toInt(), size.height.toInt())
        }
        Text(count.toString(), color = if (style.dim == 1f) ink.copy(alpha = .55f) else accent,
            fontFamily = cardBold, fontSize = 34.sp, modifier = Modifier.graphicsLayer {
                if (style.animated && style.dim < 1f) alpha = .9f + .1f * kotlin.math.sin(frame.value / 290f)
            })
        if (style.lines) Text(state.message, Modifier.weight(1f).padding(horizontal = 12.dp),
            style = Kiwami.typography.body, color = ink, fontSize = 12.sp, lineHeight = 20.sp,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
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
private fun Announcement(controller: InfoPillController, page: InfoPillController.Page, frame: State<Long>, running: Boolean) {
    val colors = Kiwami.colors
    val density = LocalDensity.current.density
    val cat = remember(density) { SleepyCatPainter(density) }
    val haptic = LocalHapticFeedback.current
    var forward by remember { mutableStateOf(true) }
    fun move(next: Boolean) {
        forward = next
        cat.nudge()
        controller.move(next)
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 16.dp)) {
        val shape = RoundedCornerShape(9.dp)
        Row(Modifier.fillMaxWidth().height(24.dp).clip(shape).background(colors.primary)
            .drawBehind {
                if (running) {
                    val x = (frame.value % 5400L) / 1800f
                    if (x < 1.5f) drawRect(Brush.horizontalGradient(
                        listOf(Color.Transparent, colors.onPrimary.copy(alpha = .12f), Color.Transparent),
                        (x - .5f) * size.width, x * size.width))
                }
            }.pointerInput(controller) {
                var distance = 0f
                detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                    if (kotlin.math.abs(distance) >= 18.dp.toPx()) move(distance < 0)
                }) { change, dx -> change.consume(); distance += dx }
            }.clickable { move(true) }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            page.action?.let { action ->
                val calendar = action == InfoPillController.Action.CALENDAR
                Icon(painterResource(if (calendar) R.drawable.ic_nav_calendar else R.drawable.ic_shuffle_24),
                    stringResource(if (calendar) R.string.release_calendar else R.string.random_selection),
                    Modifier.size(22.dp).clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.runAction()
                    }.padding(4.dp), tint = colors.onPrimary)
            }
            AnimatedContent(page, modifier = Modifier.weight(1f), contentKey = { it.index },
                transitionSpec = {
                    val direction = if (forward) 1 else -1
                    (slideInVertically { it * direction } + fadeIn()) togetherWith
                        (slideOutVertically { -it * direction } + fadeOut())
                }, label = "Announcement") { current ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Text(current.text, Modifier.weight(1f, fill = false), fontFamily = cardSemi,
                        fontSize = 12.sp, maxLines = 1, color = colors.onPrimary, overflow = TextOverflow.Ellipsis)
                    if (current.suffix.isNotEmpty()) Text(current.suffix, fontFamily = cardSemi,
                        fontSize = 12.sp, maxLines = 1, color = colors.onPrimary)
                }
            }
            if (page.count > 1) repeat(page.count) { i ->
                val width by animateDpAsState(if (page.index == i) 10.dp else 4.dp, label = "Pill dot")
                Box(Modifier.padding(start = 3.dp).size(width, 4.dp).background(
                    colors.onPrimary.copy(alpha = if (page.index == i) .85f else .35f), CircleShape))
            }
        }
        Canvas(Modifier.align(Alignment.TopEnd).offset(y = (-32).dp).size(56.dp, 32.dp)) {
            if (running) frame.value
            cat.draw(drawContext.canvas.nativeCanvas, size.height, running)
        }
    }
}

@Composable
internal fun EmptyLogo() {
    var turns by remember { mutableIntStateOf(0) }
    val angle = animateFloatAsState(turns * 360f, tween(600), label = "Logo")
    Image(painterResource(R.drawable.kiwami_icon_round), stringResource(R.string.app_name),
        Modifier.fillMaxWidth().height(480.dp).padding(32.dp).graphicsLayer { rotationZ = angle.value }.clickable { turns++ })
}
