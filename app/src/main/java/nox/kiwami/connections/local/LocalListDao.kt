package nox.kiwami.connections.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface LocalListDao {
    @Query("SELECT * FROM local_list WHERE anilistId = :anilistId")
    suspend fun get(anilistId: Int): LocalListEntry?

    @Query(
        "SELECT * FROM local_list WHERE isAnime = :isAnime AND status IN (:statuses) " +
            "ORDER BY updatedAt DESC LIMIT :limit"
    )
    suspend fun byStatus(isAnime: Boolean, statuses: List<String>, limit: Int): List<LocalListEntry>

    @Query("SELECT * FROM local_list ORDER BY updatedAt DESC")
    suspend fun getAll(): List<LocalListEntry>

    @Query("SELECT COUNT(*) FROM local_list")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entry: LocalListEntry)

    @Upsert
    suspend fun upsertAll(entries: List<LocalListEntry>)

    @Query("DELETE FROM local_list WHERE anilistId = :anilistId")
    suspend fun delete(anilistId: Int)

    @Query("DELETE FROM local_list")
    suspend fun clear()
}
