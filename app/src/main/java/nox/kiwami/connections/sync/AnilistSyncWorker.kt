package nox.kiwami.connections.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.EditResult
import nox.kiwami.connections.tracking.AnilistTracker
import nox.kiwami.settings.saving.PrefManager
import java.util.concurrent.TimeUnit

class AnilistSyncWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        PrefManager.init(applicationContext)
        if (Anilist.token == null) Anilist.getSavedToken()
        if (Anilist.token == null) return Result.success()

        for (queued in SyncQueue.active(AnilistTracker.id)) {
            val result = SyncQueue.exclusive(AnilistTracker.id) {
                SyncQueue.get(AnilistTracker.id, queued.anilistId)?.let { AnilistTracker.push(it) }
            }
            if (result == EditResult.Unreachable) return Result.retry()
        }
        val pending = SyncQueue.pendingCount(AnilistTracker.id)
        return if (pending > 0) Result.retry() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "nox.kiwami.connections.sync.AnilistSyncWorker"

        fun enqueueFlush(context: Context) {
            val request = OneTimeWorkRequestBuilder<AnilistSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setInitialDelay(30, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}
