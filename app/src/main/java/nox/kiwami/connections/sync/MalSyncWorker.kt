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
import nox.kiwami.connections.history.MalHistory
import nox.kiwami.connections.links.LinkState
import nox.kiwami.connections.links.LinkSubjectLoader
import nox.kiwami.connections.links.TrackerLink
import nox.kiwami.connections.links.TrackerLinks
import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalEntryUpdate
import nox.kiwami.connections.mal.MalListStatus
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.mal.MalResult
import nox.kiwami.connections.mal.MalSyncFields
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.Logger
import java.util.concurrent.TimeUnit

class MalSyncWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    private enum class Outcome { Done, Retry, AuthLost }

    override suspend fun doWork(): Result {
        PrefManager.init(applicationContext)
        if (!MalAuth.isLoggedIn) {
            return Result.success()
        }

        var retry = false
        for (job in SyncQueue.active(MalTracker.id)) {
            val outcome = SyncQueue.exclusive(MalTracker.id) {
                SyncQueue.get(MalTracker.id, job.anilistId)?.let { process(it) } ?: Outcome.Done
            }
            when (outcome) {
                Outcome.Done -> Unit
                Outcome.Retry -> retry = true
                Outcome.AuthLost -> return Result.success()
            }
        }
        return if (retry) Result.retry() else Result.success()
    }

    private suspend fun process(job: SyncJob): Outcome {
        val link = linkFor(job) ?: run {
            SyncQueue.markFailed(job, "Could not check the MAL link")
            return Outcome.Retry
        }
        val remoteId = link.remoteId
        if (link.state == LinkState.Skipped) {
            SyncQueue.complete(job)
            return Outcome.Done
        }
        if (remoteId == null || !link.syncEnabled || link.state == LinkState.Mismatch) {
            SyncQueue.markWaiting(job, waitingReason(link))
            return Outcome.Done
        }

        val update = SyncQueue.payloadOf(job).toListUpdate(job.anilistId)
        val entry = MalMapper.toEntryUpdate(update, link.isAnime, MalSyncFields.current())
        if (entry == MalEntryUpdate()) {
            SyncQueue.complete(job)
            return Outcome.Done
        }

        val keepHistory = MalHistory.isEnabled()
        var before: MalListStatus? = null
        var beforeKnown = false
        if (keepHistory) {
            when (val current = MalApi.getMedia(remoteId, link.isAnime)) {
                is MalResult.Success -> {
                    before = current.value.myListStatus
                    beforeKnown = true
                }

                is MalResult.Failure -> when (current.code) {
                    401 -> return Outcome.AuthLost
                    429 -> return Outcome.Retry
                    else -> Unit
                }
            }
        }
        if (before != null && MalHistory.isNoOp(before, entry, link.isAnime)) {
            SyncQueue.complete(job)
            return Outcome.Done
        }

        return when (val result = MalApi.updateEntry(remoteId, link.isAnime, entry)) {
            is MalResult.Success -> {
                if (keepHistory) {
                    try {
                        MalHistory.record(job, link, remoteId, before, beforeKnown, result.value)
                    } catch (e: Exception) {
                        Logger.log(e)
                    }
                }
                SyncQueue.complete(job)
                Outcome.Done
            }

            is MalResult.Failure -> handleFailure(job, result)
        }
    }

    private suspend fun handleFailure(job: SyncJob, failure: MalResult.Failure): Outcome {
        Logger.log("MalSyncWorker: ${job.anilistId} failed with ${failure.code}")
        return when {
            failure.code == 401 -> Outcome.AuthLost
            failure.code == 429 -> Outcome.Retry
            failure.code == null || failure.code >= 500 -> {
                SyncQueue.markFailed(job, failure.message)
                Outcome.Retry
            }

            else -> {
                SyncQueue.markFailed(job, failure.message)
                Outcome.Done
            }
        }
    }

    private suspend fun linkFor(job: SyncJob): TrackerLink? {
        TrackerLinks.get(MalTracker.id, job.anilistId)?.let { return it }
        val subject = LinkSubjectLoader.load(job.anilistId) ?: return null
        return TrackerLinks.resolve(MalTracker.id, subject)
    }

    private fun waitingReason(link: TrackerLink): String =
        if (link.state == LinkState.Mismatch) "No matching MAL entry" else "Link needs confirmation"

    companion object {
        const val WORK_NAME = "nox.kiwami.connections.sync.MalSyncWorker"

        fun enqueueFlush(context: Context) {
            val networkType = if (PrefManager.getVal<Boolean>(PrefName.MalWifiOnly)) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
            val request = OneTimeWorkRequestBuilder<MalSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(networkType)
                        .build()
                )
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
