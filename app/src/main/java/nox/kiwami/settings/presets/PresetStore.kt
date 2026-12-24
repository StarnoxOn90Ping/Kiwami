package nox.kiwami.settings.presets

import android.content.Context
import android.util.AtomicFile
import nox.kiwami.R
import nox.kiwami.settings.definition.SettingDefinitions
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class Preset(val name: String, val values: Map<PrefName, Any>) {
    fun changes() = values.filter { (key, value) -> PrefManager.getVal<Any>(key) != value }

    fun applyChanges() {
        val changes = changes()
        val previous = changes.keys.associateWith { PrefManager.getVal<Any>(it) }
        try {
            changes.forEach { (key, value) -> PrefManager.setVal(key, value) }
        } catch (failure: Exception) {
            previous.forEach { (key, value) -> PrefManager.setVal(key, value) }
            throw failure
        }
    }
}

internal object PresetStore {
    private val titles by lazy {
        val allowed = setOf(
            PrefName.UseOLED, PrefName.UseSystemFont, PrefName.UseMaterialYou,
            PrefName.UseCustomTheme, PrefName.CustomThemeInt, PrefName.UseSourceTheme,
            PrefName.ImmersiveMode, PrefName.SmallView, PrefName.AiringDotPosition,
            PrefName.EpisodeNumbersStyle, PrefName.CarouselClearLogo, PrefName.BannerAnimations,
            PrefName.LayoutAnimations, PrefName.WatchedShimmer, PrefName.AutoPlay,
            PrefName.AutoSkipOPED, PrefName.AutoSkipRecap, PrefName.AutoSkipFiller,
            PrefName.FocusPause, PrefName.Gestures, PrefName.DoubleTap, PrefName.FastForward,
            PrefName.SeekTime, PrefName.SkipTime, PrefName.Subtitles, PrefName.FontSize,
            PrefName.AutoDetectWebtoon, PrefName.LayoutReader, PrefName.Direction,
            PrefName.DualPageModeReader, PrefName.TrueColors, PrefName.CropBorders,
            PrefName.Rotation, PrefName.HorizontalScrollBar, PrefName.Padding,
            PrefName.KeepScreenOn, PrefName.HideScrollBar, PrefName.HidePageNumbers,
            PrefName.OverScrollMode, PrefName.VolumeButtonsReader, PrefName.WrapImages,
            PrefName.LayoutNovel, PrefName.DualPageModeNovel, PrefName.LineHeight,
            PrefName.Margin, PrefName.MaxInlineSize, PrefName.MaxBlockSize,
            PrefName.UseDarkThemeNovel, PrefName.UseOledThemeNovel,
            PrefName.KeepScreenOnNovel, PrefName.VolumeButtonsNovel
        )
        buildMap<PrefName, Int> {
            put(PrefName.Theme, R.string.theme)
            put(PrefName.DarkMode, R.string.defaults_mode)
            put(PrefName.AnimationSpeed, R.string.animation_speed)
            SettingDefinitions.all.forEach { row ->
                val key = row.key
                if (key != null && key in allowed) put(key, row.title)
            }
        }
    }

    fun title(key: PrefName) = titles.getValue(key)
    fun capture(name: String) = Preset(name, titles.keys.associateWith { PrefManager.getVal<Any>(it) })

    private fun file(context: Context) = AtomicFile(File(context.filesDir, "settings_presets.json"))

    @Synchronized
    fun read(context: Context): List<Preset> {
        val file = file(context)
        val json = try {
            file.openRead().bufferedReader().use { it.readText() }
        } catch (missing: java.io.FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return emptyList()
        }
        val array = JSONArray(json)
        return List(array.length()) { index ->
            val entry = array.getJSONObject(index)
            val data = entry.getJSONObject("values")
            val values = titles.keys.filter { data.has(it.name) }.associateWith { key ->
                when (key.data.default) {
                    is Boolean -> data.getBoolean(key.name)
                    is Int -> data.getInt(key.name)
                    is Float -> data.getDouble(key.name).toFloat()
                    is String -> data.getString(key.name)
                    else -> error(key.name)
                }
            }
            Preset(entry.getString("name"), values)
        }
    }

    @Synchronized
    fun save(context: Context, before: List<Preset>, after: List<Preset>) {
        check(read(context) == before)
        val array = JSONArray()
        after.forEach { preset ->
            val data = JSONObject()
            preset.values.forEach { (key, value) -> data.put(key.name, value) }
            array.put(JSONObject().put("name", preset.name).put("values", data))
        }
        val file = file(context)
        val stream = file.startWrite()
        try {
            stream.write(array.toString().toByteArray())
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }
}
