package nox.kiwami.home

import nox.kiwami.addons.download.DownloaderGate
import android.content.Intent
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import nox.kiwami.calendar.AiringCalendarActivity
import nox.kiwami.R
import nox.kiwami.databinding.ItemNavbarBinding
import nox.kiwami.download.hub.DownloadActivityState
import nox.kiwami.download.hub.DownloadArrowAnimator
import nox.kiwami.download.hub.DownloadRingAnimator
import nox.kiwami.download.hub.DownloadsActivity
import nox.kiwami.util.customAlertDialog
import nox.kiwami.util.setPressBounce
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class HomeSideButtons(
    private val activity: AppCompatActivity,
    private val nav: ItemNavbarBinding
) {
    private val density = activity.resources.displayMetrics.density

    private val arrow = DownloadArrowAnimator(nav.downloadsIcon, 32f * density)
    private val ring = DownloadRingAnimator(nav.downloadsProgress)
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
                    arrow.stop()
                    ring.reset()
                    nav.downloadsProgress.animate().cancel()
                    nav.downloadsProgress.alpha = 0f
                    nav.downloadsBadge.animate().cancel()
                    nav.downloadsBadge.visibility = View.GONE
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
        if (state.isActive) {
            startDownloading()
            val p = if (state.percent < 0) 4 else state.percent.coerceAtLeast(4)
            ring.setPercent(p)
        } else {
            stopDownloading()
        }
        wasActive = state.isActive
    }

    private fun startDownloading() {
        if (arrow.isRunning) return
        nav.downloadsProgress.animate().cancel()
        nav.downloadsProgress.animate().setStartDelay(0).alpha(1f).setDuration(250).start()
        ring.start()
        arrow.start()

        val badge = nav.downloadsBadge
        badge.visibility = View.VISIBLE
        badge.animate().setListener(null).cancel()
        badge.animate().scaleX(1f).scaleY(1f).setDuration(220)
            .setInterpolator(OvershootInterpolator(2f)).start()
    }

    private fun stopDownloading() {
        if (!arrow.isRunning) return
        arrow.stop()

        ring.finish {
            nav.downloadsProgress.animate().alpha(0f).setStartDelay(120).setDuration(320)
                .withEndAction { ring.reset() }
                .start()
        }
        val badge = nav.downloadsBadge
        badge.animate().setListener(null).cancel()
        badge.animate().scaleX(0f).scaleY(0f).setDuration(200)
            .withEndAction { badge.visibility = View.GONE }
            .start()

        if (wasActive) {
            nav.downloadsButton.animate().setStartDelay(0).scaleX(1.14f).scaleY(1.14f).setDuration(140)
                .withEndAction {
                    nav.downloadsButton.animate().setStartDelay(0).scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(OvershootInterpolator(2f)).start()
                }.start()
        }
    }
}
