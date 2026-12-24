package nox.kiwami.settings.presets

import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.restartApp
import nox.kiwami.settings.SettingsCardStyle
import nox.kiwami.settings.reset.resetValue
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toPx
import nox.kiwami.util.ThemeSurface
import com.google.android.material.R as MaterialR

internal class OptionsSheet(private val host: AppCompatActivity, title: String) {
    private val dialog = BottomSheetDialog(host)
    private val body = LinearLayout(host).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(20.toPx, 24.toPx, 20.toPx, 32.toPx)
    }

    init {
        val surface = if (ThemeSurface.isOled(host)) host.getColor(R.color.bg_black)
            else MaterialColors.getColor(host, MaterialR.attr.colorSurface, javaClass.name)
        val scroll = NestedScrollView(host).apply {
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = 24.toPx.toFloat()
            }
            addView(body, MATCH_PARENT, WRAP_CONTENT)
        }
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            dialog.findViewById<View>(MaterialR.id.design_bottom_sheet)?.background = null
            dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        }
        label(title, 22f)
    }

    fun label(value: String, size: Float = 15f) = TextView(host).apply {
        text = value
        textSize = size
        if (size >= 17f) typeface = resources.getFont(R.font.poppins_bold)
        setPadding(0, 6.toPx, 0, 8.toPx)
        body.addView(this, MATCH_PARENT, WRAP_CONTENT)
    }

    fun add(view: View) = body.addView(view, MATCH_PARENT, WRAP_CONTENT)

    fun action(id: Int, filled: Boolean = false, click: () -> Unit) {
        val style = if (filled) MaterialR.attr.materialButtonStyle else MaterialR.attr.materialButtonOutlinedStyle
        add(MaterialButton(host, null, style).apply {
            setText(id)
            isAllCaps = false
            cornerRadius = 28.toPx
            minimumHeight = 56.toPx
            setOnClickListener { click() }
        })
    }

    fun show() = dialog.show()
    fun close() = dialog.dismiss()
    fun onDismiss(block: () -> Unit) = dialog.setOnDismissListener { block() }
}

internal class PresetSheets(private val host: AppCompatActivity) {
    private fun text(id: Int, vararg args: Any) = if (args.isEmpty()) host.getString(id) else host.getString(id, *args)
    private fun message(id: Int) = Toast.makeText(host, id, Toast.LENGTH_LONG).show()
    private var items = emptyList<Preset>()
    private var busy = false

    fun open() = load(null)

    private fun load(updated: List<Preset>?) {
        if (busy) return
        busy = true
        host.lifecycleScope.launch {
            try {
                items = withContext(Dispatchers.IO) {
                    if (updated != null) PresetStore.save(host, items, updated)
                    PresetStore.read(host)
                }
                if (!host.isFinishing && !host.isDestroyed) list()
            } catch (e: Exception) {
                if (!host.isDestroyed) message(R.string.preset_error)
            } finally {
                busy = false
            }
        }
    }

    private fun list() {
        val sheet = OptionsSheet(host, text(R.string.settings_presets))
        sheet.label(text(R.string.preset_local))
        if (items.isEmpty()) sheet.label(text(R.string.preset_empty), 18f)
        items.forEachIndexed { index, preset ->
            val row = LinearLayout(host).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16.toPx, 10.toPx, 8.toPx, 10.toPx)
                SettingsCardStyle.card(this, index == 0, index == items.lastIndex, 16)
            }
            val summary = listOf(PrefName.Theme, PrefName.DarkMode, PrefName.LayoutNovel).mapNotNull { key ->
                preset.values[key]?.takeIf { PresetStore.available(key) }?.let { host.resetValue(key, it, emptyMap()) }
            }.joinToString(" · ")
            row.addView(TextView(host).apply {
                text = preset.name + "\n" + summary +
                    preset.font?.takeIf { PresetStore.mediaEnabled() }?.let { " · ${it.size}%" }.orEmpty()
                textSize = 16f
                minimumHeight = 48.toPx
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { review(preset, sheet) }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            row.addView(TextView(host).apply {
                text = "•••"
                gravity = Gravity.CENTER
                contentDescription = host.getString(R.string.preset_more, preset.name)
                setOnClickListener { manage(preset, sheet) }
            }, 48.toPx, 48.toPx)
            sheet.add(row)
        }
        sheet.label(text(R.string.preset_scope))
        sheet.action(R.string.preset_save, true) { name(null, sheet) }
        sheet.show()
    }

