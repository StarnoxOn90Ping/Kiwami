package nox.kiwami.connections.sync

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncJobDao {
    @Query("SELECT * FROM sync_jobs WHERE trackerId = :trackerId AND anilistId = :anilistId")
    suspend fun get(trackerId: String, anilistId: Int): SyncJob?

    @Query("SELECT * FROM sync_jobs WHERE trackerId = :trackerId AND anilistId = :anilistId")
    fun observe(trackerId: String, anilistId: Int): Flow<SyncJob?>

    @Query("SELECT * FROM sync_jobs WHERE trackerId = :trackerId AND status != 'Failed' ORDER BY queuedAt")
    suspend fun getActive(trackerId: String): List<SyncJob>

    @Query("SELECT * FROM sync_jobs WHERE trackerId = :trackerId ORDER BY queuedAt")
    fun observeAll(trackerId: String): Flow<List<SyncJob>>

    @Query("SELECT COUNT(*) FROM sync_jobs WHERE trackerId = :trackerId AND status = 'Pending'")
    suspend fun countPending(trackerId: String): Int

    @Upsert
    suspend fun upsert(job: SyncJob)

    @Query(
        "UPDATE sync_jobs SET status = 'Pending', attempts = 0, lastError = NULL, " +
            "updatedAt = :now WHERE trackerId = :trackerId AND status = 'Failed'"
    )
    suspend fun retryAllFailed(trackerId: String, now: Long)

    @Query(
        "UPDATE sync_jobs SET status = 'Pending', lastError = NULL, updatedAt = :now " +
            "WHERE trackerId = :trackerId AND status = 'Waiting'"
    )
    suspend fun releaseAllWaiting(trackerId: String, now: Long)

    @Query("DELETE FROM sync_jobs WHERE trackerId = :trackerId")
    suspend fun clear(trackerId: String)

    @Query("DELETE FROM sync_jobs WHERE trackerId = :trackerId AND anilistId = :anilistId")
    suspend fun delete(trackerId: String, anilistId: Int)

    @Query(
        "DELETE FROM sync_jobs WHERE trackerId = :trackerId AND anilistId = :anilistId " +
            "AND updatedAt = :updatedAt"
    )
    suspend fun deleteIfUnchanged(trackerId: String, anilistId: Int, updatedAt: Long)
}
