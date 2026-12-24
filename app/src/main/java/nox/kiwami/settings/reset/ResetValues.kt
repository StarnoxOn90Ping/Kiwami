package nox.kiwami.settings.reset

import nox.kiwami.settings.saving.internal.Location
import android.content.Context
import nox.kiwami.R
import nox.kiwami.media.anime.ExternalPlayer
import nox.kiwami.notifications.anilist.AnilistNotificationWorker
import nox.kiwami.notifications.comment.CommentNotificationWorker
import nox.kiwami.notifications.subscription.SubscriptionNotificationWorker
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.themes.ThemeManager
import kotlin.math.roundToInt

internal class ResetOption private constructor(
    val key: PrefName?,
    val title: String,
    val viewId: Int,
    val section: Int,
    private val customFlag: String?
) {
    constructor(key: PrefName, title: String, viewId: Int = 0, section: Int = 0) :
        this(key, title, viewId, section, null)

    companion object {
        fun autoDelete(title: String) = ResetOption(null, title, 0, 0, "auto_delete_downloads")
    }

    val location get() = key?.data?.prefLocation ?: Location.Irrelevant
    val default: Any get() = key?.data?.default ?: false

    fun current(): Any = if (key != null) PrefManager.getVal<Any>(key)
        else PrefManager.getCustomVal(requireNotNull(customFlag), false)

    fun write(value: Any?) {
        if (key != null) {
            if (value == null) PrefManager.removeVal(key) else PrefManager.setVal(key, value)
        } else {
            if (value == null) PrefManager.removeCustomVal(requireNotNull(customFlag))
            else PrefManager.setCustomVal(requireNotNull(customFlag), value as Boolean)
        }
    }
}

internal fun Context.resetValue(key: PrefName?, value: Any, choices: Map<PrefName, Array<String>>): String {
    fun flag(enabled: Boolean) = getString(if (enabled) R.string.defaults_on else R.string.defaults_off)
    fun interval(minutes: Long?) = when {
        minutes == null || minutes <= 0L -> flag(false)
        minutes % 60L == 0L -> "${minutes / 60} h"
        else -> "$minutes min"
    }
    if (value is Boolean) return flag(if (key == PrefName.ShowNotificationRedDot) !value else value)
    val i = value as? Int ?: -1
    if (key != null) choices[key]?.getOrNull(i)?.let { return it }
    fun names(vararg names: String) = names.getOrNull(i) ?: value.toString()
    fun labels(vararg labels: Int) = labels.getOrNull(i)?.let { getString(it) } ?: value.toString()
    return when (key) {
        PrefName.HomeLayout, PrefName.HomeLayoutOrder -> {
            val titles = resources.getStringArray(R.array.home_layouts)
            val list = value as List<*>
            val indices = if (key == PrefName.HomeLayout) list.indices.filter { list[it] == true }
                else list.filterIsInstance<Int>()
            indices.mapNotNull { titles.getOrNull(it) }.joinToString().ifBlank { getString(R.string.defaults_none) }
        }
        PrefName.DefaultStartUpTab -> labels(R.string.anime, R.string.home, R.string.manga)
        PrefName.AiringDotPosition -> labels(R.string.airing_dot_top_left, R.string.airing_dot_top_right, R.string.airing_dot_bottom_left)
        PrefName.EpisodeNumbersStyle -> labels(R.string.episode_numbers_plain, R.string.episode_numbers_bar,
            R.string.episode_numbers_chips, R.string.episode_numbers_segments, R.string.episode_numbers_status)
        PrefName.Theme -> ThemeManager.Companion.Theme.fromString(value.toString()).label
        PrefName.DarkMode -> names(getString(R.string.defaults_system), "Light", "Dark")
        PrefName.CommentsEnabled -> names("Ask", flag(true), flag(false))
        PrefName.MalLinkStrictness -> names("Strict", "Balanced", "Loose")
        PrefName.MalRecheckDays -> "$i d"
        PrefName.DefaultAnimeSource, PrefName.DefaultMangaSource ->
            value.toString().ifBlank { getString(R.string.default_extension_none) }
        PrefName.ExternalPlayer -> ExternalPlayer.entries.find { it.id == i }?.displayName ?: flag(false)
        PrefName.AnimeDefaultView -> names("List", "Grid", "Compact")
        PrefName.MangaDefaultView -> names("List", "Compact")
        PrefName.SmartCacheLimitMb -> "$i MB"
        PrefName.AutoBackupInterval -> labels(R.string.auto_backup_interval_off, R.string.auto_backup_interval_6h,
            R.string.auto_backup_interval_12h, R.string.auto_backup_interval_24h, R.string.auto_backup_interval_48h,
            R.string.auto_backup_interval_weekly)
        PrefName.DownloadManager -> names(getString(R.string.settings_default_manager), "1DM", "ADM")
        PrefName.MaxParallelDownloads -> if (i == 0) getString(R.string.settings_sequential) else i.toString()
        PrefName.SubscriptionNotificationInterval -> interval(SubscriptionNotificationWorker.checkIntervals.getOrNull(i))
        PrefName.AnilistNotificationInterval -> interval(AnilistNotificationWorker.checkIntervals.getOrNull(i))
        PrefName.CommentNotificationInterval -> interval(CommentNotificationWorker.checkIntervals.getOrNull(i))
        PrefName.SkipTime, PrefName.SeekTime -> "$i s"
        PrefName.WatchPercentage, PrefName.SubAlpha -> "${((value as Float) * 100).roundToInt()}%"
        PrefName.PrimaryColor, PrefName.SecondaryColor, PrefName.SubWindow, PrefName.SubBackground,
        PrefName.CustomThemeInt -> "#%08X".format(i)
        PrefName.Direction -> names(*resources.getStringArray(R.array.manga_directions))
        PrefName.LayoutReader -> names(*resources.getStringArray(R.array.manga_layouts))
        PrefName.LayoutNovel -> names("Paged", "Scrolled")
        PrefName.DualPageModeNovel, PrefName.DualPageModeReader -> names(flag(false), "Automatic", "Forced")
        PrefName.Margin, PrefName.LineHeight -> java.math.BigDecimal.valueOf((value as Float).takeIf { it.isFinite() }?.toDouble() ?: 0.0).setScale(3,
            java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        else -> if (value is Collection<*>) value.joinToString().ifBlank { getString(R.string.defaults_none) }
            else value.toString()
    }
}
