package nox.kiwami.media

import nox.kiwami.currContext
import nox.kiwami.media.manga.ChapterData
import nox.kiwami.util.Logger
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

object MangaChapterCache {
    private const val FOLDER = "chapter_data"

    fun read(media: Media): ChapterData? {
        val file = fileFor(media.id) ?: return null
        if (!file.exists()) return null
        if (System.currentTimeMillis() - file.lastModified() > EpisodeMetadataCache.ttlFor(media)) return null
        return try {
            ObjectInputStream(file.inputStream().buffered()).use { it.readObject() as? ChapterData }
        } catch (e: Exception) {
            Logger.log(e)
            file.delete()
            null
        }
    }

    fun write(media: Media, data: ChapterData) {
        val file = fileFor(media.id) ?: return
        try {
            file.parentFile?.mkdirs()
            val copy = ChapterData(data.count, LinkedHashMap(data.titles))
            ObjectOutputStream(file.outputStream().buffered()).use { it.writeObject(copy) }
        } catch (e: Exception) {
            Logger.log(e)
            file.delete()
        }
    }

    private fun fileFor(mediaId: Int): File? {
        val dir = currContext()?.cacheDir ?: return null
        return File(File(dir, FOLDER), "$mediaId.bin")
    }
}
