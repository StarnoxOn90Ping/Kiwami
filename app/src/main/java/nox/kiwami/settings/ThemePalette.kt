package nox.kiwami.settings

import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.themes.ThemeManager
import nox.kiwami.themes.ThemeManager.Companion.Theme
import nox.kiwami.toPx

internal fun SettingsThemeActivity.showPalette(
    current: Theme,
    preview: HomeSettingsPreview,
    applyChoice: (Theme) -> Unit
) {
    val activity = this
    val sheet = BottomSheetDialog(activity)
    val body = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(12.toPx, 16.toPx, 12.toPx, 24.toPx)
        background = GradientDrawable().apply {
            setColor(MaterialColors.getColor(preview, com.google.android.material.R.attr.colorSurface))
            cornerRadius = 22.toPx.toFloat()
        }
    }
    body.addView(TextView(activity).apply {
        setText(R.string.palette_title)
        textSize = 20f
        typeface = resources.getFont(R.font.poppins_bold)
        setPadding(6.toPx, 0, 0, 10.toPx)
    })
    val oled = PrefManager.getVal<Boolean>(PrefName.UseOLED) &&
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    val choices = mutableMapOf<Theme, TextView>()
    var selection = current
    val ink = MaterialColors.getColor(preview, com.google.android.material.R.attr.colorOnSurface)
    fun select(choice: Theme) {
        selection = choice
        choices.forEach { (option, button) ->
            val themed = ContextThemeWrapper(activity, ThemeManager.paletteStyle(option.theme, oled))
            val accent = MaterialColors.getColor(themed, androidx.appcompat.R.attr.colorPrimary, preview.primary)
            button.isSelected = choice == option
            button.background = GradientDrawable().apply {
                cornerRadius = 16.toPx.toFloat()
                setColor(if (button.isSelected) ColorUtils.setAlphaComponent(accent, 36)
                    else SettingsCardStyle.surfaceColor(button))
                if (button.isSelected) setStroke(1.toPx, accent)
            }
            button.setTextColor(if (button.isSelected) accent else ink)
            val swatch = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
                setSize(21.toPx, 21.toPx)
            }
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(swatch, null, null, null)
            if (choice == option) preview.showPalette(themed)
        }
    }
    val columns = if (resources.configuration.screenWidthDp < 350 || resources.configuration.fontScale > 1.2f) 1 else 2
    Theme.entries.chunked(columns).forEach { pair ->
        val row = LinearLayout(activity)
        pair.forEach { theme ->
            val button = TextView(activity).apply {
                text = theme.label
                textSize = 13f
                typeface = resources.getFont(R.font.poppins_semi_bold)
                minHeight = 56.toPx
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = 8.toPx
                setPadding(10.toPx, 6.toPx, 8.toPx, 6.toPx)
                isFocusable = true
                setOnClickListener { select(theme) }
            }
            choices[theme] = button
            row.addView(button, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                setMargins(4.toPx, 4.toPx, 4.toPx, 4.toPx)
            })
        }
        body.addView(row, MATCH_PARENT, WRAP_CONTENT)
    }
    body.addView(MaterialButton(activity).apply {
        setText(R.string.numbers_done)
        isAllCaps = false
        setOnClickListener {
            sheet.dismiss()
            if (selection != current) applyChoice(selection)
        }
    }, MATCH_PARENT, WRAP_CONTENT)
    sheet.setContentView(ScrollView(activity).apply { addView(body, MATCH_PARENT, WRAP_CONTENT) })
    select(current)
    sheet.setOnDismissListener { preview.showPalette(activity) }
    sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    sheet.show()
}
