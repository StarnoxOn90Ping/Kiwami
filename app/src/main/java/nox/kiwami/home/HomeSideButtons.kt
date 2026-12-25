package nox.kiwami.home

import nox.kiwami.addons.download.DownloaderGate
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import nox.kiwami.calendar.AiringCalendarActivity
import nox.kiwami.R
import nox.kiwami.databinding.ItemNavbarBinding
import nox.kiwami.download.hub.DownloadActivityState
import nox.kiwami.download.hub.DownloadsActivity
import nox.kiwami.util.customAlertDialog
import nox.kiwami.util.setPressBounce
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class HomeSideButtons(
    private val activity: AppCompatActivity,
    private val nav: ItemNavbarBinding
) {
    private var wasActive = false

    fun attach() {
        syncDownloadsLook()
        nav.calendarButton.setPressBounce(0.82f)
        nav.downloadsButton.setPressBounce(0.82f)
        nav.calendarButton.setOnClickListener { openCalendar() }
        nav.downloadsButton.setOnClickListener { onDownloadsClick() }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    while (true) {
                        syncDownloadsLook()
                        render(DownloadActivityState.snapshot())
                        delay(if (wasActive) 450L else 1000L)
                    }
                } finally {
                    nav.downloadsIcon.downloading = false
                    nav.navbar.setDownloadProgress(-1, false)
                    wasActive = false
                }
            }
        }
    }

    private fun openCalendar() {
        activity.startActivity(Intent(activity, AiringCalendarActivity::class.java))
    }

    private fun openDownloads() {
        activity.startActivity(Intent(activity, DownloadsActivity::class.java))
    }

    private fun onDownloadsClick() {
        if (DownloaderGate.isHubUnlocked()) {
            openDownloads()
            return
        }
        if (DownloaderGate.hasSavedFiles()) {
            activity.customAlertDialog().apply {
                setTitle(R.string.downloads_off_title)
                setMessage(R.string.downloads_off_with_files)
                setPosButton(R.string.downloads_off_open) {
                    DownloaderGate.unlockHub()
                    syncDownloadsLook()
                    openDownloads()
                }
                setNegButton(R.string.cancel)
                show()
            }
        } else {
            activity.customAlertDialog().apply {
                setTitle(R.string.downloads_off_title)
                setMessage(R.string.downloads_off_no_files)
                setPosButton(R.string.ok)
                show()
            }
        }
    }

    private fun syncDownloadsLook() {
        val unlocked = DownloaderGate.isHubUnlocked()
        val target = if (unlocked) 1f else DISABLED_ALPHA
        if (nav.downloadsIcon.alpha != target) nav.downloadsIcon.alpha = target
    }

    private companion object {
        const val DISABLED_ALPHA = 0.4f
    }

    private fun render(state: DownloadActivityState) {
        nav.downloadsIcon.downloading = state.isActive
        nav.navbar.setDownloadProgress(if (state.isActive) state.percent else -1)
        wasActive = state.isActive
    }
}
