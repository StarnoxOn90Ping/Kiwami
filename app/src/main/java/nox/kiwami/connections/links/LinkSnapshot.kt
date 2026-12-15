package nox.kiwami.connections.links

import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.mal.MalResult

data class LinkSnapshot(
    val status: String?,
    val progress: Int,
    val total: Int,
    val score: Int,
    val inList: Boolean
)

object LinkSnapshotLoader {
    suspend fun load(remoteId: Int, isAnime: Boolean): LinkSnapshot? {
        val media = (MalApi.getMedia(remoteId, isAnime) as? MalResult.Success)?.value ?: return null
        val entry = media.myListStatus
        val repeating = entry?.isRewatching == true || entry?.isRereading == true
        return LinkSnapshot(
            status = MalMapper.statusFromMal(entry?.status, repeating),
            progress = if (isAnime) entry?.episodesWatched ?: 0 else entry?.chaptersRead ?: 0,
            total = if (isAnime) media.numEpisodes else media.numChapters,
            score = entry?.score ?: 0,
            inList = entry != null
        )
    }
}
