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
import nox.kiwami.connections.tracking.ListUpdate
import nox.kiwami.media.MediaType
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

    suspend fun patch(mediaId: Int, change: (JsonObject) -> Unit) {
        val application = Injekt.get<Application>()
        val manager = Injekt.get<DownloadsManager>()
        val location = locate(application, manager, mediaId) ?: return
        val (type, title) = location
        writeLock.withLock {
            try {
                val directory = DownloadsManager.findSubDirectory(application, type, title) ?: return
                val text = DownloadMetadata.readText(application, directory, MEDIA_FILE) ?: return
                val json = JsonParser.parseString(text).asJsonObject
                change(json)
                DownloadMetadata.writeText(application, directory, MEDIA_FILE, gson.toJson(json))
                OfflineLibraryCache.invalidate(title)
            } catch (e: Exception) {
                Logger.log("Failed to update $MEDIA_FILE for $mediaId: ${e.message}")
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
