package nox.kiwami.connections.tracking

import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.cache.HomeCache
import nox.kiwami.download.DownloadMediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TrackerHub {
    private val trackers: List<Tracker> = listOf(AnilistTracker, MalTracker, LocalTracker)

    suspend fun save(update: ListUpdate, only: String? = null) {
        ListSources.invalidate()
        withContext(Dispatchers.IO) {
            HomeCache.patch(update.mediaId, update.progress, update.status, update.scoreRaw)
        }
        for (tracker in trackers.filter { only == null || it.id == only }) {
            tracker.saveEntry(update)
        }
        if (only == null || only == AnilistTracker.id) DownloadMediaStore.apply(update)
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
        isAnime: Boolean? = null,
        only: String? = null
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
        ),
        only
    )
}
