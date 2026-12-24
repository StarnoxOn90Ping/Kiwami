package nox.kiwami.settings.presets

import android.content.Context
import android.util.AtomicFile
import android.widget.Toast
import nox.kiwami.R
import nox.kiwami.media.novel.novelreader.ExtraNovelReaderPrefs
import nox.kiwami.settings.CurrentNovelReaderSettings
import nox.kiwami.settings.CurrentReaderSettings
import nox.kiwami.settings.saving.PrefManager
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.reflect.KMutableProperty0

internal data class NovelTypography(
    var size: Int = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_FONT_SIZE_PX, 100),
    var family: String = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_FONT_FAMILY, "Default"),
    var bold: Boolean = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_BOLD_FONT, false),
    var scrolling: Boolean = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_AUTO_SCROLL, false),
    var speed: Float = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_AUTO_SCROLL_SPEED, 3f)
)

internal class TitleOptions(private val host: Context, kind: String, id: String) {
    private val file = AtomicFile(File(host.filesDir,
        "title_options/${kind}_${UUID.nameUUIDFromBytes(id.toByteArray())}.json"))
    private var readable = true
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pending: JSONObject? = null
    private val commit = Runnable { flush() }

    private var saved = try {
        JSONObject(file.openRead().bufferedReader().use { it.readText() })
    } catch (_: java.io.FileNotFoundException) {
        null
    } catch (_: Exception) {
        readable = false
        errorMessage()
        JSONObject()
    }

    private fun errorMessage() = Toast.makeText(host, R.string.title_options_error, Toast.LENGTH_LONG).show()

    val exists get() = saved != null
    val speed get() = saved?.optDouble("speed")?.toFloat()?.takeIf { it.isFinite() && it in 0.25f..50f }

    fun saveSpeed(value: Float?) = write(JSONObject().put("speed", value))

    fun flush() {
        handler.removeCallbacks(commit)
        val data = pending ?: return
        pending = null
        write(data)
    }

    private fun queue(data: JSONObject) {
        if (!readable || data.toString() == (pending ?: saved)?.toString()) return
        pending = data
        handler.removeCallbacks(commit)
        if (data.length() == 0) flush() else handler.postDelayed(commit, 180L)
    }

