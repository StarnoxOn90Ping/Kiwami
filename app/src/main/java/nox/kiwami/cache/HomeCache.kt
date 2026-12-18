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

    fun save(data: Map<String, ArrayList<Media>>) {
        runCatching {
            val rows = data.filterKeys { it in ROW_KEYS }
            if (rows.isEmpty()) return
            val target = file() ?: return
            write(target, Snapshot(System.currentTimeMillis(), rows))
        }
    }

    fun patch(mediaId: Int, isAnime: Boolean, progress: Int?, status: String?): Boolean = runCatching {
        if (status != null && status != "CURRENT" && status != "REPEATING") return@runCatching false
        val target = file()?.takeIf { it.exists() } ?: return@runCatching false
        val snapshot = read(target) ?: return@runCatching false
        val row = snapshot.data[if (isAnime) "currentAnime" else "currentManga"]
            ?: return@runCatching false
        val media = row.firstOrNull { it.id == mediaId } ?: return@runCatching false
        progress?.let { media.userProgress = it }
        status?.let { media.userStatus = it }
        media.userUpdatedAt = System.currentTimeMillis() / 1000
        write(target, snapshot)
        true
    }.getOrDefault(false)

    fun clear() {
        runCatching { file()?.delete() }
    }
}
