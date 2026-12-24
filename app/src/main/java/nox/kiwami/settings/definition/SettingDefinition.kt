package nox.kiwami.settings.definition

import nox.kiwami.settings.SettingsPrivacyActivity
import nox.kiwami.settings.SettingsLibraryActivity
import android.app.Activity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import nox.kiwami.R
import nox.kiwami.settings.DiscordSettingsActivity
import nox.kiwami.settings.LinkingSettingsActivity
import nox.kiwami.settings.PlayerSettingsActivity
import nox.kiwami.settings.QuickLoadSettingsActivity
import nox.kiwami.settings.ReaderSettingsActivity
import nox.kiwami.settings.SettingsAboutActivity
import nox.kiwami.settings.SettingsAccountActivity
import nox.kiwami.settings.SettingsAddonActivity
import nox.kiwami.settings.SettingsAnimeActivity
import nox.kiwami.settings.SettingsExtensionsActivity
import nox.kiwami.settings.SettingsMangaActivity
import nox.kiwami.settings.SettingsNotificationActivity
import nox.kiwami.settings.SettingsThemeActivity
import nox.kiwami.settings.StreakSettingsActivity
import nox.kiwami.settings.TransferSettingsActivity
import nox.kiwami.settings.UserInterfaceSettingsActivity
import nox.kiwami.settings.data.SettingsDataActivity
import nox.kiwami.settings.saving.PrefName

enum class SettingType {
    SWITCH,
    CHOICE,
    SLIDER,
    LINK,
    ACTION,
    INFO,
    HEADER
}

enum class SettingsGroup {
    APPEARANCE,
    LIBRARY,
    WATCHING,
    READING,
    DOWNLOADS,
    NOTIFICATIONS,
    PRIVACY,
    ADDONS,
    STREAKS,
    ABOUT
}

enum class SettingsPage(
    val activity: Class<out Activity>,
    @StringRes val title: Int,
    val path: List<Int>,
    @StringRes val category: Int,
    val group: SettingsGroup
) {
    STREAK(
        StreakSettingsActivity::class.java,
        R.string.streak_settings,
        listOf(R.string.streak_settings),
        R.string.streak_settings,
        SettingsGroup.STREAKS
    ),
    THEME(
        SettingsThemeActivity::class.java,
        R.string.theme,
        listOf(R.string.theme),
        R.string.theme,
        SettingsGroup.APPEARANCE
    ),
    LIBRARY(
        SettingsLibraryActivity::class.java,
        R.string.settings_library_title,
        listOf(R.string.settings_library_title),
        R.string.settings_library_title,
        SettingsGroup.LIBRARY
    ),
    PRIVACY(
        SettingsPrivacyActivity::class.java,
        R.string.settings_privacy_title,
        listOf(R.string.settings_privacy_title),
        R.string.settings_privacy_title,
        SettingsGroup.PRIVACY
    ),
    UI(
        UserInterfaceSettingsActivity::class.java,
        R.string.ui_settings,
        listOf(R.string.ui_settings),
        R.string.ui_settings,
        SettingsGroup.APPEARANCE
    ),
    ANIME(
        SettingsAnimeActivity::class.java,
        R.string.settings_watching,
        listOf(R.string.settings_watching),
        R.string.settings_watching,
        SettingsGroup.WATCHING
    ),
    PLAYER(
        PlayerSettingsActivity::class.java,
        R.string.player_settings,
        listOf(R.string.settings_watching, R.string.player_settings),
        R.string.player_settings,
        SettingsGroup.WATCHING
    ),
    MANGA(
        SettingsMangaActivity::class.java,
        R.string.settings_reading,
        listOf(R.string.settings_reading),
        R.string.settings_reading,
        SettingsGroup.READING
    ),
    READER(
        ReaderSettingsActivity::class.java,
        R.string.reader_settings,
        listOf(R.string.settings_reading, R.string.reader_settings),
        R.string.reader_settings,
        SettingsGroup.READING
    ),
    ADDONS(
        SettingsAddonActivity::class.java,
        R.string.addons,
        listOf(R.string.addons),
        R.string.addons,
        SettingsGroup.ADDONS
    ),
    NETWORK(
        SettingsAddonActivity::class.java,
        R.string.settings_network_title,
        listOf(R.string.addons, R.string.settings_network_title),
        R.string.settings_network_title,
        SettingsGroup.ADDONS
    ),
    EXTENSIONS(
        SettingsExtensionsActivity::class.java,
        R.string.extensions,
        listOf(R.string.addons, R.string.extensions),
        R.string.extensions,
        SettingsGroup.ADDONS
    ),
    NOTIFICATIONS(
        SettingsNotificationActivity::class.java,
        R.string.notifications,
        listOf(R.string.notifications),
        R.string.notifications,
        SettingsGroup.NOTIFICATIONS
    ),
    ACCOUNTS(
        SettingsAccountActivity::class.java,
        R.string.accounts,
        listOf(R.string.accounts),
        R.string.accounts,
        SettingsGroup.LIBRARY
    ),
    DISCORD(
        DiscordSettingsActivity::class.java,
        R.string.discord_settings,
        listOf(R.string.accounts, R.string.discord_settings),
        R.string.accounts,
        SettingsGroup.PRIVACY
    ),
    TRANSFER(
        TransferSettingsActivity::class.java,
        R.string.transfer_settings,
        listOf(R.string.linking_settings, R.string.transfer_settings),
        R.string.linking_settings,
        SettingsGroup.LIBRARY
    ),
    LINKING(
        LinkingSettingsActivity::class.java,
        R.string.linking_settings,
        listOf(R.string.linking_settings),
        R.string.linking_settings,
        SettingsGroup.LIBRARY
    ),
    ABOUT(
        SettingsAboutActivity::class.java,
        R.string.about,
        listOf(R.string.about),
        R.string.about,
        SettingsGroup.ABOUT
    ),
    DATA(
        SettingsDataActivity::class.java,
        R.string.label_data_storage,
        listOf(R.string.label_data_storage),
        R.string.label_data_storage,
        SettingsGroup.DOWNLOADS
    ),
    QUICK_LOAD(
        QuickLoadSettingsActivity::class.java,
        R.string.quick_load,
        listOf(R.string.quick_load),
        R.string.quick_load,
        SettingsGroup.DOWNLOADS
    )
}

data class SettingDefinition(
    val id: String,
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
    val type: SettingType,
    val page: SettingsPage,
    val key: PrefName? = null,
    @StringRes val desc: Int? = null,
    val descArgs: List<Any> = emptyList(),
    val descFirstLineOnly: Boolean = false,
    val group: SettingsGroup = page.group,
    val advanced: Boolean = false,
    @StringRes val category: Int = page.category,
    val path: List<Int> = page.path,
    val target: Class<out Activity> = page.activity,
    @androidx.annotation.IdRes val focusView: Int = 0,
    val isAvailable: () -> Boolean = { true }
) {
    val defaultValue: Any?
        get() = key?.data?.default
}
