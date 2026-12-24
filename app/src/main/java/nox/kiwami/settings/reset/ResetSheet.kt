package nox.kiwami.settings.reset

import nox.kiwami.util.ThemeSurface
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.settings.SettingsCardStyle
import nox.kiwami.toPx
import com.google.android.material.R as MaterialR

private fun Context.colorAttr(attr: Int) = MaterialColors.getColor(this, attr, javaClass.name)
private val Context.accent get() = colorAttr(androidx.appcompat.R.attr.colorPrimary)
private val Context.ink get() = colorAttr(MaterialR.attr.colorOnSurface)

internal fun Context.resetButton() = MaterialButton(this, null, MaterialR.attr.materialButtonOutlinedStyle).apply {
    isAllCaps = false
    setText(R.string.defaults_button)
    setIconResource(R.drawable.ic_round_refresh_24)
    iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
    iconTint = ColorStateList.valueOf(context.accent)
    setTextColor(context.accent)
    strokeColor = ColorStateList.valueOf(context.accent)
    strokeWidth = 1.toPx
    cornerRadius = 18.toPx
    minHeight = 58.toPx
    typeface = resources.getFont(R.font.poppins_bold)
}

internal data class Comparison(val title: String, val before: String, val after: String)

internal fun AppCompatActivity.showResetSheet(
    title: String,
    comparisons: List<Comparison>,
    single: Boolean,
    note: String?,
    confirm: () -> Unit
) {
    val sheet = BottomSheetDialog(this)
    val surface = if (ThemeSurface.isOled(this)) getColor(R.color.bg_black)
        else colorAttr(MaterialR.attr.colorSurface)
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(22.toPx, 12.toPx, 22.toPx, 18.toPx)
        background = GradientDrawable().apply {
            setColor(surface)
            cornerRadius = 24.toPx.toFloat()
        }
    }
    fun label(value: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(ink)
        if (bold) typeface = resources.getFont(R.font.poppins_bold)
    }
    body.addView(View(this).apply {
        background = GradientDrawable().apply {
            setColor(ink)
            cornerRadius = 3.toPx.toFloat()
        }
        alpha = 0.35f
    }, LinearLayout.LayoutParams(42.toPx, 4.toPx).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        bottomMargin = 18.toPx
    })
    body.addView(label(getString(R.string.defaults_confirm, title), 22f, true))
    if (!single) body.addView(label(getString(R.string.defaults_changes), 14f))
    note?.let { body.addView(label(it, 14f).apply { alpha = 0.8f }) }
    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val pairs = if (single) {
        val item = comparisons.single()
        listOf(getString(R.string.defaults_current) to item.before, getString(R.string.defaults_original) to item.after)
    } else comparisons.map { it.title to getString(R.string.defaults_change, it.before, it.after) }
    pairs.forEachIndexed { index, (name, value) ->
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(16.toPx, 14.toPx, 16.toPx, 14.toPx)
        SettingsCardStyle.card(row, index == 0, index == pairs.lastIndex, 16)
        if (value.length > 22 || resources.configuration.fontScale > 1.3f) {
            row.orientation = LinearLayout.VERTICAL
            row.addView(label(name, 15f, true))
            row.addView(label(value, 15f))
        } else {
            row.addView(label(name, 15f, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginEnd = 10.toPx
            })
            row.addView(label(value, 15f).apply { maxWidth = resources.displayMetrics.widthPixels / 2 })
        }
        rows.addView(row)
    }
    val scroll = NestedScrollView(this).apply { addView(rows) }
    body.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f).apply {
        topMargin = 16.toPx
        bottomMargin = 12.toPx
    })
    val action = MaterialButton(this).apply {
        isAllCaps = false
        text = if (single && comparisons.single().after.length <= 16) {
            getString(R.string.defaults_one, comparisons.single().after)
        } else resources.getQuantityString(R.plurals.defaults_count, comparisons.size, comparisons.size)
        cornerRadius = 30.toPx
        minHeight = 60.toPx
        backgroundTintList = ColorStateList.valueOf(context.accent)
        setTextColor(colorAttr(MaterialR.attr.colorOnPrimary))
        setOnClickListener {
            isEnabled = false
            sheet.dismiss()
            confirm()
        }
    }
    body.addView(action, MATCH_PARENT, WRAP_CONTENT)
    body.addView(android.widget.Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        setText(R.string.cancel)
        isAllCaps = false
        setTextColor(context.accent)
        setOnClickListener { sheet.dismiss() }
    }, MATCH_PARENT, WRAP_CONTENT)
    ViewCompat.setOnApplyWindowInsetsListener(body) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        view.setPadding(22.toPx + bars.left, 12.toPx, 22.toPx + bars.right, 18.toPx + bars.bottom)
        insets
    }
    sheet.setContentView(body)
    sheet.setOnShowListener {
        sheet.findViewById<View>(MaterialR.id.design_bottom_sheet)?.background = null
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        ViewCompat.requestApplyInsets(body)
    }
    sheet.show()
}
