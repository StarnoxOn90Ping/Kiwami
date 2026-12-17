package nox.kiwami.connections.mal

import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.tracking.ListUpdate

object MalMapper {
    fun statusToMal(status: String?, isAnime: Boolean): String? = when (status) {
        "CURRENT", "REPEATING" -> if (isAnime) "watching" else "reading"
        "PLANNING" -> if (isAnime) "plan_to_watch" else "plan_to_read"
        "COMPLETED" -> "completed"
        "DROPPED" -> "dropped"
        "PAUSED" -> "on_hold"
        else -> null
    }

    fun statusFromMal(status: String?, repeating: Boolean): String? {
        if (repeating) return "REPEATING"
        return when (status) {
            "watching", "reading" -> "CURRENT"
            "plan_to_watch", "plan_to_read" -> "PLANNING"
            "completed" -> "COMPLETED"
            "dropped" -> "DROPPED"
            "on_hold" -> "PAUSED"
            else -> null
        }
    }

    fun scoreToMal(raw: Int?): Int? = raw?.let { ((it + 5) / 10).coerceIn(0, 10) }

    fun scoreFromMal(score: Int?): Int? = score?.let { (it * 10).coerceIn(0, 100) }

    fun dateToMal(date: FuzzyDate?): String? {
        if (date == null) return null
        val year = date.year ?: return null
        val month = date.month ?: return year.pad(4)
        val day = date.day ?: return "${year.pad(4)}-${month.pad(2)}"
        return "${year.pad(4)}-${month.pad(2)}-${day.pad(2)}"
    }

    fun dateFromMal(value: String?): FuzzyDate? {
        if (value.isNullOrBlank()) return null
        val parts = value.split("-")
        return FuzzyDate(
            parts.getOrNull(0)?.toIntOrNull(),
            parts.getOrNull(1)?.toIntOrNull(),
            parts.getOrNull(2)?.toIntOrNull()
        )
    }

    fun toEntryUpdate(
        update: ListUpdate,
        isAnime: Boolean,
        fields: MalSyncFields = MalSyncFields()
    ): MalEntryUpdate = MalEntryUpdate(
        status = if (fields.status) statusToMal(update.status, isAnime) else null,
        score = if (fields.score) scoreToMal(update.scoreRaw) else null,
        progress = if (fields.progress) update.progress else null,
        volumes = if (fields.progress) update.progressVolumes else null,
        repeating = if (fields.status) update.status?.let { it == "REPEATING" } else null,
        repeatCount = if (fields.repeat) update.repeat else null,
        comments = if (fields.notes) update.notes else null,
        startDate = if (fields.dates) update.startedAt?.let { dateToMal(it).orEmpty() } else null,
        finishDate = if (fields.dates) update.completedAt?.let { dateToMal(it).orEmpty() } else null
    )

    private fun Int.pad(length: Int): String = toString().padStart(length, '0')
}
