package nox.kiwami.connections.listimport

import nox.kiwami.connections.links.LinkActions
import nox.kiwami.connections.links.TrackerLinks
import nox.kiwami.connections.sync.SyncOrigin
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.tracking.MalTracker

data class ImportResult(val links: Int, val queued: Int)

object ListImportApplier {
    private const val PROGRESS_STEP = 25

    suspend fun apply(plan: ImportPlan, onProgress: (done: Int, total: Int) -> Unit): ImportResult {
        val total = plan.links.size + plan.pushes.size
        var done = 0
        for (planned in plan.links) {
            TrackerLinks.saveResolved(MalTracker.id, planned.subject, planned.resolved)
            done++
            if (done % PROGRESS_STEP == 0) onProgress(done, total)
        }
        var queued = 0
        for (push in plan.pushes) {
            val anilistId = push.entry.anilistId ?: continue
            SyncQueue.enqueue(
                MalTracker.id,
                push.payload.toListUpdate(anilistId),
                SyncOrigin.Import
            )
            queued++
            done++
            if (done % PROGRESS_STEP == 0) onProgress(done, total)
        }
        onProgress(total, total)
        LinkActions.syncNow()
        return ImportResult(plan.links.size, queued)
    }
}
