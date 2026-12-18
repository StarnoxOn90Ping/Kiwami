package nox.kiwami.download

import android.app.Application
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.tracking.ListOverlay
import nox.kiwami.connections.tracking.ListUpdate
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.media.Media
import nox.kiwami.media.MediaType
import nox.kiwami.media.anime.getEpisode
import nox.kiwami.util.Logger
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap

object DownloadMediaStore {
    private const val MEDIA_FILE = "media.json"
    private const val REINDEX_GAP_MS = 60_000L

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val syncedEpisodes = ConcurrentHashMap<Int, Int>()
    private val FALLBACK_TITLE = Regex("^Episode \\d+(\\.\\d+)?$")
    private val locations = ConcurrentHashMap<Int, Pair<MediaType, String>>()
    private var indexedAt = 0L

    fun apply(update: ListUpdate) {
        scope.launch {
            patch(update.mediaId) { json ->
                update.progress?.let { json.addProperty("userProgress", it) }
                update.progressVolumes?.let { json.addProperty("userProgressVolumes", it) }
                update.scoreRaw?.let { json.addProperty("userScore", it) }
                update.repeat?.let { json.addProperty("userRepeat", it) }
                update.status?.let { json.addProperty("userStatus", it) }
                update.isPrivate?.let { json.addProperty("isListPrivate", it) }
                update.startedAt?.let { json.add("userStartedAt", gson.toJsonTree(it)) }
                update.completedAt?.let { json.add("userCompletedAt", gson.toJsonTree(it)) }
            }
        }
    }

    fun clear(mediaId: Int) {
        scope.launch {
            patch(mediaId) { json ->
                json.remove("userProgress")
                json.remove("userProgressVolumes")
                json.remove("userStatus")
                json.remove("userListId")
                json.addProperty("userScore", 0)
                json.addProperty("userRepeat", 0)
                json.add("userStartedAt", gson.toJsonTree(FuzzyDate()))
                json.add("userCompletedAt", gson.toJsonTree(FuzzyDate()))
            }
        }
    }

    suspend fun adopt(target: Media, fresh: Media): Boolean {
        val before = fingerprint(target)
        if (TrackerAccounts.anilistConnected) {
            target.userListId = fresh.userListId
            target.isListPrivate = fresh.isListPrivate
            target.userProgress = fresh.userProgress
            target.userProgressVolumes = fresh.userProgressVolumes
            target.userStatus = fresh.userStatus
            target.userScore = fresh.userScore
            target.userRepeat = fresh.userRepeat
            target.userUpdatedAt = fresh.userUpdatedAt
            target.userStartedAt = fresh.userStartedAt
            target.userCompletedAt = fresh.userCompletedAt
        } else {
            ListOverlay.apply(target)
        }
        target.status = fresh.status ?: target.status
        target.meanScore = fresh.meanScore ?: target.meanScore
        target.endDate = fresh.endDate ?: target.endDate
        target.anime?.let {
            it.nextAiringEpisode = fresh.anime?.nextAiringEpisode
            it.nextAiringEpisodeTime = fresh.anime?.nextAiringEpisodeTime
            it.totalEpisodes = fresh.anime?.totalEpisodes ?: it.totalEpisodes
        }
        target.manga?.let {
            it.totalChapters = fresh.manga?.totalChapters ?: it.totalChapters
            it.totalVolumes = fresh.manga?.totalVolumes ?: it.totalVolumes
        }
        val wrote = patch(target.id) { json ->
            putNumber(json, "userListId", target.userListId)
            json.addProperty("isListPrivate", target.isListPrivate)
            putNumber(json, "userProgress", target.userProgress)
            putNumber(json, "userProgressVolumes", target.userProgressVolumes)
            putText(json, "userStatus", target.userStatus)
            json.addProperty("userScore", target.userScore)
            json.addProperty("userRepeat", target.userRepeat)
            putNumber(json, "userUpdatedAt", target.userUpdatedAt)
            json.add("userStartedAt", gson.toJsonTree(target.userStartedAt))
            json.add("userCompletedAt", gson.toJsonTree(target.userCompletedAt))
            putText(json, "status", target.status)
            putNumber(json, "meanScore", target.meanScore)
            putTree(json, "endDate", target.endDate)
            json.getAsJsonObject("anime")?.let {
                putNumber(it, "nextAiringEpisode", target.anime?.nextAiringEpisode)
                putNumber(it, "nextAiringEpisodeTime", target.anime?.nextAiringEpisodeTime)
                putNumber(it, "totalEpisodes", target.anime?.totalEpisodes)
            }
            json.getAsJsonObject("manga")?.let {
                putNumber(it, "totalChapters", target.manga?.totalChapters)
                putNumber(it, "totalVolumes", target.manga?.totalVolumes)
            }
        }
        return wrote || fingerprint(target) != before
    }

