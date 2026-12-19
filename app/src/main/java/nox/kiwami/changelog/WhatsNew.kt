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
    private const val BUNDLED_FILE = "whats_new.md"

    suspend fun maybeShow(activity: FragmentActivity) {
        val current = ChangelogParser.baseVersion(BuildConfig.VERSION_NAME)
        val last = PrefManager.getVal<String>(PrefName.LastSeenVersion)
        if (last == current) return

        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        if (last.isEmpty() && info.firstInstallTime == info.lastUpdateTime) {
            PrefManager.setVal(PrefName.LastSeenVersion, current)
            return
        }

        delay(SHOW_DELAY_MS)
        val summary = bundledSummary(activity, current)
            ?: ChangelogRepository.load(activity)
                ?.firstOrNull { it.version == current && it.summary.isNotBlank() }
                ?.summary
        if (summary.isNullOrBlank()) return

        PrefManager.setVal(PrefName.LastSeenVersion, current)
        withContext(Dispatchers.Main) {
            if (activity.isFinishing || activity.isDestroyed) return@withContext
            show(activity, current, summary)
        }
    }

    private fun bundledSummary(activity: FragmentActivity, current: String): String? = try {
        val text = activity.assets.open(BUNDLED_FILE).bufferedReader().use { it.readText() }
        val block = StringBuilder()
        var inBlock = false
        text.lines().forEach { line ->
            if (line.startsWith("## ")) {
                inBlock = line.removePrefix("## ").trim() == current
            } else if (inBlock) {
                block.appendLine(line)
            }
        }
        block.toString().trim().takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }

    private fun show(activity: FragmentActivity, version: String, summary: String) {
        WhatsNewSheet.newInstance(version, summary)
            .show(activity.supportFragmentManager, "whatsnew")
    }
}
