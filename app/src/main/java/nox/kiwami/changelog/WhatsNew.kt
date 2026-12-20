package nox.kiwami.changelog

import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nox.kiwami.BuildConfig
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object WhatsNew {
    private const val SHOW_DELAY_MS = 1500L
    private const val FETCH_TIMEOUT_MS = 4000L
    private const val MAX_TRIES = 3

    suspend fun maybeShow(activity: FragmentActivity) {
        val current = ChangelogParser.baseVersion(BuildConfig.VERSION_NAME)
        val last = PrefManager.getVal<String>(PrefName.LastSeenVersion)
        if (last == current) return

        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        if (last.isEmpty() && info.firstInstallTime == info.lastUpdateTime) {
            PrefManager.setVal(PrefName.LastSeenVersion, current)
            return
        }

        val tries = triesUsed(current)
        if (tries >= MAX_TRIES) {
            PrefManager.setVal(PrefName.LastSeenVersion, current)
            return
        }

        delay(SHOW_DELAY_MS)
        val summary = ChangelogRepository.load(activity, FETCH_TIMEOUT_MS)
            ?.firstOrNull { it.version == current && it.summary.isNotBlank() }
            ?.summary
        if (summary.isNullOrBlank()) {
            PrefManager.setVal(PrefName.WhatsNewTriesVersion, current)
            PrefManager.setVal(PrefName.WhatsNewTries, tries + 1)
            return
        }

        PrefManager.setVal(PrefName.LastSeenVersion, current)
        withContext(Dispatchers.Main) {
            if (activity.isFinishing || activity.isDestroyed) return@withContext
            show(activity, current, summary)
        }
    }

    private fun triesUsed(version: String): Int =
        if (PrefManager.getVal<String>(PrefName.WhatsNewTriesVersion) == version) {
            PrefManager.getVal<Int>(PrefName.WhatsNewTries)
        } else {
            0
        }

    private fun show(activity: FragmentActivity, version: String, summary: String) {
        WhatsNewSheet.newInstance(version, summary)
            .show(activity.supportFragmentManager, "whatsnew")
    }
}
