package nox.kiwami.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import nox.kiwami.ui.theme.Kiwami
import kotlin.math.sin

@Composable
internal fun LiveFlame(frame: State<Long>, animated: Boolean, sparks: Boolean, dim: Float, flare: State<Float>) {
    val colors = Kiwami.colors
    val hot = lerp(colors.primary, colors.error, .38f)
    val inner = lerp(colors.primary, colors.onSurface, .57f)
    val gradient = remember(colors) { Brush.verticalGradient(listOf(colors.primary, hot), 0f, 36f) }
    val glow = remember(colors) {
        Brush.radialGradient(listOf(colors.primary.copy(alpha = .46f), colors.primary.copy(alpha = 0f)),
            Offset(15f, 21f), 19f)
    }
    val fire = remember {
        Path().apply {
            moveTo(15f, 1f)
            cubicTo(17f, 12f, 24f, 11f, 22f, 19f)
            cubicTo(25f, 17f, 26f, 15f, 26f, 12f)
            cubicTo(36f, 30f, 20f, 37f, 12f, 34f)
            cubicTo(2f, 31f, 0f, 23f, 4f, 15f)
            cubicTo(5f, 18f, 7f, 19f, 9f, 20f)
            cubicTo(6f, 12f, 16f, 10f, 15f, 1f)
            close()
        }
    }
    val core = remember {
        Path().apply {
            moveTo(16f, 12f)
            cubicTo(18f, 19f, 28f, 24f, 19f, 32f)
            cubicTo(11f, 37f, 5f, 29f, 9f, 21f)
            cubicTo(13f, 28f, 16f, 16f, 16f, 12f)
            close()
        }
    }
    Canvas(Modifier.size(31.dp, 44.dp)) {
        val seconds = if (animated) (frame.value % 60000L) / 1000f else 0f
        val boost = flare.value
        val factor = size.width / 36f * (1f + boost * .22f)
        val light = 1f - dim * .56f
        withTransform({
            translate(center.x - 15f * factor, center.y - 18f * factor)
            scale(factor, factor, Offset.Zero)
        }) {
            drawCircle(glow, 19f, Offset(15f, 21f), light)
            val base = Offset(15f, 33f)
            withTransform({
                rotate(4f * sin(6.283185f * seconds), base)
                scale(1f, 1f + .06f * sin(9.424778f * seconds), base)
            }) { drawPath(fire, gradient, light) }
            withTransform({ rotate(-6f * sin(9.424778f * seconds), base) }) {
                drawPath(core, colors.primary, light)
                scale(.56f, .62f, base) { drawPath(core, inner, light) }
            }
            if (sparks && animated && dim < 1f) repeat(2) { i ->
                val t = (seconds * .5f + i * .5f) % 1f
                drawCircle(inner, 1.4f * (1f - t), Offset(8f + i * 12f + sin(t * 7f) * 3f, 15f - t * 22f),
                    alpha = sin(t * 3.1415926f).coerceIn(0f, 1f))
            }
        }
    }
}
