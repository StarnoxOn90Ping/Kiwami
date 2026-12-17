package nox.kiwami.connections.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.tracking.ListUpdate
import java.util.concurrent.ConcurrentHashMap

object SyncQueue {
    private const val MAX_ATTEMPTS = 5

    private val json = Json { ignoreUnknownKeys = true }

    private val dao get() = LinkDatabase.get().syncJobs()

    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun <T> exclusive(trackerId: String, block: suspend () -> T): T =
        locks.getOrPut(trackerId) { Mutex() }.withLock { block() }

    suspend fun get(trackerId: String, anilistId: Int): SyncJob? = dao.get(trackerId, anilistId)

    suspend fun discard(trackerId: String, anilistId: Int): Boolean = exclusive(trackerId) {
        val existed = dao.get(trackerId, anilistId) != null
        dao.delete(trackerId, anilistId)
        existed
    }

    suspend fun enqueue(
        trackerId: String,
        update: ListUpdate,
        origin: SyncOrigin = SyncOrigin.Sync
    ) {
        val existing = dao.get(trackerId, update.mediaId)
        val incoming = SyncPayload.from(update)
        val merged = existing
            ?.let { json.decodeFromString<SyncPayload>(it.payload).mergedWith(incoming) }
            ?: incoming
        val now = System.currentTimeMillis()
        dao.upsert(
            SyncJob(
                trackerId = trackerId,
                anilistId = update.mediaId,
                isAnime = merged.isAnime,
                payload = json.encodeToString(merged),
                status = SyncStatus.Pending,
                attempts = 0,
                lastError = null,
                queuedAt = existing?.queuedAt ?: now,
                updatedAt = now,
                origin = origin
            )
        )
    }

    suspend fun active(trackerId: String): List<SyncJob> = dao.getActive(trackerId)

    suspend fun pendingCount(trackerId: String): Int = dao.countPending(trackerId)

    fun observe(trackerId: String) = dao.observeAll(trackerId)

    fun observeOne(trackerId: String, anilistId: Int) = dao.observe(trackerId, anilistId)

    fun payloadOf(job: SyncJob): SyncPayload = json.decodeFromString(job.payload)

    suspend fun complete(job: SyncJob) =
        dao.deleteIfUnchanged(job.trackerId, job.anilistId, job.updatedAt)

    suspend fun markWaiting(job: SyncJob, reason: String?) {
        val current = dao.get(job.trackerId, job.anilistId) ?: return
        if (current.updatedAt != job.updatedAt) return
        dao.upsert(
            current.copy(
                status = SyncStatus.Waiting,
                lastError = reason,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun markFailed(job: SyncJob, error: String?) {
        val current = dao.get(job.trackerId, job.anilistId) ?: return
        if (current.updatedAt != job.updatedAt) return
        val attempts = current.attempts + 1
        dao.upsert(
            current.copy(
                status = if (attempts >= MAX_ATTEMPTS) SyncStatus.Failed else SyncStatus.Pending,
                attempts = attempts,
                lastError = error,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun retry(trackerId: String, anilistId: Int) {
        val current = dao.get(trackerId, anilistId) ?: return
        if (current.status == SyncStatus.Pending) return
        dao.upsert(
            current.copy(
                status = SyncStatus.Pending,
                attempts = 0,
                lastError = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun retryAllFailed(trackerId: String) =
        dao.retryAllFailed(trackerId, System.currentTimeMillis())

    suspend fun releaseAllWaiting(trackerId: String) =
        dao.releaseAllWaiting(trackerId, System.currentTimeMillis())

    suspend fun clear(trackerId: String) = dao.clear(trackerId)

    suspend fun releaseWaiting(trackerId: String, anilistId: Int) {
        val current = dao.get(trackerId, anilistId) ?: return
        if (current.status != SyncStatus.Waiting) return
        dao.upsert(
            current.copy(
                status = SyncStatus.Pending,
                lastError = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }
}
