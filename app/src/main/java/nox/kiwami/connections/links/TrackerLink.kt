package nox.kiwami.connections.links

import androidx.room.Entity
import kotlinx.serialization.Serializable

enum class LinkState { Matched, Doubtful, Mismatch, Skipped }

enum class LinkSource { IdMal, Search, Manual }

@Serializable
@Entity(tableName = "tracker_links", primaryKeys = ["trackerId", "anilistId"])
data class TrackerLink(
    val trackerId: String,
    val anilistId: Int,
    val isAnime: Boolean,
    val remoteId: Int?,
    val remoteTitle: String?,
    val state: LinkState,
    val source: LinkSource,
    val confidence: Int,
    val syncEnabled: Boolean,
    val confirmed: Boolean,
    val checkedAt: Long,
    val anilistTitle: String? = null,
    val remoteCover: String? = null
)
