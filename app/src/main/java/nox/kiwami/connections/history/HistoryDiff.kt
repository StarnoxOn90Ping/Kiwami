package nox.kiwami.connections.history

import nox.kiwami.connections.mal.MalListStatus

object HistoryDiff {
    private val statusLabels = mapOf(
        "watching" to "Watching",
        "reading" to "Reading",
        "completed" to "Completed",
        "on_hold" to "On hold",
        "dropped" to "Dropped",
        "plan_to_watch" to "Planned",
        "plan_to_read" to "Planned"
    )

    fun describe(entry: SyncHistoryEntry): String {
        val after = MalHistory.parse(entry.afterJson) ?: return ""
        val before = MalHistory.parse(entry.beforeJson)
        val unit = if (entry.isAnime) "ep" else "ch"
        if (before == null) {
            val prefix = if (entry.undoable) "Added: " else "Set: "
            return prefix + listOfNotNull(
                statusLabel(after.status),
                "$unit ${progress(after, entry.isAnime)}",
                after.score.takeIf { it > 0 }?.let { "score $it" }
            ).joinToString(", ")
        }
        val parts = ArrayList<String>()
        if (before.status != after.status) {
            parts += "${statusLabel(before.status)} → ${statusLabel(after.status)}"
        }
        val oldProgress = progress(before, entry.isAnime)
        val newProgress = progress(after, entry.isAnime)
        if (oldProgress != newProgress) parts += "$unit $oldProgress → $newProgress"
        if (!entry.isAnime && before.volumesRead != after.volumesRead) {
            parts += "vol ${before.volumesRead} → ${after.volumesRead}"
        }
        if (before.score != after.score) {
            parts += "score ${scoreLabel(before.score)} → ${scoreLabel(after.score)}"
        }
        val oldRepeating = if (entry.isAnime) before.isRewatching else before.isRereading
        val newRepeating = if (entry.isAnime) after.isRewatching else after.isRereading
        if (oldRepeating != newRepeating) {
            parts += if (newRepeating) "repeating on" else "repeating off"
        }
        val oldTimes = if (entry.isAnime) before.timesRewatched else before.timesReread
        val newTimes = if (entry.isAnime) after.timesRewatched else after.timesReread
        if (oldTimes != newTimes) parts += "repeats $oldTimes → $newTimes"
        if (before.startDate != after.startDate || before.finishDate != after.finishDate) {
            parts += "dates changed"
        }
        return if (parts.isEmpty()) "No visible change" else parts.joinToString(", ")
    }

    private fun progress(status: MalListStatus, isAnime: Boolean) =
        if (isAnime) status.episodesWatched else status.chaptersRead

    private fun statusLabel(status: String?) = statusLabels[status] ?: (status ?: "None")

    private fun scoreLabel(score: Int) = if (score == 0) "—" else score.toString()
}
