package nox.kiwami.changelog

import android.content.Intent
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nox.kiwami.BuildConfig
import nox.kiwami.R
import nox.kiwami.buildMarkwon
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.ui.CustomBottomDialog

object WhatsNew {
    private const val SHOW_DELAY_MS = 1500L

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

    private fun bundledSummary(activity: FragmentActivity, current: String): String? {
        if (activity.getString(R.string.whats_new_version) != current) return null
        return activity.getString(R.string.whats_new_summary).takeIf { it.isNotBlank() }
    }

    private fun show(activity: FragmentActivity, version: String, summary: String) {
        CustomBottomDialog.newInstance().apply {
            setTitleText(activity.getString(R.string.whats_new_title, version))
            addView(
                TextView(activity).apply {
                    try {
                        buildMarkwon(activity, false).setMarkdown(this, summary)
                    } catch (e: IllegalArgumentException) {
                        text = summary
                    }
                }
            )
            setPositiveButton(activity.getString(R.string.whats_new_got_it)) { dismiss() }
            setNegativeButton(activity.getString(R.string.whats_new_see_full)) {
                dismiss()
                activity.startActivity(
                    Intent(activity, ChangelogActivity::class.java)
                        .putExtra(ChangelogActivity.EXTRA_EXPAND, version)
                )
            }
        }.show(activity.supportFragmentManager, "whatsnew")
    }
}
