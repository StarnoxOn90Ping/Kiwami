package nox.kiwami.connections.tracking

import nox.kiwami.connections.anilist.api.FuzzyDate

object TrackerHub {
    private val trackers: List<Tracker> = listOf(AnilistTracker, MalTracker, LocalTracker)

    suspend fun save(update: ListUpdate) {
        ListSources.invalidate()
        for (tracker in trackers) {
            tracker.saveEntry(update)
        }
    }

    suspend fun saveEntry(
        mediaID: Int,
        progress: Int? = null,
        progressVolumes: Int? = null,
        score: Int? = null,
        repeat: Int? = null,
        notes: String? = null,
        status: String? = null,
        private: Boolean? = null,
        priority: Int? = null,
        hiddenFromStatusLists: Boolean? = null,
        startedAt: FuzzyDate? = null,
        completedAt: FuzzyDate? = null,
        customList: List<String>? = null,
        advancedScores: List<Double>? = null,
        isAnime: Boolean? = null
    ) = save(
        ListUpdate(
            mediaId = mediaID,
            progress = progress,
            progressVolumes = progressVolumes,
            scoreRaw = score,
            repeat = repeat,
            notes = notes,
            status = status,
            isPrivate = private,
            priority = priority,
            hiddenFromStatusLists = hiddenFromStatusLists,
            startedAt = startedAt,
            completedAt = completedAt,
            customList = customList,
            advancedScores = advancedScores,
            isAnime = isAnime
        )
    )
}
