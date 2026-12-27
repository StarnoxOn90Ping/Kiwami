package nox.kiwami.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import nox.kiwami.R
import nox.kiwami.ui.theme.Kiwami
import kotlin.math.sin

@Composable
internal fun LiveFlame(frame: State<Long>, animated: Boolean, sparks: Boolean, dim: Float, flare: State<Float>) {
    val accent = Kiwami.colors.primary
    Box(Modifier.size(31.dp, 44.dp), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_settings_streak), null, Modifier.size(28.dp).graphicsLayer {
            val phase = if (animated) (frame.value % 2400L) * .002617994f else 0f
            val boost = flare.value
            transformOrigin = TransformOrigin(.5f, .84f)
            scaleX = 1f + boost * .20f - .035f * sin(phase * 2f)
            scaleY = 1f + boost * .24f + .07f * sin(phase * 2f)
            rotationZ = 4f * sin(phase * 3f)
            alpha = 1f - .35f * dim
        }, tint = accent)
        if (animated && sparks && dim < 1f) Canvas(Modifier.matchParentSize()) {
            val t = (frame.value % 2400L) / 2400f
            if (t < .5f) drawCircle(accent, 1.dp.toPx(), Offset(center.x + 5.dp.toPx() * sin(t * 6.28f),
                12.dp.toPx() * (1f - t * 1.8f)), alpha = sin(t * 6.28f))
        }
    }
}
