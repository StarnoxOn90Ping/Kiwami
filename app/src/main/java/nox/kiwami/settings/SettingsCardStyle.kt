package nox.kiwami.settings

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

object SettingsCardStyle {
    fun dp(view: View, value: Int): Int =
        (value * view.resources.displayMetrics.density).toInt()

    private fun onSurface(view: View): Int =
        MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnSurface)

    private fun primary(view: View): Int =
        MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary)

    fun surfaceColor(view: View): Int = ColorUtils.setAlphaComponent(onSurface(view), 20)

    fun card(view: View, top: Boolean, bottom: Boolean, dividerInsetDp: Int = -1) {
        val big = dp(view, 20).toFloat()
        val upper = if (top) big else 0f
        val lower = if (bottom) big else 0f
        val shape = GradientDrawable().apply {
            setColor(surfaceColor(view))
            cornerRadii = floatArrayOf(upper, upper, upper, upper, lower, lower, lower, lower)
        }
        if (top || dividerInsetDp < 0) {
            view.background = shape
            return
        }
        val line = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(onSurface(view), 18))
        }
        view.background = LayerDrawable(arrayOf(shape, line)).apply {
            setLayerInset(1, dp(view, dividerInsetDp), 0, dp(view, 14), 0)
            setLayerHeight(1, dp(view, 1).coerceAtLeast(1))
            setLayerGravity(1, Gravity.TOP)
        }
    }

    fun tile(view: View, circle: Boolean) {
        view.background = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(primary(view), 46))
            cornerRadius = dp(view, if (circle) 28 else 12).toFloat()
        }
    }
}
