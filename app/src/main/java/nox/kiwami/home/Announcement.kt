package nox.kiwami.home

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R
import nox.kiwami.home.pill.InfoPillController
import nox.kiwami.media.cardSemi
import nox.kiwami.ui.theme.Kiwami
import kotlin.math.abs
import kotlin.math.pow

@Composable
internal fun Announcement(controller: InfoPillController, page: InfoPillController.Page, frame: State<Long>, running: Boolean) {
    val colors = Kiwami.colors
    val base = colors.primary
    val ink = colors.onPrimary
    val shape = RoundedCornerShape(8.dp)
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val press = animateFloatAsState(if (pressed) 1f else 0f,
        if (pressed) tween(110, easing = EaseOutQuad) else tween(260, easing = Easing {
            val t = it - 1f
            t * t * (3.2f * t + 2.2f) + 1f
        }), label = "Announcement press")
    var forward by remember { mutableStateOf(true) }
    fun advance(next: Boolean) {
        forward = next
        controller.move(next)
    }
    val entrance = remember { Animatable(if (running) 0f else 1f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, tween(380, delayMillis = 260, easing = EaseOutQuad)) }
    val shift = with(LocalDensity.current) { 12.dp.roundToPx() }
    val textStyle = TextStyle(color = ink, fontSize = 10.5.sp, fontFamily = cardSemi, letterSpacing = .21.sp,
        shadow = with(LocalDensity.current) { Shadow(Color.Black.copy(alpha = .25f), Offset(0f, .7.dp.toPx()), 1.6.dp.toPx()) })
    val measurer = rememberTextMeasurer()
    val dotWidth = if (page.count > 1) (page.count * 8 + 16).dp else 0.dp
    val actionWidth = if (page.action == null) 0.dp else 26.dp
    val active = animateFloatAsState(page.index.toFloat(), tween(260, easing = EaseInOutSine), label = "Announcement position")
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 16.dp)
        .height(24.dp).graphicsLayer {
            alpha = entrance.value
            translationY = (1f - entrance.value) * 8.dp.toPx()
            scaleX = 1f - .015f * press.value
            scaleY = 1f - .1f * press.value
        }.shadow(5.dp, shape, clip = true, ambientColor = base, spotColor = base)
        .drawWithCache {
            val fill = Brush.horizontalGradient(listOf(lerp(base, Color.White, .12f), lerp(base, Color.Black, .16f)))
            val gloss = Brush.verticalGradient(0f to Color.White.copy(alpha = .2f), .55f to Color.Transparent,
                1f to Color.Black.copy(alpha = .10f))
            val width = size.width * .34f
            val glint = LinearGradient(0f, 0f, width.coerceAtLeast(1f), 0f,
                intArrayOf(Color.White.copy(alpha = 0f).toArgb(), Color.White.copy(alpha = .25f).toArgb(),
                    Color.White.copy(alpha = 0f).toArgb()), null, Shader.TileMode.CLAMP)
            val matrix = Matrix()
            val paint = Paint().apply { shader = glint }
            onDrawBehind {
                drawRect(fill)
                drawRect(gloss)
                if (running) {
                    val phase = (frame.value % 6500L) / 3575f
                    if (phase <= 1f) {
                        matrix.setSkew(-.35f, 0f)
                        matrix.postTranslate(-width + (size.width + width) * phase, 0f)
                        glint.setLocalMatrix(matrix)
                        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                    }
                }
            }
        }.border(1.dp, Color.White.copy(alpha = .204f), shape)
        .pointerInput(controller) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f },
                onDragEnd = { if (abs(dx) > 28.dp.toPx()) advance(dx < 0f) }
            ) { change, amount -> change.consume(); dx += amount }
        }.clickable(interactionSource = touch, indication = null) { advance(true) }) {
        val symmetric = maxOf(actionWidth, dotWidth) + 10.dp
        val room = with(LocalDensity.current) { (maxWidth - symmetric * 2).roundToPx() }
        val wide = remember(page, room, textStyle, measurer) {
            measurer.measure(page.text + page.suffix, textStyle, maxLines = 1).size.width > room
        }
        val left by animateDpAsState(if (wide) actionWidth + 10.dp else symmetric, tween(220), label = "Text start")
        val right by animateDpAsState(if (wide) dotWidth + 4.dp else symmetric, tween(220), label = "Text end")
        AnimatedContent(page, Modifier.fillMaxSize().padding(start = left, end = right),
            contentKey = { it.index }, transitionSpec = {
                val distance = if (forward) shift else -shift
                val enter = Easing { 1f - (1f - it).pow(3.2f) }
                val exit = Easing { it.pow(2.4f) }
                (slideInVertically(tween(300, 40, enter)) { distance } + fadeIn(tween(300, 40, enter))) togetherWith
                    (slideOutVertically(tween(240, easing = exit)) { -distance } + fadeOut(tween(240, easing = exit)))
            }, label = "Announcement") { current ->
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(current.text, Modifier.weight(1f, fill = false), style = textStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (current.suffix.isNotEmpty()) Text(current.suffix, style = textStyle, maxLines = 1)
            }
        }
        if (page.count > 1) Canvas(Modifier.align(Alignment.CenterEnd).width(dotWidth).fillMaxHeight()) {
            var x = 7.dp.toPx()
            repeat(page.count) { i ->
                val t = (1f - abs(i - active.value)).coerceIn(0f, 1f)
                val w = (4f + t * 6f).dp.toPx()
                drawRoundRect(ink.copy(alpha = (110f + 145f * t) / 255f), Offset(x, center.y - 2.dp.toPx()),
                    Size(w, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                x += w + 4.dp.toPx()
            }
        }
        PillAction(page.action, ink, controller)
    }
}

@Composable
private fun PillAction(action: InfoPillController.Action?, ink: Color, controller: InfoPillController) {
    var last by remember { mutableStateOf(action) }
    SideEffect { if (action != null) last = action }
    val amount = animateFloatAsState(if (action != null) 1f else 0f, tween(240, easing = EaseOutQuad), label = "Action")
    val calendar = (action ?: last) == InfoPillController.Action.CALENDAR
    val haptic = LocalHapticFeedback.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val label = stringResource(if (calendar) R.string.release_calendar else R.string.random_selection)
    val button = if (action == null) Modifier else Modifier.clickable(touch, null, onClickLabel = label) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        controller.runAction()
    }
    Canvas(Modifier.width(34.dp).fillMaxHeight().then(button).graphicsLayer { alpha = amount.value }) {
        val u = density * (.6f + .4f * amount.value)
        val xCenter = 14.dp.toPx()
        withTransform({ translate(xCenter, size.height / 2f) }) {
            drawCircle(ink.copy(alpha = if (pressed) .35f else .204f), 8f * u * (if (pressed) .9f else 1f), Offset.Zero)
            val line = 1.2.dp.toPx()
            if (calendar) {
                drawRoundRect(ink, Offset(-4*u, -3*u), Size(8*u, 7*u), CornerRadius(1.4f*u), style = Stroke(line))
                drawLine(ink, Offset(-4*u, -.6f*u), Offset(4*u, -.6f*u), line)
                repeat(2) {
                    val x = if (it == 0) -2*u else 2*u
                    drawLine(ink, Offset(x, -4.4f*u), Offset(x, -2*u), line, StrokeCap.Round)
                }
            } else {
                drawRoundRect(ink, Offset(-4*u, -4*u), Size(8*u, 8*u), CornerRadius(1.8f*u), style = Stroke(line))
                for (i in -1..1) drawCircle(ink, .75f*u, Offset(i*1.9f*u, i*1.9f*u))
            }
        }
    }
}
