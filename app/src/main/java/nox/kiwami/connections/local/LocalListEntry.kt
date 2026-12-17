package nox.kiwami.connections.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "local_list")
data class LocalListEntry(
    @PrimaryKey val anilistId: Int,
    val isAnime: Boolean,
    val status: String? = null,
    val progress: Int? = null,
    val progressVolumes: Int? = null,
    val score: Int? = null,
    val repeat: Int? = null,
    val startedAt: String? = null,
    val completedAt: String? = null,
    val updatedAt: Long
)
