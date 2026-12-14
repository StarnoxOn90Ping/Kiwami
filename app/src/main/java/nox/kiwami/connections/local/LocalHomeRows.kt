package nox.kiwami.connections.local

import nox.kiwami.connections.anilist.Anilist.executeQuery
import nox.kiwami.connections.anilist.api.Media
import nox.kiwami.connections.anilist.api.MediaList
import nox.kiwami.connections.anilist.api.MediaListStatus
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.mal.MalHomeRows
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.util.Logger

object LocalHomeRows {
    private const val LIMIT = 50

    suspend fun load(isAnime: Boolean, statuses: List<String>): List<MediaList> {
        val entries = LinkDatabase.get().localList().byStatus(isAnime, statuses, LIMIT)
        if (entries.isEmpty()) return emptyList()
        val found = lookup(entries.map { it.anilistId }, isAnime)
        return entries.mapNotNull { toMediaList(it, found[it.anilistId]) }
    }

    private suspend fun lookup(ids: List<Int>, isAnime: Boolean): Map<Int, Media> {
        val type = if (isAnime) "ANIME" else "MANGA"
        val query = "{Page(page:1,perPage:$LIMIT){media(id_in:[${ids.joinToString(",")}]," +
                "type:$type){${MalHomeRows.MEDIA_FIELDS}}}}"
        return try {
            executeQuery<Query.Page>(query, force = true)?.data?.page?.media.orEmpty()
                .associateBy { it.id }
        } catch (e: Exception) {
            Logger.log(e)
            emptyMap()
        }
    }

    private fun toMediaList(entry: LocalListEntry, media: Media?): MediaList? {
        if (media == null) return null
        return MediaList(
            id = null,
            userId = null,
            mediaId = media.id,
            status = entry.status?.let { runCatching { MediaListStatus.valueOf(it) }.getOrNull() },
            score = entry.score?.toFloat(),
            progress = entry.progress,
            progressVolumes = entry.progressVolumes,
            repeat = entry.repeat,
            priority = null,
            private = false,
            notes = null,
            hiddenFromStatusLists = null,
            customLists = null,
            startedAt = MalMapper.dateFromMal(entry.startedAt),
            completedAt = MalMapper.dateFromMal(entry.completedAt),
            updatedAt = entry.updatedAt.toInt(),
            createdAt = null,
            media = media,
            user = null
        )
    }
}
