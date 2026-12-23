package nox.kiwami.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.AttributeSet
import android.view.Gravity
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
    private val live = 0xFF4ADE80.toInt()

    init {
        orientation = VERTICAL
    }

    fun bind(plainProgress: View, plainTotal: View, numbers: EpisodeNumbers) {
        showStyle(numbers, PrefManager.getVal(PrefName.EpisodeNumbersStyle))
        plainProgress.isVisible = !isVisible
        plainTotal.isVisible = !isVisible
    }

    internal fun showBar(numbers: EpisodeNumbers) = showStyle(numbers, STYLE_BAR)

    internal fun showStyle(numbers: EpisodeNumbers, style: Int) {
        removeAllViews()
        val handled = when (style) {
            STYLE_BAR -> {
                addBar(numbers)
                true
            }
            STYLE_CHIPS -> {
                addChips(numbers)
                true
            }
            STYLE_SEGMENTS -> {
                addSegments(numbers)
                true
            }
            STYLE_STATUS -> {
                addStatus(numbers)
                true
            }
            else -> false
        }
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

    private fun addChips(numbers: EpisodeNumbers) {
        val row = LinearLayout(context)
        row.setPadding(0, dp(5f), 0, 0)
        val seen = context.getString(if (numbers.isManga) R.string.numbers_read else R.string.numbers_seen)
        val items = mutableListOf(chip(seen, numbers.watched?.toString() ?: "~", accent, false))
        if (numbers.aired != null) {
            items.add(chip(context.getString(R.string.numbers_aired_label), numbers.aired.toString(), null, false))
        }
        items.add(chip(context.getString(R.string.numbers_total_label), shown(numbers.total), null, numbers.total == null))
        items.forEachIndexed { index, item ->
            row.addView(item, lp(0, WRAP, 1f).apply { if (index < items.lastIndex) marginEnd = dp(5f) })
        }
        addView(row)
    }

    private fun chip(title: String, value: String, tint: Int?, dashed: Boolean): View {
        val box = LinearLayout(context)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setPadding(0, dp(3f), 0, dp(3f))
        box.background = GradientDrawable().apply {
            cornerRadius = dp(9f).toFloat()
            if (dashed) {
                setStroke(dp(1f), inkAlpha(0.3f), dp(3f).toFloat(), dp(2f).toFloat())
            } else {
                setColor(if (tint != null) ColorUtils.setAlphaComponent(tint, 46) else inkAlpha(0.08f))
            }
        }
        box.addView(label(title, 8.5f, inkAlpha(0.58f)))
        box.addView(label(value, 12f, tint ?: ink, true))
        return box
    }

    private fun addSegments(numbers: EpisodeNumbers) {
        val reach = numbers.aired ?: numbers.watched ?: 0
        val count = numbers.total ?: (reach + 3)
        if (count < 1 || count > MAX_SEGMENTS) {
            addBar(numbers)
            return
        }
        addView(SegmentsView(numbers, count), lp(MATCH, dp(7f)).apply { topMargin = dp(5f) })
        val watched = numbers.watched?.toString() ?: "~"
        val left = leading(watched, " " + context.getString(R.string.numbers_of_total, shown(numbers.total)))
        val right = numbers.aired?.let { context.getString(R.string.numbers_aired_count, it.toString()) }
        addView(caption(left, right))
    }

    private inner class SegmentsView(
        private val numbers: EpisodeNumbers,
        private val count: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val gap = dp(2f).toFloat()
            val segment = (width - gap * (count - 1)) / count
            val h = height.toFloat()
            val radius = dp(2f).toFloat()
            val watched = numbers.watched ?: 0
            val aired = numbers.aired ?: 0
            val reach = max(watched, aired)
            for (i in 0 until count) {
                val left = i * (segment + gap)
                rect.set(left, 0f, left + segment, h)
                when {
                    i < watched -> {
                        paint.style = Paint.Style.FILL
                        paint.color = accent
                    }
                    i < aired -> {
                        paint.style = Paint.Style.FILL
                        paint.color = inkAlpha(0.3f)
                    }
                    else -> {
                        val fade = if (numbers.total == null) (0.9f - (i - reach) * 0.28f).coerceAtLeast(0.1f) else 1f
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = dp(1f).toFloat()
                        paint.color = inkAlpha(0.3f * fade)
                        rect.inset(paint.strokeWidth / 2f, paint.strokeWidth / 2f)
                    }
                }
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
        }
    }

    private fun addStatus(numbers: EpisodeNumbers) {
        val unit = context.getString(
            if (numbers.isManga) R.string.numbers_chapter else R.string.numbers_episode,
            numbers.watched?.toString() ?: "~"
        )
        val tail = when {
            numbers.total != null -> " " + context.getString(R.string.numbers_of_total, numbers.total.toString())
            numbers.aired != null -> " " + context.getString(R.string.numbers_ongoing)
            else -> " " + context.getString(R.string.numbers_of_total, "?")
        }
        val head = SpannableStringBuilder(unit)
        head.setSpan(StyleSpan(Typeface.BOLD), 0, unit.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val start = head.length
        head.append(tail)
        head.setSpan(RelativeSizeSpan(0.75f), start, head.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        head.setSpan(ForegroundColorSpan(inkAlpha(0.58f)), start, head.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        addView(label(head, 15f, ink).apply { setPadding(0, dp(4f), 0, 0) })
        val row = LinearLayout(context)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(3f), 0, 0)
        val aired = numbers.aired?.let { context.getString(R.string.numbers_aired_count, it.toString()) }.orEmpty()
        row.addView(label(aired, 10.5f, inkAlpha(0.58f)), lp(0, WRAP, 1f))
        badge(numbers)?.let { row.addView(it) }
        addView(row)
    }

    private fun badge(numbers: EpisodeNumbers): View? {
        val watched = numbers.watched ?: return null
        val aired = numbers.aired
        val total = numbers.total
        val (message, caughtUp) = when {
            aired != null -> if (aired - watched > 0) {
                context.getString(R.string.numbers_behind, aired - watched) to false
            } else {
                context.getString(R.string.numbers_caught_up) to true
            }
            total != null -> if (total - watched > 0) {
                context.getString(R.string.numbers_left, total - watched) to false
            } else {
                context.getString(R.string.numbers_done) to true
            }
            else -> return null
        }
        val tint = if (caughtUp) live else accent
        return label(message, 10f, tint, true).apply {
            setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            background = GradientDrawable().apply {
                cornerRadius = dp(99f).toFloat()
                setColor(ColorUtils.setAlphaComponent(tint, 41))
            }
        }
    }

    private companion object {
        const val STYLE_BAR = 1
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        const val STYLE_CHIPS = 2
        const val STYLE_SEGMENTS = 3
        const val MAX_SEGMENTS = 30
        const val STYLE_STATUS = 4
    }
}
