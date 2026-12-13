package nox.kiwami.connections.history

import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.mal.MalEntryUpdate
import nox.kiwami.connections.mal.MalListStatus
import nox.kiwami.connections.mal.MalResult

sealed interface UndoResult {
    data object Done : UndoResult
    data object NotUndoable : UndoResult
    data object AlreadyUndone : UndoResult
    data class Conflict(val current: MalListStatus?) : UndoResult
    data class Failed(val message: String?) : UndoResult
}

data class UndoSummary(val done: Int, val conflicts: Int, val failed: Int)

object HistoryUndo {
    private val dao get() = LinkDatabase.get().syncHistory()

    suspend fun undo(id: Long, force: Boolean = false): UndoResult {
        val entry = dao.get(id) ?: return UndoResult.Failed("Entry not found")
        if (entry.undone) return UndoResult.AlreadyUndone
        if (!entry.undoable) return UndoResult.NotUndoable
        val before = MalHistory.parse(entry.beforeJson)
        val after = MalHistory.parse(entry.afterJson)

        if (!force && after != null) {
            when (val current = MalApi.getMedia(entry.remoteId, entry.isAnime)) {
                is MalResult.Success -> {
                    val status = current.value.myListStatus
                    if (before == null && status == null) {
                        dao.markUndone(id, System.currentTimeMillis())
                        return UndoResult.Done
                    }
                    if (!sameState(status, after, entry.isAnime)) {
                        return UndoResult.Conflict(status)
                    }
                }

                is MalResult.Failure ->
                    return UndoResult.Failed(current.message ?: "Couldn't read the MyAnimeList entry")
            }
        }

        val failure: MalResult.Failure? = if (before == null) {
            MalApi.deleteEntry(entry.remoteId, entry.isAnime) as? MalResult.Failure
        } else {
            val restore = restoreOf(before, after, entry.isAnime)
            if (restore == MalEntryUpdate()) {
                null
            } else {
                MalApi.updateEntry(entry.remoteId, entry.isAnime, restore) as? MalResult.Failure
            }
        }
        if (failure != null) return UndoResult.Failed(failure.message)
        dao.markUndone(id, System.currentTimeMillis())
        return UndoResult.Done
    }

    suspend fun undoAll(ids: List<Long>): UndoSummary {
        var done = 0
        var conflicts = 0
        var failed = 0
        for (id in ids) {
            when (undo(id)) {
                UndoResult.Done -> done++
                is UndoResult.Conflict -> conflicts++
                is UndoResult.Failed -> failed++
                UndoResult.NotUndoable, UndoResult.AlreadyUndone -> Unit
            }
        }
        return UndoSummary(done, conflicts, failed)
    }

    private fun sameState(current: MalListStatus?, after: MalListStatus, isAnime: Boolean): Boolean {
        if (current == null) return false
        return current.status == after.status &&
            current.score == after.score &&
            progressOf(current, isAnime) == progressOf(after, isAnime) &&
            current.volumesRead == after.volumesRead &&
            repeatingOf(current, isAnime) == repeatingOf(after, isAnime) &&
            repeatCountOf(current, isAnime) == repeatCountOf(after, isAnime) &&
            current.startDate == after.startDate &&
            current.finishDate == after.finishDate
    }

    private fun restoreOf(
        before: MalListStatus,
        after: MalListStatus?,
        isAnime: Boolean
    ): MalEntryUpdate {
        fun <T> changed(old: T, new: T?): T? = if (after == null || old != new) old else null
        return MalEntryUpdate(
            status = changed(before.status, after?.status),
            score = changed(before.score, after?.score),
            progress = changed(progressOf(before, isAnime), after?.let { progressOf(it, isAnime) }),
            volumes = if (isAnime) {
                null
            } else {
                changed(before.volumesRead, after?.volumesRead)
            },
            repeating = changed(
                repeatingOf(before, isAnime),
                after?.let { repeatingOf(it, isAnime) }
            ),
            repeatCount = changed(
                repeatCountOf(before, isAnime),
                after?.let { repeatCountOf(it, isAnime) }
            ),
            comments = changed(before.comments.orEmpty(), after?.comments.orEmpty()),
            startDate = changed(before.startDate.orEmpty(), after?.startDate.orEmpty()),
            finishDate = changed(before.finishDate.orEmpty(), after?.finishDate.orEmpty())
        )
    }

    private fun progressOf(status: MalListStatus, isAnime: Boolean) =
        if (isAnime) status.episodesWatched else status.chaptersRead

    private fun repeatingOf(status: MalListStatus, isAnime: Boolean) =
        if (isAnime) status.isRewatching else status.isRereading

    private fun repeatCountOf(status: MalListStatus, isAnime: Boolean) =
        if (isAnime) status.timesRewatched else status.timesReread
}
