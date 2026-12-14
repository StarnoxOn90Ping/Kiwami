package nox.kiwami.connections.local

import nox.kiwami.connections.tracking.ListOverlay
import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.media.Media

object LocalMediaStatus {
    suspend fun apply(media: Media) {
        if (!TrackerAccounts.localActive) return
        val entry = LinkDatabase.get().localList().get(media.id)
        if (entry == null) {
            ListOverlay.clear(media)
            return
        }
        media.userProgress = entry.progress
        media.userProgressVolumes = entry.progressVolumes
        media.userStatus = entry.status
        media.userScore = entry.score ?: 0
        media.userRepeat = entry.repeat ?: 0
        media.userStartedAt = MalMapper.dateFromMal(entry.startedAt) ?: FuzzyDate()
        media.userCompletedAt = MalMapper.dateFromMal(entry.completedAt) ?: FuzzyDate()
    }
}
