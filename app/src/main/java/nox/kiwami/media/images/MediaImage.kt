package nox.kiwami.media.images

import androidx.room.Entity

@Entity(tableName = "media_images", primaryKeys = ["anilistId", "source"])
data class MediaImage(
    val anilistId: Int,
    val source: ImageSource,
    val coverUrl: String?,
    val bannerUrl: String?,
    val fetchedAt: Long
)
