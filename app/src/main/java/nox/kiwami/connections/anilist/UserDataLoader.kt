package nox.kiwami.connections.anilist

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString

private val userDataLock = Mutex()
private var userDataFailedAt = 0L
private const val USER_DATA_RETRY_GAP_MS = 5000L

private fun needsUserData(): Boolean =
    (!Anilist.initialized || Anilist.avatar == null) &&
            PrefManager.getVal<String>(PrefName.AnilistToken) != ""

suspend fun getUserId(context: Context? = null, block: () -> Unit) {
    if (needsUserData()) {
        userDataLock.withLock {
            val recentlyFailed = System.currentTimeMillis() - userDataFailedAt < USER_DATA_RETRY_GAP_MS
            if (needsUserData() && !recentlyFailed) {
                if (!Anilist.query.getUserData()) {
                    userDataFailedAt = System.currentTimeMillis()
                    context?.let { snackString(it.getString(R.string.error_loading_anilist_user_data)) }
                }
            }
        }
    }
    block.invoke()
}
