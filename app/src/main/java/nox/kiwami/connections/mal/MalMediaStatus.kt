package nox.kiwami.connections.mal

import nox.kiwami.connections.links.TrackerLinks
import nox.kiwami.connections.tracking.ListOverlay
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.connections.tracking.PrimaryTracker
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.media.Media
import nox.kiwami.connections.anilist.api.FuzzyDate

object MalMediaStatus {
    suspend fun apply(media: Media) {
        if (TrackerAccounts.primary != PrimaryTracker.Mal) return
        val malId = TrackerLinks.remoteIdFor(MalTracker.id, media.id, media.idMAL) ?: return
        val isAnime = media.anime != null
        val result = MalApi.getMedia(malId, isAnime)
        if (result is MalResult.Failure) return
        val entry = (result as MalResult.Success).value.myListStatus
        if (entry == null) {
            ListOverlay.clear(media)
            return
        }
        val repeating = if (isAnime) entry.isRewatching else entry.isRereading
        media.userProgress = if (isAnime) entry.episodesWatched else entry.chaptersRead
        media.userProgressVolumes = entry.volumesRead
        media.userStatus = MalMapper.statusFromMal(entry.status, repeating)
        media.userScore = MalMapper.scoreFromMal(entry.score) ?: 0
        media.userRepeat = if (isAnime) entry.timesRewatched else entry.timesReread
        media.userStartedAt = MalMapper.dateFromMal(entry.startDate) ?: FuzzyDate()
        media.userCompletedAt = MalMapper.dateFromMal(entry.finishDate) ?: FuzzyDate()
    }
}
