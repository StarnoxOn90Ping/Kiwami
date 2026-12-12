package nox.kiwami.connections.listimport

import nox.kiwami.connections.links.MalLinkResolver
import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.mal.MalListItem
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.mal.MalResult
import java.time.OffsetDateTime

object MalListLoader {
    suspend fun load(isAnime: Boolean): MalResult<List<ListEntry>> =
        when (val result = MalApi.getList(isAnime)) {
            is MalResult.Success -> MalResult.Success(result.value.map { toEntry(it, isAnime) })
            is MalResult.Failure -> result
        }

    private fun toEntry(item: MalListItem, isAnime: Boolean): ListEntry {
        val node = item.node
        val status = item.listStatus
        val repeating = if (isAnime) status?.isRewatching == true else status?.isRereading == true
        return ListEntry(
            isAnime = isAnime,
            anilistId = null,
            malId = node.id,
            title = node.title,
            status = MalMapper.statusFromMal(status?.status, repeating),
            progress = (if (isAnime) status?.episodesWatched else status?.chaptersRead) ?: 0,
            volumes = status?.volumesRead ?: 0,
            scoreRaw = MalMapper.scoreFromMal(status?.score) ?: 0,
            repeat = (if (isAnime) status?.timesRewatched else status?.timesReread) ?: 0,
            startedAt = MalMapper.dateFromMal(status?.startDate),
            completedAt = MalMapper.dateFromMal(status?.finishDate),
            updatedAt = parseTime(status?.updatedAt),
            candidate = MalLinkResolver.candidateOf(node, isAnime)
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
