package nox.kiwami.connections.tracking

import androidx.annotation.StringRes
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.mal.MalAuth

enum class PrimaryTracker { Anilist, Mal, Local }

object TrackerAccounts {
    val anilistConnected: Boolean get() = Anilist.token != null
    val malConnected: Boolean get() = MalAuth.isLoggedIn

    val primary: PrimaryTracker
        get() = when {
            anilistConnected -> PrimaryTracker.Anilist
            malConnected -> PrimaryTracker.Mal
            else -> PrimaryTracker.Local
        }

    val canSaveProgress: Boolean get() = Anilist.userid != null || malConnected

    @get:StringRes
    val notConnectedMessage: Int
        get() = if (primary == PrimaryTracker.Local) R.string.login_tracker_account else R.string.login_anilist_account
}
