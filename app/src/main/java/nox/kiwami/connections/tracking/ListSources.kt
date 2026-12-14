package nox.kiwami.connections.tracking

import nox.kiwami.connections.anilist.api.MediaList
import nox.kiwami.connections.anilist.api.MediaListStatus
import nox.kiwami.connections.local.LocalHomeRows
import nox.kiwami.connections.mal.MalHomeRows
import nox.kiwami.media.Media
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import java.util.concurrent.ConcurrentHashMap

object ListSources {
    private const val TTL_MS = 120_000L

    private class Cached(val at: Long, val entries: List<MediaList>)

    private val cache = ConcurrentHashMap<Boolean, Cached>()

    fun invalidate() {
        cache.clear()
    }

    suspend fun mediaLists(anime: Boolean, sortOrder: String?): MutableMap<String, ArrayList<Media>> {
        val groups = linkedMapOf<String, ArrayList<Media>>()
        val all = arrayListOf<Media>()
        val seen = HashSet<Int>()
        entries(anime).forEach { entry ->
            val name = sectionName(entry.status, anime) ?: return@forEach
            val media = Media(entry)
            groups.getOrPut(name) { arrayListOf() }.add(media)
            if (seen.add(media.id)) all.add(media)
        }

        val sorted = linkedMapOf<String, ArrayList<Media>>()
        sectionOrder(anime).forEach { name -> groups[name]?.let { sorted[name] = it } }
        sorted["All"] = all

        val saved: String? = if (anime) PrefManager.getVal(PrefName.AnimeListSortOrder)
        else PrefManager.getVal(PrefName.MangaListSortOrder)
        val sort = saved ?: sortOrder ?: "updatedAt"
        sorted.values.forEach { list ->
            when (sort) {
                "score" -> list.sortWith { b, a ->
                    compareValuesBy(a, b, { it.userScore }, { it.meanScore })
                }

                "title" -> list.sortWith(compareBy { it.userPreferredName })
                "updatedAt" -> list.sortWith(compareByDescending { it.userUpdatedAt })
                "release" -> list.sortWith(compareByDescending { it.startDate })
                "id" -> list.sortWith(compareBy { it.id })
            }
        }
        return sorted
    }

    private suspend fun entries(anime: Boolean): List<MediaList> {
        val now = System.currentTimeMillis()
        cache[anime]?.takeIf { now - it.at < TTL_MS }?.let { return it.entries }
        val loaded = when {
            TrackerAccounts.malConnected -> MalHomeRows.loadAll(anime)
            TrackerAccounts.localActive -> LocalHomeRows.loadAll(anime)
            else -> emptyList()
        }
        if (loaded.isNotEmpty()) cache[anime] = Cached(now, loaded)
        return loaded
    }

    private fun sectionName(status: MediaListStatus?, anime: Boolean): String? = when (status) {
        MediaListStatus.CURRENT -> if (anime) "Watching" else "Reading"
        MediaListStatus.REPEATING -> if (anime) "Rewatching" else "Rereading"
        MediaListStatus.PLANNING -> "Planning"
        MediaListStatus.COMPLETED -> "Completed"
        MediaListStatus.PAUSED -> "Paused"
        MediaListStatus.DROPPED -> "Dropped"
        null -> null
    }

    private fun sectionOrder(anime: Boolean): List<String> = listOf(
        if (anime) "Watching" else "Reading",
        if (anime) "Rewatching" else "Rereading",
        "Planning",
        "Completed",
        "Paused",
        "Dropped"
    )
}
