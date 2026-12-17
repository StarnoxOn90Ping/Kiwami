package nox.kiwami.connections.tracking

import android.app.Application
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.EditResult
import nox.kiwami.connections.sync.AnilistSyncWorker
import nox.kiwami.connections.sync.SyncJob
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.util.Logger
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object AnilistTracker : Tracker {
    override val id = "anilist"

    override suspend fun saveEntry(update: ListUpdate) {
        if (!TrackerAccounts.anilistConnected) return
        try {
            val result = SyncQueue.exclusive(id) {
                SyncQueue.enqueue(id, update)
                SyncQueue.get(id, update.mediaId)?.let { push(it) }
            }
            if (result != EditResult.Sent) AnilistSyncWorker.enqueueFlush(Injekt.get<Application>())
        } catch (e: Exception) {
            Logger.log(e)
        }
    }

    suspend fun push(job: SyncJob): EditResult {
        val update = SyncQueue.payloadOf(job).toListUpdate(job.anilistId)
        val result = send(update)
        when (result) {
            EditResult.Sent -> SyncQueue.complete(job)
            is EditResult.Rejected -> SyncQueue.markFailed(job, result.message)
            EditResult.Unreachable -> Unit
        }
        return result
    }

    private suspend fun send(update: ListUpdate): EditResult =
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