    private fun save(parent: OptionsSheet, updated: List<Preset>) {
        parent.close()
        load(updated)
    }

    private fun name(old: Preset?, parent: OptionsSheet) {
        val sheet = OptionsSheet(host, text(if (old == null) R.string.preset_save else R.string.preset_rename))
        val input = EditText(host).apply {
            hint = host.getString(R.string.preset_name)
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(48))
            setText(old?.name.orEmpty())
            selectAll()
        }
        sheet.add(input)
        sheet.action(R.string.save, true) {
            val value = input.text.toString().trim()
            if (value.isBlank() || items.any { it != old && it.name.equals(value, true) }) {
                input.error = text(R.string.preset_invalid)
            } else {
                sheet.close()
                save(parent, if (old == null) items + PresetStore.capture(value)
                    else items.map { if (it == old) it.copy(name = value) else it })
            }
        }
        sheet.action(R.string.cancel) { sheet.close() }
        sheet.show()
    }

    private fun manage(preset: Preset, parent: OptionsSheet) {
        val menu = OptionsSheet(host, preset.name)
        menu.action(R.string.apply) {
            menu.close()
            review(preset, parent)
        }
        menu.action(R.string.preset_rename) {
            menu.close()
            name(preset, parent)
        }
        fun confirm(delete: Boolean) {
            menu.close()
            val title = if (delete) R.string.preset_delete else R.string.preset_replace
            val sheet = OptionsSheet(host, text(title, preset.name))
            sheet.action(if (delete) R.string.delete else R.string.save, true) {
                sheet.close()
                save(parent, if (delete) items - preset else items.map {
                    if (it == preset) it.updated() else it
                })
            }
            sheet.action(R.string.cancel) { sheet.close() }
            sheet.show()
        }
        menu.action(R.string.preset_update) { confirm(false) }
        menu.action(R.string.delete) { confirm(true) }
        menu.show()
    }

    private fun review(preset: Preset, parent: OptionsSheet) {
        val changes = preset.changes()
        val font = preset.font?.takeIf { PresetStore.mediaEnabled() && it != NovelFont() }
        if (changes.isEmpty() && font == null) return message(R.string.preset_same)
        val sheet = OptionsSheet(host, text(R.string.preset_apply, preset.name))
        val current = PresetStore.capture(preset.name)
        if (current.font != null && font != null) {
            sheet.label(text(R.string.preset_novel_font) + "\n" +
                current.font.describe(host) + " → " + font.describe(host))
        }
        fun describe(source: Preset, key: PrefName): String {
            val value = source.values.getValue(key)
            if (key == PrefName.DefaultSpeed) {
                val speeds = speedChoices(source.values[PrefName.CursedSpeeds] == true)
                return "${speeds.getOrNull(value as Int) ?: 1f}×"
            }
            return host.resetValue(key, value, emptyMap())
        }
        changes.forEach { (key, _) ->
            val before = describe(current, key)
            val after = describe(preset, key)
            sheet.label(text(PresetStore.title(key)) + "\n" + before + " → " + after)
        }
        sheet.label(text(R.string.preset_restart))
        sheet.action(R.string.apply, true) {
            sheet.close()
            if (current != PresetStore.capture(preset.name)) {
                message(R.string.preset_error)
            } else {
                runCatching { preset.applyChanges() }.onSuccess {
                    parent.close()
                    host.restartApp()
                }.onFailure { message(R.string.preset_error) }
            }
        }
        sheet.action(R.string.cancel) { sheet.close() }
        sheet.show()
    }
}
