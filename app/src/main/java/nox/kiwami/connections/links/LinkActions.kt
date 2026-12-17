package nox.kiwami.connections.links

import android.app.Application
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object LinkActions {
    const val RECHECK_LIMIT = 20

    private val trackerId = MalTracker.id

    suspend fun ensureChecked(anilistId: Int, title: String? = null) {
        if (!title.isNullOrBlank()) TrackerLinks.fillTitle(trackerId, anilistId, title)
        if (!MalAuth.isLoggedIn || !PrefManager.getVal<Boolean>(PrefName.MalAutoCheck)) return
        TrackerLinks.fillCover(trackerId, anilistId)
        if (!TrackerLinks.needsCheck(trackerId, anilistId)) return
        val subject = LinkSubjectLoader.load(anilistId)
        if (subject == null) {
            LinkCheckFailures.set(anilistId, CheckFailure.Title)
            return
        }
        TrackerLinks.resolve(trackerId, subject)
        releaseAndFlush(anilistId)
    }

    suspend fun recheck(anilistId: Int): CheckFailure? {
        val subject = LinkSubjectLoader.load(anilistId)
        if (subject == null) {
            LinkCheckFailures.set(anilistId, CheckFailure.Title)
            return CheckFailure.Title
        }
        TrackerLinks.resolve(trackerId, subject, force = true)
        releaseAndFlush(anilistId)
        return LinkCheckFailures.get(anilistId)
    }

    suspend fun confirm(anilistId: Int) {
        TrackerLinks.confirm(trackerId, anilistId)
        releaseAndFlush(anilistId)
    }

    suspend fun skip(anilistId: Int, isAnime: Boolean, title: String? = null) {
        TrackerLinks.skip(trackerId, anilistId, isAnime, title)
        releaseAndFlush(anilistId)
    }

    suspend fun unlink(anilistId: Int) {
        SyncQueue.discard(trackerId, anilistId)
        TrackerLinks.unlink(trackerId, anilistId)
    }

    suspend fun linkTo(anilistId: Int, isAnime: Boolean, remoteId: Int, title: String? = null): Boolean {
        val titles = listOfNotNull(title?.takeIf { it.isNotBlank() })
        val subject = LinkSubject(anilistId, isAnime, null, null, null, null, titles)
        val link = TrackerLinks.linkManually(trackerId, subject, remoteId) ?: return false
        releaseAndFlush(anilistId)
        return link.remoteId == remoteId
    }

    suspend fun setSync(anilistId: Int, enabled: Boolean) {
        TrackerLinks.setSyncEnabled(trackerId, anilistId, enabled)
        if (enabled) releaseAndFlush(anilistId)
    }

    suspend fun retrySync(anilistId: Int) {
        SyncQueue.retry(trackerId, anilistId)
        flush()
    }

    suspend fun syncNow() {
        SyncQueue.releaseAllWaiting(trackerId)
        flush()
    }

    suspend fun retryFailed() {
        SyncQueue.retryAllFailed(trackerId)
        flush()
    }

    suspend fun clearQueue() = SyncQueue.clear(trackerId)

    suspend fun resetLinks() {
        TrackerLinks.resetAll(trackerId)
        SyncQueue.releaseAllWaiting(trackerId)
        flush()
    }

    suspend fun confirmAllIdBacked(): Int {
        val confirmed = TrackerLinks.confirmAllIdBacked(trackerId)
        SyncQueue.releaseAllWaiting(trackerId)
        flush()
        return confirmed
    }

    suspend fun recheckUnsettled(limit: Int = RECHECK_LIMIT): Int {
        val targets = TrackerLinks.unsettled(trackerId).sortedBy { it.checkedAt }.take(limit)
        var checked = 0
        for (link in targets) {
            val subject = LinkSubjectLoader.load(link.anilistId) ?: continue
            TrackerLinks.resolve(trackerId, subject, force = true)
            checked++
        }
        SyncQueue.releaseAllWaiting(trackerId)
        flush()
        return checked
    }

    private suspend fun releaseAndFlush(anilistId: Int) {
        SyncQueue.releaseWaiting(trackerId, anilistId)
        flush()
    }

    private fun flush() = MalSyncWorker.enqueueFlush(Injekt.get<Application>())
}
