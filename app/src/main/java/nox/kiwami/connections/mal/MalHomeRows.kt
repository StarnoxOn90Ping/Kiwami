package nox.kiwami.connections.mal

import nox.kiwami.connections.anilist.Anilist.executeQuery
import nox.kiwami.connections.anilist.api.Media
import nox.kiwami.connections.anilist.api.MediaList
import nox.kiwami.connections.anilist.api.MediaListStatus
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.util.Logger
import java.time.OffsetDateTime

object MalHomeRows {
    private const val LOOKUP_SIZE = 50
    internal const val MEDIA_FIELDS =
        "id idMal type isAdult status chapters episodes nextAiringEpisode{episode} meanScore " +
                "isFavourite format bannerImage coverImage{large} title{english romaji userPreferred}"

    suspend fun loadAll(isAnime: Boolean): List<MediaList> {
        val items = when (val result = MalApi.getList(isAnime)) {
            is MalResult.Success -> result.value
            is MalResult.Failure -> {
                Logger.log("MalHomeRows: full list fetch failed (${result.code}): ${result.message}")
                return emptyList()
            }
        }
        if (items.isEmpty()) return emptyList()
        val found = lookup(items.map { it.node.id }, isAnime)
        return items.mapNotNull { toMediaList(it, found[it.node.id], isAnime) }
    }

    suspend fun load(isAnime: Boolean, malStatus: String): List<MediaList> {
        val items = when (val result = MalApi.getListByStatus(isAnime, malStatus)) {
            is MalResult.Success -> result.value
            is MalResult.Failure -> {
                Logger.log("MalHomeRows: $malStatus fetch failed (${result.code}): ${result.message}")
                return emptyList()
            }
        }
        if (items.isEmpty()) return emptyList()
        val found = lookup(items.map { it.node.id }, isAnime)
        Logger.log("MalHomeRows: matched ${found.size} of ${items.size} $malStatus titles")
        return items.mapNotNull { toMediaList(it, found[it.node.id], isAnime) }
    }

    internal suspend fun lookup(malIds: List<Int>, isAnime: Boolean): Map<Int, Media> {
        val type = if (isAnime) "ANIME" else "MANGA"
        val found = mutableMapOf<Int, Media>()
        malIds.chunked(LOOKUP_SIZE).forEach { chunk ->
            val query = "{Page(page:1,perPage:$LOOKUP_SIZE){media(idMal_in:[${chunk.joinToString(",")}]," +
                    "type:$type){$MEDIA_FIELDS}}}"
            try {
                executeQuery<Query.Page>(query, force = true)?.data?.page?.media.orEmpty()
                    .forEach { media -> media.idMal?.let { found.putIfAbsent(it, media) } }
            } catch (e: Exception) {
                Logger.log(e)
            }
        }
        return found
    }

    internal fun toMediaList(item: MalListItem, media: Media?, isAnime: Boolean): MediaList? {
        if (media == null) return null
        val status = item.listStatus
        val repeating = if (isAnime) status?.isRewatching == true else status?.isRereading == true
        val anilistStatus = MalMapper.statusFromMal(status?.status, repeating)
            ?.let { runCatching { MediaListStatus.valueOf(it) }.getOrNull() }
        return MediaList(
            id = null,
            userId = null,
            mediaId = media.id,
            status = anilistStatus,
            score = MalMapper.scoreFromMal(status?.score)?.toFloat(),
            progress = if (isAnime) status?.episodesWatched else status?.chaptersRead,
            progressVolumes = status?.volumesRead,
            repeat = null,
            priority = null,
            private = false,
            notes = null,
            hiddenFromStatusLists = null,
            customLists = null,
            startedAt = MalMapper.dateFromMal(status?.startDate),
            completedAt = MalMapper.dateFromMal(status?.finishDate),
            updatedAt = parseTime(status?.updatedAt)?.toInt(),
            createdAt = null,
            media = media,
            user = null
        )
    }

    private fun parseTime(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return try {
            OffsetDateTime.parse(value).toEpochSecond()
        } catch (e: Exception) {
            null
        }
    }
}
