package nox.kiwami.connections.history

import androidx.room.Entity
import androidx.room.PrimaryKey
import nox.kiwami.connections.sync.SyncOrigin

@Entity(tableName = "sync_history")
data class SyncHistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackerId: String,
    val anilistId: Int,
    val remoteId: Int,
    val isAnime: Boolean,
    val title: String?,
    val origin: SyncOrigin,
    val beforeJson: String?,
    val afterJson: String?,
    val undoable: Boolean,
    val undone: Boolean,
    val createdAt: Long,
    val undoneAt: Long?
)
