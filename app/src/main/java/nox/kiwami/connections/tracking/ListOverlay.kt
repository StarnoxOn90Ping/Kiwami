package nox.kiwami.connections.tracking

import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.local.LocalMediaStatus
import nox.kiwami.connections.mal.MalMediaStatus
import nox.kiwami.media.Media

object ListOverlay {
    suspend fun apply(media: Media) {
        MalMediaStatus.apply(media)
        LocalMediaStatus.apply(media)
    }

    fun clear(media: Media) {
        media.userProgress = null
        media.userProgressVolumes = null
        media.userStatus = null
        media.userScore = 0
        media.userRepeat = 0
        media.userStartedAt = FuzzyDate()
        media.userCompletedAt = FuzzyDate()
    }
}
