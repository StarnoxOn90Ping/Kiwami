package nox.kiwami.cache

import nox.kiwami.currContext
import nox.kiwami.media.Media
import nox.kiwami.settings.saving.PrefManager
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

object HomeCache {

    val ROW_KEYS = listOf(
        "currentAnime",
        "currentManga",
        "currentAnimePlanned",
        "currentMangaPlanned",
        "favoriteAnime",
        "favoriteManga"
    )

    private class Snapshot(
        val savedAt: Long,
        val data: Map<String, ArrayList<Media>>
    ) : Serializable

    @Volatile
    private var legacyPurged = false

    private fun file(): File? {
        val base = currContext()?.filesDir ?: return null
        return File(File(base, "home_cache").apply { mkdirs() }, "home.bin")
    }

    private fun purgeLegacy() {
        if (legacyPurged) return
        legacyPurged = true
        runCatching {
            currContext()?.cacheDir?.let { File(it, "quick_load").deleteRecursively() }
            PrefManager.setCustomVal("home_page_cache", null)
        }
    }

    private fun read(target: File): Snapshot? = runCatching {
        ObjectInputStream(target.inputStream().buffered()).use { it.readObject() as Snapshot }
    }.getOrNull()

    private fun write(target: File, snapshot: Snapshot) {
        val temp = File(target.parentFile, "home.tmp")
        ObjectOutputStream(temp.outputStream().buffered()).use { it.writeObject(snapshot) }
        if (!temp.renameTo(target)) {
            target.delete()
            temp.renameTo(target)
        }
    }

    fun load(): Map<String, ArrayList<Media>>? {
        purgeLegacy()
        val target = file()?.takeIf { it.exists() } ?: return null
        val snapshot = read(target)
        if (snapshot == null) {
            target.delete()
            return null
        }
        return snapshot.data.takeIf { it.isNotEmpty() }
    }

    fun save(data: Map<String, ArrayList<Media>>) = synchronized(lock) {
        runCatching {
            val rows = data.filterKeys { it in ROW_KEYS }
            if (rows.isEmpty()) return@runCatching
            val target = file() ?: return@runCatching
            write(target, Snapshot(System.currentTimeMillis(), rows))
        }
    }

    private val lock = Any()

    @Volatile
    private var dirty = false

    fun markDirty() {
        dirty = true
    }

    fun consumeDirty(): Boolean {
        val was = dirty
        dirty = false
        return was
    }

    private fun isCurrent(status: String?) = status == "CURRENT" || status == "REPEATING"

    private fun rowFor(key: String, status: String?): String? = when {
        isCurrent(status) -> if (key.contains("Anime")) "currentAnime" else "currentManga"
        status == "PLANNING" -> if (key.contains("Anime")) "currentAnimePlanned" else "currentMangaPlanned"
        else -> null
    }

    fun patch(mediaId: Int, progress: Int?, status: String?, score: Int?): Boolean = synchronized(lock) {
        runCatching {
            val target = file()?.takeIf { it.exists() } ?: return@runCatching false
            val snapshot = read(target) ?: return@runCatching false
            val data = snapshot.data.mapValues { ArrayList(it.value) }.toMutableMap()
            val found = data.entries.firstNotNullOfOrNull { (key, list) ->
                list.firstOrNull { it.id == mediaId }?.let { key to it }
            } ?: return@runCatching false
            val now = System.currentTimeMillis() / 1000
            data.values.flatten().filter { it.id == mediaId }.forEach { media ->
                progress?.let { media.userProgress = it }
                status?.let { media.userStatus = it }
                score?.let { media.userScore = it }
                media.userUpdatedAt = now
            }
            if (status != null) {
                val destination = rowFor(found.first, status)
                listOf("currentAnime", "currentManga").forEach { key ->
                    if (key != destination && !isCurrent(status)) data[key]?.removeAll { it.id == mediaId }
                }
                listOf("currentAnimePlanned", "currentMangaPlanned").forEach { key ->
                    if (key != destination) data[key]?.removeAll { it.id == mediaId }
                }
                if (destination != null) {
                    val row = data.getOrPut(destination) { arrayListOf() }
                    if (row.none { it.id == mediaId }) row.add(0, found.second)
                }
            }
            write(target, Snapshot(snapshot.savedAt, data))
            dirty = true
            true
        }.getOrDefault(false)
    }

    fun remove(mediaId: Int): Boolean = synchronized(lock) {
        runCatching {
            val target = file()?.takeIf { it.exists() } ?: return@runCatching false
            val snapshot = read(target) ?: return@runCatching false
            val data = snapshot.data.mapValues { ArrayList(it.value) }.toMutableMap()
            var changed = false
            data.forEach { (key, list) ->
                if (key.startsWith("favorite")) {
                    list.filter { it.id == mediaId }.forEach {
                        it.userStatus = null
                        it.userProgress = null
                        it.userScore = 0
                        it.userListId = null
                        changed = true
                    }
                } else if (list.removeAll { it.id == mediaId }) {
                    changed = true
                }
            }
            if (!changed) return@runCatching false
            write(target, Snapshot(snapshot.savedAt, data))
            dirty = true
            true
        }.getOrDefault(false)
    }

    fun clear() {
        synchronized(lock) {
            dirty = false
            runCatching { file()?.delete() }
        }
    }
}
