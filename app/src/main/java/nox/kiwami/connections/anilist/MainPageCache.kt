package nox.kiwami.connections.anilist

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nox.kiwami.cache.SmartCache
import nox.kiwami.currContext
import nox.kiwami.media.Media
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.Logger
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.util.TimeZone

object MainPageCache {
    const val ANIME = "anime"
    const val MANGA = "manga"

    private const val DAY_MS = 24L * 60 * 60 * 1000

    private class Snapshot(
        val day: Long,
        val data: Map<String, ArrayList<Media>>
    ) : Serializable

    private fun dayOf(millis: Long): Long =
        (millis + TimeZone.getDefault().getOffset(millis)) / DAY_MS

    private fun dir(): File? {
        val base = currContext()?.filesDir ?: return null
        return File(base, "main_page_cache").apply { mkdirs() }
    }

    private fun file(type: String, key: String): File? =
        dir()?.let { File(it, "${type}_${key.hashCode().toUInt()}.bin") }

    fun key(onList: Boolean): String {
        val adult = runCatching { PrefManager.getVal<Boolean>(PrefName.AdultOnly) }.getOrDefault(false)
        val listOnly = runCatching { PrefManager.getVal<Boolean>(PrefName.RecentlyListOnly) }.getOrDefault(false)
        return "$onList|$adult|$listOnly"
    }

    private val locks = mapOf(ANIME to Mutex(), MANGA to Mutex())

    suspend fun loadOrFetch(
        type: String,
        onList: Boolean,
        force: Boolean,
        fetch: suspend () -> Map<String, ArrayList<Media>>
    ): Map<String, ArrayList<Media>> = locks.getValue(type).withLock {
        val key = key(onList)
        (if (force) null else load(type, key)) ?: fetch().also { save(type, key, it) }
    }

    private suspend fun warm(type: String, pref: PrefName, fetch: suspend (Boolean) -> Map<String, ArrayList<Media>>) {
        val onList = runCatching { PrefManager.getVal<Boolean>(pref) }.getOrDefault(true)
        if (has(type, key(onList))) return
        AnilistGate.background { loadOrFetch(type, onList, false) { fetch(onList) } }
    }

    fun warmUpInBackground() {
        if (SmartCache.shouldSkipRefresh()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                warm(ANIME, PrefName.PopularAnimeList) { Anilist.query.loadAnimeList(it) }
                warm(MANGA, PrefName.PopularMangaList) { Anilist.query.loadMangaList(it) }
            } catch (e: Exception) {
                Logger.log(e)
            }
        }
    }

    fun has(type: String, key: String): Boolean = runCatching {
        val f = file(type, key) ?: return false
        f.exists() && dayOf(f.lastModified()) == dayOf(System.currentTimeMillis())
    }.getOrDefault(false)

    fun load(type: String, key: String): Map<String, ArrayList<Media>>? = runCatching {
        val f = file(type, key)?.takeIf { it.exists() } ?: return@runCatching null
        val snapshot = ObjectInputStream(f.inputStream().buffered()).use { it.readObject() as Snapshot }
        if (snapshot.day == dayOf(System.currentTimeMillis())) snapshot.data else null
    }.getOrNull()

    fun save(type: String, key: String, data: Map<String, ArrayList<Media>>) {
        if (data.values.none { it.isNotEmpty() }) return
        runCatching {
            val target = file(type, key) ?: return
            val temp = File(target.parentFile, "$type.tmp")
            ObjectOutputStream(temp.outputStream().buffered()).use {
                it.writeObject(Snapshot(dayOf(System.currentTimeMillis()), data))
            }
            if (temp.renameTo(target)) {
                target.parentFile?.listFiles { f -> f.name.startsWith("${type}_") && f != target }
                    ?.forEach { it.delete() }
            }
        }
    }
}
