package nox.kiwami.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.roundToInt

@Immutable
data class KiwamiMotion(val enabled: Boolean, val durationScale: Float) {
    val active: Boolean
        get() = enabled && durationScale.isFinite() && durationScale > 0f &&
            ValueAnimator.areAnimatorsEnabled()

    internal fun duration(ms: Int) = (ms * durationScale).roundToInt().coerceAtLeast(1)
}

@Composable
fun rememberShimmerPhase(motion: KiwamiMotion): State<Float>? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (!motion.active || lifecycle.currentStateAsState().value != Lifecycle.State.RESUMED) return null
    return rememberInfiniteTransition(label = "Shimmer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(motion.duration(1350), easing = LinearEasing)),
        label = "Sweep"
    )
}

fun Modifier.kiwamiShimmer(phase: State<Float>?, color: Color): Modifier {
    if (phase == null) return this
    return drawWithCache {
        val band = size.width.coerceAtLeast(1f) * 0.55f
        val clear = color.copy(alpha = 0f)
        val brush = Brush.horizontalGradient(
            listOf(clear, color.copy(alpha = 0.18f), clear),
            startX = 0f,
            endX = band
        )
        onDrawWithContent {
            drawContent()
            val x = (size.width + band) * phase.value - band
            clipRect {
                translate(left = x) { drawRect(brush, size = Size(band, size.height)) }
            }
        }
    }
}

fun Modifier.kiwamiGlow(color: Color, strength: Float = 0.2f): Modifier = drawWithCache {
    val radius = (size.minDimension / 2f).coerceAtLeast(1f)
    val glow = Brush.radialGradient(
        listOf(color.copy(alpha = strength.coerceIn(0f, 1f)), color.copy(alpha = 0f)),
        radius = radius
    )
    onDrawBehind { drawCircle(glow, radius) }
}

@Composable
fun KiwamiReveal(
    visible: Boolean,
    motion: KiwamiMotion,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val animate = motion.active
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (animate) {
            fadeIn(tween(motion.duration(180))) +
                slideInVertically(tween(motion.duration(220))) { it / 8 }
        } else EnterTransition.None,
        exit = if (animate) fadeOut(tween(motion.duration(140))) else ExitTransition.None
    ) {
        content()
    }
}
