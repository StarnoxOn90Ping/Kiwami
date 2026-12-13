package nox.kiwami.media.images

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface MediaImageDao {
    @Query("SELECT * FROM media_images")
    suspend fun getAll(): List<MediaImage>

    @Upsert
    suspend fun upsert(image: MediaImage)

    @Query("DELETE FROM media_images")
    suspend fun deleteAll()
}
