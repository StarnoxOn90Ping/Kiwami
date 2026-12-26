package nox.kiwami.home

import nox.kiwami.addons.download.DownloaderGate
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import nox.kiwami.calendar.AiringCalendarActivity
import nox.kiwami.R
import androidx.compose.runtime.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.download.hub.DownloadActivityState
import nox.kiwami.download.hub.DownloadsActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class HomeSideButtons(private val activity: AppCompatActivity) {
    var unlocked by mutableStateOf(DownloaderGate.isHubUnlocked())
    var downloading by mutableStateOf(false)
    var percent by mutableIntStateOf(-1)
    private var saved by mutableStateOf<Boolean?>(null)

    fun attach() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    while (true) {
                        unlocked = DownloaderGate.isHubUnlocked()
                        val snapshot = DownloadActivityState.snapshot()
                        downloading = snapshot.isActive
                        percent = if (downloading) snapshot.percent else -1
                        delay(if (downloading) 450L else 1000L)
                    }
                } finally {
                    downloading = false
                    percent = -1
                }
            }
        }
    }

    fun openCalendar() {
        activity.startActivity(Intent(activity, AiringCalendarActivity::class.java))
    }

    private fun openDownloads() {
        activity.startActivity(Intent(activity, DownloadsActivity::class.java))
    }

    fun onDownloadsClick() {
        if (DownloaderGate.isHubUnlocked()) openDownloads()
        else saved = DownloaderGate.hasSavedFiles()
    }

    @Composable
    fun Prompt() {
        val files = saved ?: return
        val colors = Kiwami.colors
        AlertDialog(onDismissRequest = { saved = null }, containerColor = colors.surface,
            title = { Text(stringResource(R.string.downloads_off_title), color = colors.onSurface) },
            text = { Text(stringResource(if (files) R.string.downloads_off_with_files else R.string.downloads_off_no_files),
                color = colors.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    saved = null
                    if (files) {
                        DownloaderGate.unlockHub()
                        unlocked = true
                        openDownloads()
                    }
                }) { Text(stringResource(if (files) R.string.downloads_off_open else R.string.ok), color = colors.primary) }
            },
            dismissButton = {
                if (files) TextButton(onClick = { saved = null }) {
                    Text(stringResource(R.string.cancel), color = colors.primary)
                }
            })
    }
}
