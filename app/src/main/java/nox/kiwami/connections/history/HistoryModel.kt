package nox.kiwami.connections.history

import nox.kiwami.connections.sync.SyncOrigin

enum class HistoryFilter { All, Sync, Import, Undone }

fun SyncHistoryEntry.matches(filter: HistoryFilter): Boolean = when (filter) {
    HistoryFilter.All -> true
    HistoryFilter.Sync -> origin == SyncOrigin.Sync
    HistoryFilter.Import -> origin == SyncOrigin.Import
    HistoryFilter.Undone -> undone
}

val SyncHistoryEntry.canUndo: Boolean get() = undoable && !undone
