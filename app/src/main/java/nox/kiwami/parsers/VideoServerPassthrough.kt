package nox.kiwami.parsers

import nox.kiwami.FileUrl
import nox.kiwami.util.Logger
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import okhttp3.Request
import org.json.JSONObject
import java.net.MalformedURLException
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

class VideoServerPassthrough(private val videoServer: VideoServer) : VideoExtractor() {
    override val server: VideoServer
        get() = videoServer

    override suspend fun extract(): VideoContainer {
        val vidList = listOfNotNull(videoServer.video?.let { aniVideoToSaiVideo(it) })
        val headersMap = videoServer.video?.headers?.toMultimap()?.mapValues { it.value.joinToString() } ?: mapOf()
        val videoUrl = vidList.firstOrNull()?.file?.url ?: ""
        val subList = videoServer.video?.subtitleTracks?.map { trackToSubtitle(it, videoUrl, headersMap) } ?: emptyList()
        val audioList = videoServer.video?.audioTracks ?: emptyList()

        return if (vidList.isNotEmpty()) {
            VideoContainer(vidList, subList, audioList)
        } else {
            throw Exception("No videos found")
        }
    }

    private fun aniVideoToSaiVideo(aniVideo: Video): nox.kiwami.parsers.Video {
        val number = Regex("""\d+""").find(aniVideo.quality)?.value?.toInt() ?: 0

        val videoUrl = aniVideo.videoUrl.takeIf { it.isNotBlank() && it != "null" }
            ?: aniVideo.url.takeIf { it.isNotBlank() && it != "null" }
            ?: throw Exception("Video URL is null")

        var format: VideoType?

        try {
            val urlObj = URL(videoUrl)
            val path = urlObj.path
            val query = urlObj.query

            format = getVideoType(path)

            if (format == null && query != null) {
                val queryPairs: List<Pair<String, String>> = query.split("&").mapNotNull {
                    val idx = it.indexOf("=")
                    if (idx != -1) {
                        val key = runCatching { URLDecoder.decode(it.substring(0, idx), "UTF-8") }.getOrNull() ?: ""
                        val value = runCatching { URLDecoder.decode(it.substring(idx + 1), "UTF-8") }.getOrNull() ?: ""
                        Pair(key, value)
                    } else null
                }

                val typeParam = queryPairs.find { it.first.equals("type", ignoreCase = true) }?.second ?: ""
                if (typeParam.isNotBlank()) {
                    format = getVideoType(typeParam)
                }

                if (format == null) {
                    val targetParam = queryPairs.find { it.first == "url" || it.first == "file" }?.second ?: ""
                    if (targetParam.isNotBlank()) {
                        format = getVideoType(targetParam)
                    }
                }

                if (format == null && (videoUrl.contains(".m3u8", ignoreCase = true) || query.contains(".m3u8", ignoreCase = true))) {
                    format = VideoType.M3U8
                }
            }

            if (format == null) {
                if (StreamTypeDetector.isLocalMp4(urlObj)) {
                    format = VideoType.CONTAINER
                } else if (StreamTypeDetector.isLocalhost(urlObj)) {
                    if (StreamTypeDetector.isLocalDash(urlObj)) {
                        format = VideoType.DASH
                    } else {
                        format = VideoType.M3U8
                    }
                }
            }

            if (format == null) {
                val titleOrQuality = "${aniVideo.videoTitle} ${aniVideo.quality}"
                if (titleOrQuality.contains("hls", ignoreCase = true) || titleOrQuality.contains("m3u8", ignoreCase = true)) {
                    format = VideoType.M3U8
                } else if (titleOrQuality.contains("dash", ignoreCase = true) || titleOrQuality.contains("mpd", ignoreCase = true)) {
                    format = VideoType.DASH
                }
            }

            if (format == null) {
                Logger.log("Unknown video format: $videoUrl")
                format = VideoType.CONTAINER
            }
        } catch (malformed: MalformedURLException) {
            throw malformed
        }
        val headersMap: Map<String, String> =
            aniVideo.headers?.toMultimap()?.mapValues { it.value.joinToString() } ?: mapOf()


        return Video(
            number,
            format!!,
            FileUrl(videoUrl, headersMap),
            null,
            null,
            parseDrmInfo(aniVideo.internalData),
            preferred = aniVideo.preferred
        )
    }

    private fun parseDrmInfo(internalData: String): DrmInfo? {
        if (internalData.isBlank()) return null
        return runCatching {
            val obj = JSONObject(internalData)
            val licenseUrl = obj.optString("licenseUrl")
            if (licenseUrl.isBlank()) return null

            fun headersOf(source: JSONObject?, name: String) =
                source?.optJSONObject(name)?.let { json ->
                    json.keys().asSequence().associateWith { key -> json.optString(key) }
                } ?: mapOf()

            val offline = obj.optJSONObject("offline")?.let { off ->
                val manifest = off.optString("manifestUrl")
                val offlineLicense = off.optString("licenseUrl")
                if (manifest.isBlank() || offlineLicense.isBlank()) {
                    null
                } else {
                    OfflineDrmInfo(
                        manifestUrl = manifest,
                        licenseUrl = offlineLicense,
                        licenseHeaders = headersOf(off, "licenseHeaders"),
                        headers = headersOf(off, "headers"),
                    )
                }
            }

            DrmInfo(
                scheme = obj.optString("drmScheme").ifBlank { "widevine" },
                licenseUrl = licenseUrl,
                licenseHeaders = headersOf(obj, "licenseHeaders"),
                offline = offline,
            )
        }.getOrNull()
    }

