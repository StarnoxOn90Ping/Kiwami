package nox.kiwami.connections.tracking

import nox.kiwami.connections.anilist.Anilist

object AnilistTracker : Tracker {
    override val id = "anilist"

    override suspend fun saveEntry(update: ListUpdate) {
        if (!TrackerAccounts.anilistConnected) return
        Anilist.mutation.editList(
            mediaID = update.mediaId,
            progress = update.progress,
            progressVolumes = update.progressVolumes,
            score = update.scoreRaw,
            repeat = update.repeat,
            notes = update.notes,
            status = update.status,
            private = update.isPrivate,
            priority = update.priority,
            hiddenFromStatusLists = update.hiddenFromStatusLists,
            startedAt = update.startedAt,
            completedAt = update.completedAt,
            customList = update.customList,
            advancedScores = update.advancedScores,
            isAnime = update.isAnime
        )
    }
}
