package nox.kiwami.connections.sync

import androidx.room.Entity
import kotlinx.serialization.Serializable
import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.tracking.ListUpdate

enum class SyncStatus { Pending, Waiting, Failed }

enum class SyncOrigin { Sync, Import }

@Serializable
data class SyncPayload(
    val progress: Int? = null,
    val progressVolumes: Int? = null,
    val scoreRaw: Int? = null,
    val repeat: Int? = null,
    val notes: String? = null,
    val status: String? = null,
    val startedAt: FuzzyDate? = null,
    val completedAt: FuzzyDate? = null,
    val isAnime: Boolean? = null
) {
    fun mergedWith(newer: SyncPayload) = SyncPayload(
        progress = newer.progress ?: progress,
        progressVolumes = newer.progressVolumes ?: progressVolumes,
        scoreRaw = newer.scoreRaw ?: scoreRaw,
        repeat = newer.repeat ?: repeat,
        notes = newer.notes ?: notes,
        status = newer.status ?: status,
        startedAt = newer.startedAt ?: startedAt,
        completedAt = newer.completedAt ?: completedAt,
        isAnime = newer.isAnime ?: isAnime
    )

    fun toListUpdate(anilistId: Int) = ListUpdate(
        mediaId = anilistId,
        progress = progress,
        progressVolumes = progressVolumes,
        scoreRaw = scoreRaw,
        repeat = repeat,
        notes = notes,
        status = status,
        startedAt = startedAt,
        completedAt = completedAt,
        isAnime = isAnime
    )

    companion object {
        fun from(update: ListUpdate) = SyncPayload(
            progress = update.progress,
            progressVolumes = update.progressVolumes,
            scoreRaw = update.scoreRaw,
            repeat = update.repeat,
            notes = update.notes,
            status = update.status,
            startedAt = update.startedAt,
            completedAt = update.completedAt,
            isAnime = update.isAnime
        )
    }
}

@Entity(tableName = "sync_jobs", primaryKeys = ["trackerId", "anilistId"])
data class SyncJob(
    val trackerId: String,
    val anilistId: Int,
    val isAnime: Boolean?,
    val payload: String,
    val status: SyncStatus,
    val attempts: Int,
    val lastError: String?,
    val queuedAt: Long,
    val updatedAt: Long,
    val origin: SyncOrigin? = null
)
