package nox.kiwami.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import nox.kiwami.R
import nox.kiwami.home.streak.CardFirePainter
import nox.kiwami.home.streak.StreakManager
import nox.kiwami.media.MediaCardActions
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
internal fun HomeHeader(state: HomeHeaderState, cards: MediaCardActions, visible: Boolean, scrolling: Boolean) {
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
                ContinueGallery(state, cards, inset, running)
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
private fun ProfileButtons(state: HomeHeaderState, cards: MediaCardActions) {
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
