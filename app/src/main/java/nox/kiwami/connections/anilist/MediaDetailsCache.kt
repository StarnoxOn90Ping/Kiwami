package nox.kiwami.connections.anilist

import nox.kiwami.Mapper
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.currContext
import nox.kiwami.media.Media
import nox.kiwami.cache.SmartCache
import kotlinx.serialization.encodeToString
import java.io.File

object MediaDetailsCache {
    private const val TTL_MS = 30L * 24 * 60 * 60 * 1000
    private const val MAX_FILES = 200
    private const val LIBRARY_FILE = "_library.txt"

    private class Parsed(val stamp: Long, val bytes: Long, val response: Query.Media)
    private val parsed = android.util.LruCache<Int, Parsed>(4)

    fun trimMemory() {
        parsed.evictAll()
        synchronized(memory) { memory.clear() }
    }

    private const val MEMORY_MAX = 40

    private val memory = object : LinkedHashMap<Int, Media>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Media>?) = size > MEMORY_MAX
    }

    fun getMemory(id: Int): Media? {
        if (SmartCache.mediaEnabled()) return null
        return synchronized(memory) { memory[id] }
    }

    fun putMemory(id: Int, media: Media) {
        if (SmartCache.mediaEnabled()) return
        synchronized(memory) { memory[id] = media }
    }

    @Volatile
    private var libraryIds: Set<String>? = null

    private fun dir(): File? {
        val base = currContext()?.cacheDir ?: return null
        return File(base, "media_details").apply { mkdirs() }
    }

    private fun entry(id: Int): File? = dir()?.let { File(it, "$id.json") }

    private fun library(): Set<String> {
        libraryIds?.let { return it }
        val loaded = runCatching {
            File(dir() ?: return emptySet(), LIBRARY_FILE).readLines().toSet()
        }.getOrDefault(emptySet())
        libraryIds = loaded
        return loaded
    }

    fun setLibrary(ids: Collection<Int>) {
        if (!SmartCache.mediaEnabled()) return
        runCatching {
            val set = ids.map { it.toString() }.toSet()
            libraryIds = set
            File(dir() ?: return, LIBRARY_FILE).writeText(set.joinToString("\n"))
        }
    }

    fun has(id: Int): Boolean = SmartCache.mediaEnabled() && runCatching {
        val f = entry(id) ?: return false
        f.exists() && System.currentTimeMillis() - f.lastModified() <= TTL_MS
    }.getOrDefault(false)

    fun get(id: Int): Query.Media? = if (!SmartCache.mediaEnabled()) null else runCatching {
        val f = entry(id) ?: return null
        val stamp = f.lastModified()
        if (stamp == 0L || System.currentTimeMillis() - stamp > TTL_MS) return null
        val bytes = f.length()
        parsed.get(id)?.takeIf { it.stamp == stamp && it.bytes == bytes }?.let { return it.response }
        val response = Mapper.json.decodeFromString<Query.Media>(f.readText())
        if (bytes <= 512 * 1024 && f.lastModified() == stamp) parsed.put(id, Parsed(stamp, bytes, response))
        response
    }.getOrNull()

    fun put(id: Int, response: Query.Media) {
        if (!SmartCache.mediaEnabled()) return
        runCatching {
            val d = dir() ?: return
            File(d, "$id.json").writeText(Mapper.json.encodeToString(response))
            parsed.remove(id)
            prune(d)
        }
    }

    private fun prune(d: File) {
        val files = d.listFiles { f -> f.name.endsWith(".json") } ?: return
        val excess = files.size - MAX_FILES
        if (excess <= 0) return
        val lib = library()
        files.sortedWith(
            compareBy<File>({ it.nameWithoutExtension in lib }, { it.lastModified() })
        ).take(excess).forEach { it.delete() }
    }

    fun remove(id: Int) {
        parsed.remove(id)
        synchronized(memory) { memory.remove(id) }
        runCatching { entry(id)?.delete() }
    }

    fun clear() {
        trimMemory()
        runCatching {
            dir()?.listFiles { f -> f.name.endsWith(".json") }?.forEach { it.delete() }
        }
    }

    /**
     * A short summary of the details that matter to the reader (status, episode/chapter counts,
     * next airing episode, title, synopsis, dates). Popularity, scores etc. change constantly
     * and are left out on purpose so the "outdated" notice only appears for real changes.
     */
    fun fingerprint(r: Query.Media): String {
        val m = r.data?.media ?: return ""
        return listOf(
            m.status, m.episodes, m.chapters, m.volumes, m.nextAiringEpisode?.episode, m.format,
            m.title?.romaji, m.title?.english, m.description?.hashCode(),
            m.startDate?.toString(), m.endDate?.toString()
        ).joinToString("|")
    }
}
