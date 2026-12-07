package nox.kiwami.media.anime.player

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MimeTypes
import nox.kiwami.connections.subtitles.OpenSubRestItem
import nox.kiwami.connections.subtitles.OpenSubtitlesRestApi
import nox.kiwami.connections.subtitles.StremioSub
import nox.kiwami.connections.subtitles.SubSourceSub
import nox.kiwami.connections.subtitles.SubSourceSubtitles
import nox.kiwami.connections.subtitles.WyzieSub
import nox.kiwami.snackString
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

internal class OnlineSubtitleLoader(
    private val activity: AppCompatActivity,
    private val onFileReady: (File, String, String, String, String, String) -> Unit
) {
    fun loadFromUrl(url: String, id: String, lang: String, displayName: String = lang, provider: String = "Online") {
        activity.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val client = Injekt.get<NetworkHelper>().client
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        withContext(Dispatchers.Main) {
                            snackString("Failed to download subtitle: HTTP ${response.code}", activity)
                        }
                        return@launch
                    }

                    val subtitleContent = response.body?.string()
                    if (subtitleContent.isNullOrEmpty()) {
                        withContext(Dispatchers.Main) {
                            snackString("Subtitle file is empty", activity)
                        }
                        return@launch
                    }

                    val detectedFormat = when {
                        subtitleContent.trimStart().startsWith("WEBVTT") -> "VTT"
                        subtitleContent.contains("[Script Info]") || subtitleContent.contains("\\[Events\\]") -> "ASS"
                        subtitleContent.contains("<tt ") || subtitleContent.contains("<tt>") -> "TTML"
                        else -> "SRT"
                    }

                    val cleanedContent = if (detectedFormat == "ASS") {
                        stripAssPositioning(subtitleContent)
                    } else {
                        subtitleContent
                    }

                    val mimeType = when (detectedFormat) {
                        "VTT" -> MimeTypes.TEXT_VTT
                        "ASS" -> MimeTypes.TEXT_SSA
                        "TTML" -> MimeTypes.APPLICATION_TTML
                        else -> MimeTypes.APPLICATION_SUBRIP
                    }

                    val extension = when (detectedFormat) {
                        "VTT" -> "vtt"
                        "ASS" -> "ass"
                        "TTML" -> "ttml"
                        else -> "srt"
                    }

                    val subtitleFile = File(activity.cacheDir, "online_subtitle_${id.hashCode()}.$extension")
                    subtitleFile.writeText(cleanedContent)

                    withContext(Dispatchers.Main) {
                        onFileReady(subtitleFile, lang, mimeType, displayName, id, provider)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    snackString("Failed to load subtitle: ${e.message}", activity)
                }
            }
        }
    }

    fun loadStremio(subtitle: StremioSub, displayName: String = subtitle.lang, provider: String = "OpenSubtitles") {
        loadFromUrl(subtitle.url, subtitle.id.ifBlank { subtitle.url }, subtitle.lang, displayName, provider)
    }

    fun loadWyzie(subtitle: WyzieSub) {
        val display = subtitle.displayLabel.ifBlank { subtitle.language }
        loadFromUrl(subtitle.url, subtitle.url, subtitle.language, display, "Wyzie")
    }

    fun loadSubSource(sub: SubSourceSub) {
        activity.lifecycleScope.launch(Dispatchers.IO) {
            val result = SubSourceSubtitles.downloadSubtitleContent(sub.id)
            if (result != null) {
                val (filename, content) = result
                val detectedFormat = when {
                    filename.endsWith(".vtt", ignoreCase = true) || content.trimStart().startsWith("WEBVTT") -> "VTT"
                    filename.endsWith(".ass", ignoreCase = true) || filename.endsWith(".ssa", ignoreCase = true) || content.contains("[Script Info]") -> "ASS"
                    filename.endsWith(".ttml", ignoreCase = true) || content.contains("<tt>") -> "TTML"
                    else -> "SRT"
                }
                val cleaned = if (detectedFormat == "ASS") stripAssPositioning(content) else content
                val mimeType = when (detectedFormat) {
                    "VTT" -> MimeTypes.TEXT_VTT
                    "ASS" -> MimeTypes.TEXT_SSA
                    "TTML" -> MimeTypes.APPLICATION_TTML
                    else -> MimeTypes.APPLICATION_SUBRIP
                }
                val ext = when (detectedFormat) {
                    "VTT" -> "vtt"
                    "ASS" -> "ass"
                    "TTML" -> "ttml"
                    else -> "srt"
                }
                val cacheFile = File(activity.cacheDir, "online_subtitle_${sub.id.hashCode()}.$ext")
                cacheFile.writeText(cleaned)
                val display = sub.releaseName.ifBlank { sub.lang }
                withContext(Dispatchers.Main) {
                    onFileReady(cacheFile, sub.lang, mimeType, display, sub.id, "SubSource")
                }
            } else {
                withContext(Dispatchers.Main) {
                    snackString("Failed to download SubSource subtitle", activity)
                }
            }
        }
    }

    fun loadOpenSubRest(item: OpenSubRestItem) {
        activity.lifecycleScope.launch(Dispatchers.IO) {
            val downloadUrl = OpenSubtitlesRestApi.getDownloadUrl(item.fileId)
            if (downloadUrl != null) {
                val display = item.fileName.ifBlank { item.language }
                loadFromUrl(downloadUrl, item.fileId.toString(), item.language, display, "OpenSubtitles")
            } else {
                withContext(Dispatchers.Main) {
                    snackString("Failed to get OpenSubtitles download link", activity)
                }
            }
        }
    }
}
