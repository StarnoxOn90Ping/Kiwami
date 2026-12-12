package nox.kiwami.connections.links

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackerLinkDao {
    @Query("SELECT * FROM tracker_links WHERE trackerId = :trackerId AND anilistId = :anilistId")
    suspend fun get(trackerId: String, anilistId: Int): TrackerLink?

    @Query("SELECT * FROM tracker_links WHERE trackerId = :trackerId AND anilistId = :anilistId")
    fun observe(trackerId: String, anilistId: Int): Flow<TrackerLink?>

    @Query(
        "SELECT * FROM tracker_links WHERE trackerId = :trackerId " +
            "ORDER BY anilistTitle COLLATE NOCASE, anilistId"
    )
    fun observeAll(trackerId: String): Flow<List<TrackerLink>>

    @Query(
        "UPDATE tracker_links SET state = 'Matched', confirmed = 1, syncEnabled = 1 " +
            "WHERE trackerId = :trackerId AND state = 'Doubtful' AND source = 'IdMal' " +
            "AND remoteId IS NOT NULL AND confirmed = 0"
    )
    suspend fun confirmAllIdBacked(trackerId: String): Int

    @Query("SELECT * FROM tracker_links WHERE trackerId = :trackerId")
    suspend fun getAll(trackerId: String): List<TrackerLink>

    @Query("SELECT * FROM tracker_links")
    suspend fun getEverything(): List<TrackerLink>

    @Upsert
    suspend fun upsert(link: TrackerLink)

    @Upsert
    suspend fun upsertAll(links: List<TrackerLink>)

    @Query("DELETE FROM tracker_links WHERE trackerId = :trackerId AND anilistId = :anilistId")
    suspend fun delete(trackerId: String, anilistId: Int)

    @Query("DELETE FROM tracker_links")
    suspend fun deleteAll()

    @Query("DELETE FROM tracker_links WHERE trackerId = :trackerId")
    suspend fun deleteAllFor(trackerId: String)
}
