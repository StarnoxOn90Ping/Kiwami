package nox.kiwami.media

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import nox.kiwami.R

private fun View.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

private fun styleChip(view: TextView, active: Boolean, radius: Int) {
    val accent = MaterialColors.getColor(view.context, androidx.appcompat.R.attr.colorPrimary, Color.WHITE)
    val idle = MaterialColors.getColor(view.context, com.google.android.material.R.attr.colorOnBackground, Color.WHITE)
    val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.5) Color.BLACK else Color.WHITE
    view.setTextColor(if (active) onAccent else ColorUtils.setAlphaComponent(idle, 190))
    val fill = if (active) accent else ColorUtils.setAlphaComponent(idle, 30)
    val previous = (view.background as? GradientDrawable)?.color?.defaultColor
    val shape = GradientDrawable().apply {
        cornerRadius = view.dp(radius).toFloat()
        setColor(previous ?: fill)
    }
    view.background = shape
    if (previous == null || previous == fill) return
    ValueAnimator.ofArgb(previous, fill).apply {
        duration = 260
        addUpdateListener { shape.setColor(it.animatedValue as Int) }
        start()
    }
}

class PillRow(
    private val container: LinearLayout,
    labels: List<String>,
    private val onPick: (Int) -> Unit
) {
    private val views = labels.mapIndexed { index, label ->
        TextView(container.context).apply {
            text = label
            textSize = 13f
            typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener {
                select(index)
                onPick(index)
            }
            container.addView(
                this,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
            )
        }
    }

    fun select(index: Int) {
        views.forEachIndexed { i, view -> styleChip(view, i == index, 100) }
        val scroll = container.parent as? HorizontalScrollView ?: return
        val target = views.getOrNull(index) ?: return
        scroll.post { scroll.smoothScrollTo(target.left - container.dp(16), 0) }
    }
}

class ScoreStrip(
    container: LinearLayout,
    private val onChange: (Double?) -> Unit
) {
    private var current: Double? = null

    private val rows = container.run {
        removeAllViews()
        orientation = LinearLayout.VERTICAL
        List(2) { LinearLayout(context).also { addView(it) } }
    }

    private val cells = (1..10).map { value ->
        TextView(container.context).apply {
            text = value.toString()
            textSize = 12f
            gravity = Gravity.CENTER
            typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
            setOnClickListener {
                val next = if (current == value.toDouble()) null else value.toDouble()
                show(next)
                onChange(next)
            }
            rows[(value - 1) / 5].addView(
                this,
                LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    topMargin = dp(4)
                    marginStart = dp(2)
                    marginEnd = dp(2)
                }
            )
        }
    }

    fun show(value: Double?) {
        current = value
        cells.forEachIndexed { i, view -> styleChip(view, value == (i + 1).toDouble(), 10) }
    }
}

class PillToggle(
    private val view: TextView,
    initial: Boolean,
    private val onChange: (Boolean) -> Unit
) {
    var checked = initial
        private set

    init {
        view.setOnClickListener {
            checked = !checked
            render()
            onChange(checked)
        }
        render()
    }

    private fun render() {
        view.setText(if (checked) R.string.editor_on else R.string.editor_off)
        styleChip(view, checked, 100)
    }
}
