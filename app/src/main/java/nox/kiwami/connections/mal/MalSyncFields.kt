package nox.kiwami.connections.mal

import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

data class MalSyncFields(
    val status: Boolean = true,
    val progress: Boolean = true,
    val score: Boolean = true,
    val dates: Boolean = true,
    val repeat: Boolean = true,
    val notes: Boolean = false
) {
    companion object {
        fun current() = MalSyncFields(
            status = PrefManager.getVal(PrefName.MalSyncStatus),
            progress = PrefManager.getVal(PrefName.MalSyncProgress),
            score = PrefManager.getVal(PrefName.MalSyncScore),
            dates = PrefManager.getVal(PrefName.MalSyncDates),
            repeat = PrefManager.getVal(PrefName.MalSyncRepeat),
            notes = PrefManager.getVal(PrefName.MalSyncNotes)
        )
    }
}
