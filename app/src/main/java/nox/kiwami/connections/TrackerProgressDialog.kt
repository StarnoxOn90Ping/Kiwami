package nox.kiwami.connections

import nox.kiwami.connections.tracking.TrackerAccounts
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.tracking.TrackerHub
import nox.kiwami.media.Media
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.toast
import nox.kiwami.util.Logger
import nox.kiwami.util.customAlertDialog

object TrackerProgressDialog {
    fun show(context: Context, media: Media, number: String, onChanged: () -> Unit) {
        val value = MediaNameAdapter.findEpisodeNumber(number)?.toInt()
            ?: number.toFloatOrNull()?.toInt()
            ?: return
        val isAnime = media.anime != null
        val watched = value <= (media.userProgress ?: 0)

        val title = context.getString(
            if (isAnime) R.string.tracker_episode_title else R.string.tracker_chapter_title,
            number
        )
        val message = when {
            isAnime && watched -> context.getString(R.string.tracker_unwatch_message, value - 1)
            isAnime -> context.getString(R.string.tracker_watch_message, value)
            watched -> context.getString(R.string.tracker_unread_message, value - 1)
            else -> context.getString(R.string.tracker_read_message, value)
        }
        val action = when {
            isAnime && watched -> R.string.tracker_mark_unwatched
            isAnime -> R.string.tracker_mark_watched
            watched -> R.string.tracker_mark_unread
            else -> R.string.tracker_mark_read
        }

        context.customAlertDialog().apply {
            setTitle(title)
            setMessage(message)
            setPosButton(action) {
                val target = if (watched) (value - 1).coerceAtLeast(0) else value
                submit(context, media, target, onChanged)
            }
            setNegButton(R.string.cancel)
            show()
        }
    }

    private fun submit(context: Context, media: Media, progress: Int, onChanged: () -> Unit) {
        if (PrefManager.getVal<Boolean>(PrefName.Incognito)) {
            toast(R.string.tracker_incognito)
            return
        }
        if (!TrackerAccounts.canSaveProgress) {
            snackString(TrackerAccounts.notConnectedMessage)
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val isAnime = media.anime != null
                val status = if (media.userStatus == "REPEATING") "REPEATING" else "CURRENT"
                Anilist.applyLocalProgressChange(isAnime, progress - (media.userProgress ?: 0))
                TrackerHub.saveEntry(media.id, progress, status = status, isAnime = isAnime)
                media.userProgress = progress
                Anilist.query.invalidateUserStatusCache()
                Refresh.all()
                withContext(Dispatchers.Main) {
                    onChanged()
                    toast(context.getString(R.string.tracker_progress_set, progress))
                }
            } catch (e: Exception) {
                Logger.log(e)
                toast(R.string.tracker_progress_failed)
            }
        }
    }
}