    private fun write(data: JSONObject): Boolean {
        if (!readable) {
            errorMessage()
            return false
        }
        if (data.toString() == saved?.toString()) return true
        return try {
            val stream = file.startWrite()
            try {
                stream.write(data.toString().toByteArray())
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
            saved = data
            true
        } catch (_: Exception) {
            errorMessage()
            false
        }
    }

    private inner class Fields(val loading: Boolean) {
        val data = JSONObject()

        fun <T : Any> field(name: String, property: KMutableProperty0<T>, fallback: T) {
            if (!loading) {
                val value = property.get()
                if (value != fallback) data.put(name, if (value is Enum<*>) value.ordinal else value)
                return
            }
            val source = saved ?: return
            if (!source.has(name)) return
            val value: Any = when (fallback) {
                is Boolean -> source.optBoolean(name, fallback)
                is Int -> source.optInt(name, fallback)
                is Float -> source.optDouble(name, fallback.toDouble()).toFloat()
                is String -> source.optString(name, fallback)
                is Enum<*> -> fallback.javaClass.enumConstants?.getOrNull(source.optInt(name, -1)) ?: fallback
                else -> fallback
            }
            @Suppress("UNCHECKED_CAST")
            property.set(value as T)
        }

        fun finish() {
            if (!loading) queue(data)
        }
    }

    fun manga(
        loading: Boolean, current: CurrentReaderSettings, base: CurrentReaderSettings
    ) {
        with(Fields(loading)) {
            field("direction", current::direction, base.direction)
            field("layout", current::layout, base.layout)
            field("dualPageMode", current::dualPageMode, base.dualPageMode)
            field("overScrollMode", current::overScrollMode, base.overScrollMode)
            field("trueColors", current::trueColors, base.trueColors)
            field("rotation", current::rotation, base.rotation)
            field("padding", current::padding, base.padding)
            field("hideScrollBar", current::hideScrollBar, base.hideScrollBar)
            field("hidePageNumbers", current::hidePageNumbers, base.hidePageNumbers)
            field("horizontalScrollBar", current::horizontalScrollBar, base.horizontalScrollBar)
            field("keepScreenOn", current::keepScreenOn, base.keepScreenOn)
            field("volumeButtons", current::volumeButtons, base.volumeButtons)
            field("wrapImages", current::wrapImages, base.wrapImages)
            field("longClickImage", current::longClickImage, base.longClickImage)
            field("cropBorders", current::cropBorders, base.cropBorders)
            field("cropBorderThreshold", current::cropBorderThreshold, base.cropBorderThreshold)
            field("dataSaverMode", current::dataSaverMode, base.dataSaverMode)
            field("dataSaverImageQuality", current::dataSaverImageQuality, base.dataSaverImageQuality)
            field("dataSaverImageFormatJpeg", current::dataSaverImageFormatJpeg, base.dataSaverImageFormatJpeg)
            field("dataSaverIgnoreJpeg", current::dataSaverIgnoreJpeg, base.dataSaverIgnoreJpeg)
            field("dataSaverIgnoreGif", current::dataSaverIgnoreGif, base.dataSaverIgnoreGif)
            field("dataSaverServer", current::dataSaverServer, base.dataSaverServer)
            field("dataSaverColorBW", current::dataSaverColorBW, base.dataSaverColorBW)
            field("oneHandZoom", current::oneHandZoom, base.oneHandZoom)
            field("autoScroll", current::autoScroll, base.autoScroll)
            field("autoScrollSpeed", current::autoScrollSpeed, base.autoScrollSpeed)
            field("backgroundColor", current::backgroundColor, base.backgroundColor)
            field("defaultRotation", current::defaultRotation, base.defaultRotation)
            field("continuousSidePadding", current::continuousSidePadding, base.continuousSidePadding)
            field("eInkFlash", current::eInkFlash, base.eInkFlash)
            field("imageQuality", current::imageQuality, base.imageQuality)
            field("webGpuRenderer", current::webGpuRenderer, base.webGpuRenderer)
            field("preloadAmount", current::preloadAmount, base.preloadAmount)
            field("alwaysShowChapterTransition", current::alwaysShowChapterTransition, base.alwaysShowChapterTransition)
            finish()
        }
    }

    fun novel(
        loading: Boolean, current: CurrentNovelReaderSettings, base: CurrentNovelReaderSettings,
        font: NovelTypography, baseFont: NovelTypography
    ) {
        with(Fields(loading)) {
            field("currentThemeName", current::currentThemeName, base.currentThemeName)
            field("layout", current::layout, base.layout)
            field("dualPageMode", current::dualPageMode, base.dualPageMode)
            field("lineHeight", current::lineHeight, base.lineHeight)
            field("margin", current::margin, base.margin)
            field("justify", current::justify, base.justify)
            field("hyphenation", current::hyphenation, base.hyphenation)
            field("useDarkTheme", current::useDarkTheme, base.useDarkTheme)
            field("useOledTheme", current::useOledTheme, base.useOledTheme)
            field("invert", current::invert, base.invert)
            field("maxInlineSize", current::maxInlineSize, base.maxInlineSize)
            field("maxBlockSize", current::maxBlockSize, base.maxBlockSize)
            field("horizontalScrollBar", current::horizontalScrollBar, base.horizontalScrollBar)
            field("keepScreenOn", current::keepScreenOn, base.keepScreenOn)
            field("volumeButtons", current::volumeButtons, base.volumeButtons)
            field("size", font::size, baseFont.size)
            field("family", font::family, baseFont.family)
            field("bold", font::bold, baseFont.bold)
            field("scrolling", font::scrolling, baseFont.scrolling)
            field("speed", font::speed, baseFont.speed)
            finish()
        }
    }
}
