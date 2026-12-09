package nox.kiwami.connections.tracking

interface Tracker {
    val id: String

    suspend fun saveEntry(update: ListUpdate)
}
