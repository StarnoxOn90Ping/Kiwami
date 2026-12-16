package nox.kiwami.media

import nox.kiwami.connections.anilist.api.FuzzyDate

data class EditorEntry(
    val status: Int,
    val progress: Int?,
    val volumes: Int?,
    val score: Double?,
    val repeat: Int?,
    val notes: String,
    val start: FuzzyDate,
    val end: FuzzyDate
) {
    fun withChanges(before: EditorEntry, after: EditorEntry) = EditorEntry(
        if (after.status != before.status) after.status else status,
        if (after.progress != before.progress) after.progress else progress,
        if (after.volumes != before.volumes) after.volumes else volumes,
        if (after.score != before.score) after.score else score,
        if (after.repeat != before.repeat) after.repeat else repeat,
        if (after.notes != before.notes) after.notes else notes,
        if (after.start != before.start) after.start else start,
        if (after.end != before.end) after.end else end
    )
}
