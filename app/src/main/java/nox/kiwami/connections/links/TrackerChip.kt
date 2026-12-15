package nox.kiwami.connections.links

import nox.kiwami.connections.tracking.AnilistTracker
import nox.kiwami.connections.tracking.TrackerAccounts

data class TrackerChip(
    val id: String,
    val label: String,
    val brand: Int,
    val tint: Int,
    val pulse: Boolean = false
)

object LinkTrackers {
    private const val ANILIST_BRAND = 0xFF02A9FF.toInt()
    private const val IN_SYNC = 0xFF5FD068.toInt()

    fun extraChips(): List<TrackerChip> = buildList {
        if (TrackerAccounts.anilistConnected) {
            add(TrackerChip(AnilistTracker.id, "AL", ANILIST_BRAND, IN_SYNC))
        }
    }
}
