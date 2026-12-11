package nox.kiwami.connections.tracking

import nox.kiwami.connections.mal.MalAuth

object MalTracker : Tracker {
    override val id = "mal"

    override suspend fun saveEntry(update: ListUpdate) {
        if (!MalAuth.isLoggedIn) return
    }
}
