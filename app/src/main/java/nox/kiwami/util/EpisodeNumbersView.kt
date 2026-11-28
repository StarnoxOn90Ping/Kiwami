package nox.kiwami.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import kotlin.math.max

data class EpisodeNumbers(
    val watched: Int?,
    val aired: Int?,
    val total: Int?,
    val isManga: Boolean = false
)

class EpisodeNumbersView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val accent = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSecondary, Color.WHITE)
    private val ink = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnBackground, Color.WHITE)

    init {
        orientation = VERTICAL
    }

    fun bind(plainProgress: View, plainTotal: View, numbers: EpisodeNumbers) {
        removeAllViews()
        val handled = when (PrefManager.getVal<Int>(PrefName.EpisodeNumbersStyle)) {
            STYLE_BAR -> {
                addBar(numbers)
                true
            }
            else -> false
        }
        plainProgress.isVisible = !handled
        plainTotal.isVisible = !handled
        isVisible = handled
    }

    private fun dp(value: Float) = (value * density).toInt()

    private fun inkAlpha(alpha: Float) = ColorUtils.setAlphaComponent(ink, (alpha * 255).toInt())

    private fun shown(value: Int?) = value?.toString() ?: "?"

    private fun lp(width: Int, height: Int, weight: Float = 0f) = LinearLayout.LayoutParams(width, height, weight)

    private fun label(value: CharSequence, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        setSingleLine()
        includeFontPadding = false
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun leading(lead: String, rest: String): CharSequence {
        val span = SpannableStringBuilder(lead)
        span.setSpan(StyleSpan(Typeface.BOLD), 0, lead.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(ForegroundColorSpan(ink), 0, lead.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span.append(rest)
    }

    private fun caption(left: CharSequence, right: CharSequence? = null): View {
        val row = LinearLayout(context)
        row.setPadding(0, dp(5f), 0, 0)
        row.addView(label(left, 10.5f, inkAlpha(0.58f)), lp(0, WRAP, 1f))
        if (right != null) row.addView(label(right, 10.5f, inkAlpha(0.58f)))
        return row
    }

    private fun addBar(numbers: EpisodeNumbers) {
        val watched = numbers.watched?.toString() ?: "~"
        addView(BarView(numbers), lp(MATCH, dp(5f)).apply { topMargin = dp(5f) })
        val left = if (numbers.aired != null) {
            leading(watched, " / " + context.getString(R.string.numbers_aired_count, numbers.aired.toString()))
        } else {
            leading(watched, " / " + shown(numbers.total))
        }
        val right = if (numbers.aired != null) context.getString(R.string.numbers_total_count, shown(numbers.total)) else null
        addView(caption(left, right))
    }

    private inner class BarView(private val numbers: EpisodeNumbers) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val radius = h / 2f
            val watched = (numbers.watched ?: 0).toFloat()
            val aired = (numbers.aired ?: 0).toFloat()
            val known = numbers.total?.toFloat()
            val base = max(max(watched, aired), 1f)
            val span = if (known != null) max(known, base) else base + max(3f, base / 4f)
            val edge = if (known != null) w else base / span * w
            paint.color = inkAlpha(0.1f)
            rect.set(0f, 0f, edge, h)
            canvas.drawRoundRect(rect, radius, radius, paint)
            if (known == null) drawTail(canvas, edge, w, h)
            paint.color = inkAlpha(0.28f)
            rect.set(0f, 0f, aired / span * w, h)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.color = accent
            rect.set(0f, 0f, watched / span * w, h)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }

        private fun drawTail(canvas: Canvas, from: Float, to: Float, h: Float) {
            val dash = dp(4f).toFloat()
            var x = from + dash
            while (x < to) {
                val fade = 1f - (x - from) / (to - from)
                paint.color = inkAlpha(0.18f * fade)
                rect.set(x, 0f, minOf(x + dash, to), h)
                canvas.drawRect(rect, paint)
                x += dash * 2f
            }
        }
    }

    private companion object {
        const val STYLE_BAR = 1
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