    fun syncEpisodes(media: Media) {
        val episodes = media.anime?.episodes?.toMap() ?: return
        if (episodes.isEmpty()) return
        val mediaId = media.id
        if (syncedEpisodes[mediaId] == episodes.size) return
        syncedEpisodes[mediaId] = episodes.size
        scope.launch {
            try {
                val application = Injekt.get<Application>()
                val manager = Injekt.get<DownloadsManager>()
                val (type, title) = locate(application, manager, mediaId) ?: return@launch
                if (type != MediaType.ANIME) return@launch
                manager.animeDownloadedTypes.filter { it.titleName == title }.forEach { item ->
                    val folder = DownloadsManager.findSubDirectory(
                        application, type, title, item.chapterName
                    ) ?: return@forEach
                    val episode = episodes.getEpisode(item.chapterName) ?: return@forEach
                    val existing = DownloadMetadata.readEpisode(application, folder)
                    val freshTitle = episode.title
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() && !FALLBACK_TITLE.matches(it) }
                    var thumbnail = existing?.thumbnail
                        ?.takeIf { name -> folder.findFile(name)?.length()?.let { it > 0L } == true }
                    if (thumbnail == null) {
                        val url = episode.thumb?.url?.takeIf { it.startsWith("http") }
                        if (url != null) {
                            thumbnail = DownloadMetadata
                                .saveImage(application, url, folder, DownloadMetadata.EPISODE_THUMBNAIL)
                                ?.let { DownloadMetadata.EPISODE_THUMBNAIL }
                        }
                    }
                    DownloadMetadata.write(
                        application,
                        folder,
                        DownloadMetadata.EPISODE_FILE,
                        EpisodeInfo(
                            number = item.chapterName,
                            title = freshTitle ?: existing?.title,
                            description = episode.desc ?: existing?.description,
                            thumbnail = thumbnail,
                            filler = episode.filler || existing?.filler == true,
                            date = episode.date ?: existing?.date,
                            rating = episode.rating ?: existing?.rating
                        )
                    )
                }
            } catch (e: Exception) {
                Logger.log("Failed to sync episode details for $mediaId: ${e.message}")
            }
        }
    }

    private fun fingerprint(media: Media) = listOf(
        media.userListId, media.isListPrivate, media.userProgress, media.userProgressVolumes,
        media.userStatus, media.userScore, media.userRepeat, media.userUpdatedAt,
        media.userStartedAt, media.userCompletedAt, media.status, media.meanScore,
        media.endDate, media.anime?.nextAiringEpisode, media.anime?.nextAiringEpisodeTime,
        media.anime?.totalEpisodes, media.manga?.totalChapters, media.manga?.totalVolumes
    )

    private fun putText(json: JsonObject, key: String, value: String?) {
        if (value == null) json.remove(key) else json.addProperty(key, value)
    }

    private fun putTree(json: JsonObject, key: String, value: Any?) {
        if (value == null) json.remove(key) else json.add(key, gson.toJsonTree(value))
    }

    private fun putNumber(json: JsonObject, key: String, value: Number?) {
        if (value == null) json.remove(key) else json.addProperty(key, value)
    }

    suspend fun patch(mediaId: Int, change: (JsonObject) -> Unit): Boolean {
        val application = Injekt.get<Application>()
        val manager = Injekt.get<DownloadsManager>()
        val location = locate(application, manager, mediaId) ?: return false
        val (type, title) = location
        return writeLock.withLock {
            try {
                val directory = DownloadsManager.findSubDirectory(application, type, title)
                    ?: return@withLock false
                val text = DownloadMetadata.readText(application, directory, MEDIA_FILE)
                    ?: return@withLock false
                val json = JsonParser.parseString(text).asJsonObject
                val before = json.deepCopy()
                change(json)
                if (json == before) return@withLock false
                DownloadMetadata.writeText(application, directory, MEDIA_FILE, gson.toJson(json))
                OfflineLibraryCache.invalidate(title)
                true
            } catch (e: Exception) {
                Logger.log("Failed to update $MEDIA_FILE for $mediaId: ${e.message}")
                false
            }
        }
    }

    private fun locate(
        application: Application,
        manager: DownloadsManager,
        mediaId: Int
    ): Pair<MediaType, String>? {
        locations[mediaId]?.let { return it }
        val now = System.currentTimeMillis()
        if (now - indexedAt < REINDEX_GAP_MS) return null
        indexedAt = now
        listOf(
            MediaType.ANIME to manager.animeDownloadedTypes,
            MediaType.MANGA to manager.mangaDownloadedTypes,
            MediaType.NOVEL to manager.novelDownloadedTypes
        ).forEach { (type, list) ->
            list.map { it.titleName }.distinct().forEach { title ->
                try {
                    val directory = DownloadsManager.findSubDirectory(application, type, title)
                        ?: return@forEach
                    val text = DownloadMetadata.readText(application, directory, MEDIA_FILE)
                        ?: return@forEach
                    val id = JsonParser.parseString(text).asJsonObject.get("id")?.asInt
                        ?: return@forEach
                    locations[id] = type to title
                } catch (e: Exception) {
                    Logger.log("Failed to index $title: ${e.message}")
                }
            }
        }
        return locations[mediaId]
    }
}
