package nox.kiwami.connections.links

import nox.kiwami.R
import nox.kiwami.media.Media
import kotlin.math.roundToInt

fun Media.toLinkSnapshot() = LinkSnapshot(
    status = userStatus,
    progress = userProgress ?: 0,
    total = (if (anime != null) anime?.totalEpisodes else manga?.totalChapters) ?: 0,
    score = (userScore / 10f).roundToInt(),
    inList = userStatus != null
)

fun LinkSnapshot.statusRes(isAnime: Boolean): Int = when {
    !inList -> R.string.link_snap_not_in_list
    else -> when (status) {
        "CURRENT" -> if (isAnime) R.string.link_snap_watching else R.string.link_snap_reading
        "PLANNING" -> R.string.link_snap_planning
        "COMPLETED" -> R.string.link_snap_completed
        "PAUSED" -> R.string.link_snap_paused
        "DROPPED" -> R.string.link_snap_dropped
        "REPEATING" -> R.string.link_snap_repeating
        else -> R.string.link_snap_not_in_list
    }
}