    private fun getVideoType(fileName: String): VideoType? {
        val type = when {
            fileName.endsWith(".mp4", ignoreCase = true) || fileName.endsWith(
                ".mkv",
                ignoreCase = true
            ) || fileName.endsWith(
                ".webm",
                ignoreCase = true
            ) || fileName.contains("/mp4", ignoreCase = true) ||
                    fileName.contains("format=mp4", ignoreCase = true) -> VideoType.CONTAINER

            fileName.endsWith(".m3u8", ignoreCase = true) ||
                    fileName.contains(".m3u8", ignoreCase = true) ||
                    fileName.contains("/m3u8", ignoreCase = true) ||
                    fileName.contains("/pl/", ignoreCase = true) ||
                    fileName.contains("/playlist/", ignoreCase = true) ||
                    fileName.contains("/hls/", ignoreCase = true) ||
                    fileName.contains("format=m3u8", ignoreCase = true) ||
                    fileName.contains("type=m3u8", ignoreCase = true) ||
                    fileName.equals("m3u8", ignoreCase = true) -> VideoType.M3U8
            fileName.endsWith(".mpd", ignoreCase = true) ||
                    fileName.contains(".mpd", ignoreCase = true) ||
                    fileName.contains("/mpd", ignoreCase = true) ||
                    fileName.contains("/dash/", ignoreCase = true) ||
                    fileName.contains("format=mpd", ignoreCase = true) -> VideoType.DASH
            else -> null
        }

        return type
    }

    @Suppress("unused")
    private fun headRequest(fileName: String, networkHelper: NetworkHelper): VideoType? {
        return try {
            Logger.log("attempting head request for $fileName")
            val request = Request.Builder()
                .url(fileName)
                .head()
                .build()

            networkHelper.client.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")
                val contentDisposition = response.header("Content-Disposition")

                if (contentType != null) {
                    when {
                        contentType.contains("mpegurl", ignoreCase = true) -> VideoType.M3U8
                        contentType.contains("dash", ignoreCase = true) -> VideoType.DASH
                        contentType.contains("mp4", ignoreCase = true) -> VideoType.CONTAINER
                        else -> null
                    }
                } else if (contentDisposition != null) {
                    when {
                        contentDisposition.contains("mpegurl", ignoreCase = true) -> VideoType.M3U8
                        contentDisposition.contains("dash", ignoreCase = true) -> VideoType.DASH
                        contentDisposition.contains("mp4", ignoreCase = true) -> VideoType.CONTAINER
                        else -> null
                    }
                } else {
                    Logger.log("failed head request for $fileName")
                    null
                }

            }
        } catch (e: Exception) {
            Logger.log("Exception in headRequest: $e")
            null
        }

    }

    private fun trackToSubtitle(
        track: Track,
        videoUrl: String = "",
        headers: Map<String, String> = emptyMap()
    ): Subtitle {
        val resolvedUrl = nox.kiwami.media.anime.player.PlayerSubtitleManager.resolveSubtitleUrl(track.url, videoUrl)
        var type = findSubtitleTypeFromUrl(resolvedUrl)
        if (type == SubtitleType.UNKNOWN) {
            val lower = resolvedUrl.lowercase(Locale.ROOT)
            type = when {
                lower.contains(".ass") || lower.contains(".ssa") || lower.contains("format=ass") -> SubtitleType.ASS
                lower.contains(".vtt") || lower.contains("format=vtt") -> SubtitleType.VTT
                lower.contains(".srt") || lower.contains("format=srt") -> SubtitleType.SRT
                else -> SubtitleType.VTT
            }
        }
        return Subtitle(track.lang, FileUrl(resolvedUrl, headers), type)
    }

    private fun findSubtitleTypeFromUrl(url: String): SubtitleType {
        val normalizedUrl = url.substringBefore('#').substringBefore('?')
        val fromPath = extensionToSubtitleType(normalizedUrl)
        if (fromPath != SubtitleType.UNKNOWN) return fromPath

        val encodedCandidate =
            try {
                val query = URL(url).query ?: return SubtitleType.UNKNOWN
                query
                    .split('&')
                    .asSequence()
                    .mapNotNull { part ->
                        val idx = part.indexOf('=')
                        if (idx == -1) null else URLDecoder.decode(part.substring(idx + 1), "UTF-8")
                    }.firstOrNull { value ->
                        extensionToSubtitleType(value) != SubtitleType.UNKNOWN
                    }
            } catch (_: Exception) {
                null
            }

        return extensionToSubtitleType(encodedCandidate ?: "")
    }

    private fun extensionToSubtitleType(value: String): SubtitleType {
        val lower = value.lowercase(Locale.ROOT)
        return when {
            hasExtensionMarker(lower, ".vtt") -> SubtitleType.VTT
            hasExtensionMarker(lower, ".ass", ".ssa") -> SubtitleType.ASS
            hasExtensionMarker(lower, ".srt") -> SubtitleType.SRT
            else -> SubtitleType.UNKNOWN
        }
    }

    private fun hasExtensionMarker(value: String, vararg extensions: String): Boolean {
        val base = value.substringBefore('#').substringBefore('?').substringBefore('&')
        return extensions.any { ext ->
            base.endsWith(ext)
        }
    }
}
