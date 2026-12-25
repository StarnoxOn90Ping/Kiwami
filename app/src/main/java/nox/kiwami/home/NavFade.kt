package nox.kiwami.home

import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import kotlin.math.roundToInt

object NavFade {

    private const val STOPS = 16
    private const val FADE_HEIGHT_DP = 90f

    fun apply(view: View) {
        val surface = MaterialColors.getColor(view, android.R.attr.colorBackground)
        val colors = IntArray(STOPS) { i ->
            val t = i / (STOPS - 1f)
            val eased = t * t * (3f - 2f * t)
            ColorUtils.setAlphaComponent(surface, (255 * eased).roundToInt())
        }
        val fadeHeight = FADE_HEIGHT_DP * view.resources.displayMetrics.density
        view.background = ShapeDrawable(RectShape()).apply {
            paint.shader = LinearGradient(0f, 0f, 0f, fadeHeight, colors, null, Shader.TileMode.CLAMP)
        }
    }
}
