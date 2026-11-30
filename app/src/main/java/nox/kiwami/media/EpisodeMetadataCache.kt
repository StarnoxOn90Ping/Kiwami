package nox.kiwami.media

import nox.kiwami.currContext
import nox.kiwami.media.anime.Episode
import nox.kiwami.util.Logger
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

object EpisodeMetadataCache {
    private const val FOLDER = "episode_metadata"
    private const val AIRING_TTL_MS = 6L * 60 * 60 * 1000
    private const val FINISHED_TTL_MS = 7L * 24 * 60 * 60 * 1000

    fun ttlFor(media: Media): Long =
        if (media.status.equals("FINISHED", ignoreCase = true)) FINISHED_TTL_MS else AIRING_TTL_MS

    @Suppress("UNCHECKED_CAST")
    fun read(source: String, media: Media): Map<String, Episode>? {
        val file = fileFor(source, media.id) ?: return null
        if (!file.exists()) return null
        if (System.currentTimeMillis() - file.lastModified() > ttlFor(media)) return null
        return try {
            ObjectInputStream(file.inputStream().buffered()).use { it.readObject() as? Map<String, Episode> }
        } catch (e: Exception) {
            Logger.log(e)
            file.delete()
            null
        }
    }

    fun write(source: String, media: Media, episodes: Map<String, Episode>) {
        if (episodes.isEmpty()) return
        val file = fileFor(source, media.id) ?: return
        try {
            file.parentFile?.mkdirs()
            ObjectOutputStream(file.outputStream().buffered()).use { it.writeObject(LinkedHashMap(episodes)) }
        } catch (e: Exception) {
            Logger.log(e)
            file.delete()
        }
    }

    private fun fileFor(source: String, mediaId: Int): File? {
        val dir = currContext()?.cacheDir ?: return null
        return File(File(dir, FOLDER), "${source}_$mediaId.bin")
    }
}
