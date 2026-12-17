package nox.kiwami.connections.history

import kotlinx.serialization.json.Json
import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.links.TrackerLink
import nox.kiwami.connections.mal.MalEntryUpdate
import nox.kiwami.connections.mal.MalListStatus
import nox.kiwami.connections.sync.SyncJob
import nox.kiwami.connections.sync.SyncOrigin
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object MalHistory {
    private const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
    private const val MAX_ENTRIES = 1000

    private val json = Json { ignoreUnknownKeys = true }

    private val dao get() = LinkDatabase.get().syncHistory()

    fun isEnabled(): Boolean = PrefManager.getVal<Boolean>(PrefName.MalHistoryEnabled)

    fun parse(raw: String?): MalListStatus? =
        raw?.let { runCatching { json.decodeFromString<MalListStatus>(it) }.getOrNull() }

    fun isNoOp(before: MalListStatus, entry: MalEntryUpdate, isAnime: Boolean): Boolean {
        if (entry.status != null && entry.status != before.status) return false
        if (entry.score != null && entry.score != before.score) return false
        val progress = if (isAnime) before.episodesWatched else before.chaptersRead
        if (entry.progress != null && entry.progress != progress) return false
        if (!isAnime && entry.volumes != null && entry.volumes != before.volumesRead) return false
        val repeating = if (isAnime) before.isRewatching else before.isRereading
        if (entry.repeating != null && entry.repeating != repeating) return false
        val repeatCount = if (isAnime) before.timesRewatched else before.timesReread
        if (entry.repeatCount != null && entry.repeatCount != repeatCount) return false
        if (entry.priority != null && entry.priority != before.priority) return false
        if (entry.comments != null && entry.comments != (before.comments ?: "")) return false
        if (entry.startDate != null && entry.startDate != before.startDate.orEmpty()) return false
        if (entry.finishDate != null && entry.finishDate != before.finishDate.orEmpty()) return false
        return true
    }

    suspend fun record(
        job: SyncJob,
        link: TrackerLink,
        remoteId: Int,
        before: MalListStatus?,
        beforeKnown: Boolean,
        after: MalListStatus
    ) {
        dao.insert(
            SyncHistoryEntry(
                trackerId = link.trackerId,
                anilistId = job.anilistId,
                remoteId = remoteId,
                isAnime = link.isAnime,
                title = link.anilistTitle,
                origin = job.origin ?: SyncOrigin.Sync,
                beforeJson = before?.let { json.encodeToString(it) },
                afterJson = json.encodeToString(after),
                undoable = beforeKnown,
                undone = false,
                createdAt = System.currentTimeMillis(),
                undoneAt = null
            )
        )
        prune()
    }

    fun observe() = dao.observeAll(MalTracker.id)

    suspend fun clear() = dao.deleteAll()

    suspend fun prune() {
        dao.deleteOlderThan(System.currentTimeMillis() - RETENTION_MS)
        dao.trimTo(MAX_ENTRIES)
    }
}
