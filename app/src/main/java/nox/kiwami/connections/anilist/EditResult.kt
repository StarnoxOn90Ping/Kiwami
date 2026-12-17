package nox.kiwami.connections.anilist

sealed interface EditResult {
    data object Sent : EditResult
    data object Unreachable : EditResult
    data class Rejected(val message: String) : EditResult
}
