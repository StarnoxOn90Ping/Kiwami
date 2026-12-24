package nox.kiwami.settings.presets

import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import nox.kiwami.R
import nox.kiwami.media.novel.novelreader.ExtraNovelReaderPrefs
import nox.kiwami.settings.saving.PrefManager
import org.json.JSONObject

internal data class NovelFont(
    val family: String = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_FONT_FAMILY, "Default"),
    val size: Int = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_FONT_SIZE_PX, 100),
    val bold: Boolean = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_BOLD_FONT, false)
) {
    constructor(data: JSONObject) : this(data.getString("family"), data.getInt("size"), data.getBoolean("bold"))

    fun json(): JSONObject = JSONObject().put("family", family).put("size", size).put("bold", bold)

    fun describe(host: AppCompatActivity) =
        "$family · $size%" + if (bold) " · " + host.getString(R.string.preset_bold) else ""

    fun save() {
        PrefManager.setCustomVal(ExtraNovelReaderPrefs.PREF_FONT_FAMILY, family)
        PrefManager.setCustomVal(ExtraNovelReaderPrefs.PREF_FONT_SIZE_PX, size)
        PrefManager.setCustomVal(ExtraNovelReaderPrefs.PREF_BOLD_FONT, bold)
    }

    companion object {
        val families = listOf("Default", "Sans-Serif", "Serif", "Monospace", "Poppins",
            "OpenDyslexic", "Cursive", "AccessibleDfA", "IA Writer Duospace")
    }
}

internal fun AppCompatActivity.chooseNovelFont(onSave: () -> Unit) {
    val font = NovelFont()
    val sheet = OptionsSheet(this, getString(R.string.preset_novel_font))
    val fonts = Spinner(this).apply {
        adapter = ArrayAdapter(context, R.layout.item_dropdown, NovelFont.families)
        setSelection(NovelFont.families.indexOf(font.family).coerceAtLeast(0))
    }
    sheet.add(fonts)
    val sample = sheet.label(getString(R.string.title_font_preview))
    val size = sheet.label("")
    val slider = SeekBar(this).apply {
        min = 50
        max = 300
        progress = font.size
        fun update(value: Int) {
            size.text = "$value%"
            sample.textSize = 16f * value / 100
        }
        update(progress)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) = update(value)
            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
        })
    }
    sheet.add(slider)
    val bold = CheckBox(this).apply {
        setText(R.string.preset_bold)
        isChecked = font.bold
        sample.paint.isFakeBoldText = isChecked
        setOnCheckedChangeListener { _, checked ->
            sample.paint.isFakeBoldText = checked
            sample.invalidate()
        }
    }
    sheet.add(bold)
    sheet.action(R.string.save, true) {
        NovelFont(fonts.selectedItem.toString(), slider.progress, bold.isChecked).save()
        sheet.close()
        onSave()
    }
    sheet.action(R.string.defaults_button) {
        fonts.setSelection(0)
        slider.progress = 100
        bold.isChecked = false
    }
    sheet.action(R.string.cancel) { sheet.close() }
    sheet.show()
}
