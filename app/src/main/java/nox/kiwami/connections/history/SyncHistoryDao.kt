package nox.kiwami.connections.history

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncHistoryDao {
    @Insert
    suspend fun insert(entry: SyncHistoryEntry): Long

    @Query("SELECT * FROM sync_history WHERE trackerId = :trackerId ORDER BY createdAt DESC, id DESC")
    fun observeAll(trackerId: String): Flow<List<SyncHistoryEntry>>

    @Query("SELECT * FROM sync_history WHERE id = :id")
    suspend fun get(id: Long): SyncHistoryEntry?

    @Query("UPDATE sync_history SET undone = 1, undoneAt = :time WHERE id = :id")
    suspend fun markUndone(id: Long, time: Long)

    @Query("DELETE FROM sync_history WHERE createdAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query(
        "DELETE FROM sync_history WHERE id NOT IN " +
            "(SELECT id FROM sync_history ORDER BY createdAt DESC, id DESC LIMIT :keep)"
    )
    suspend fun trimTo(keep: Int)

    @Query("DELETE FROM sync_history")
    suspend fun deleteAll()
}
