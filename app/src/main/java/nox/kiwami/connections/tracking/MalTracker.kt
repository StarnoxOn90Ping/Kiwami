package nox.kiwami.connections.tracking

import android.app.Application
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.Logger
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object MalTracker : Tracker {
    override val id = "mal"

    override suspend fun saveEntry(update: ListUpdate) {
        if (!MalAuth.isLoggedIn) return
        val isPrimary = TrackerAccounts.primary == PrimaryTracker.Mal
        if (!isPrimary && !PrefManager.getVal<Boolean>(PrefName.MalSyncEnabled)) return
        try {
            SyncQueue.enqueue(id, update)
            MalSyncWorker.enqueueFlush(Injekt.get<Application>())
        } catch (e: Exception) {
            Logger.log(e)
        }
    }
}
