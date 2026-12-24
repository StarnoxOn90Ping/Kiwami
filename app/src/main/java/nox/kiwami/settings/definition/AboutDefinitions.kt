package nox.kiwami.settings.definition

import nox.kiwami.BuildConfig
import nox.kiwami.R
import nox.kiwami.changelog.ChangelogActivity
import nox.kiwami.settings.FAQActivity
import nox.kiwami.settings.saving.PrefName

object AboutDefinitions {
    val faq = SettingDefinition(
        id = "about.faq",
        title = R.string.faq,
        desc = R.string.faq_desc,
        icon = R.drawable.ic_round_help_24,
        type = SettingType.LINK,
        page = SettingsPage.ABOUT,
        target = FAQActivity::class.java
    )

    val changelog = SettingDefinition(
        id = "about.changelog",
        title = R.string.changelog,
        desc = R.string.changelog_desc,
        icon = R.drawable.ic_round_history_24,
        type = SettingType.LINK,
        page = SettingsPage.ABOUT,
        target = ChangelogActivity::class.java
    )

    val checkAppUpdates = SettingDefinition(
        id = "about.check_app_updates",
        title = R.string.about_automatic_updates,
        desc = R.string.check_app_updates_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ABOUT,
        key = PrefName.CheckUpdate,
        isAvailable = { !BuildConfig.FLAVOR.contains("fdroid") }
    )

    val checkForUpdates = SettingDefinition(
        id = "about.check_for_updates",
        title = R.string.settings_update_now_title,
        desc = R.string.settings_update_now_desc,
        icon = R.drawable.ic_round_refresh_24,
        type = SettingType.ACTION,
        page = SettingsPage.ABOUT,
        isAvailable = { !BuildConfig.FLAVOR.contains("fdroid") }
    )

    val logToFile = SettingDefinition(
        id = "about.log_to_file",
        title = R.string.log_to_file,
        desc = R.string.logging_warning,
        icon = R.drawable.ic_round_bug_report_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ABOUT,
        key = PrefName.LogToFile
    )

    val devs = SettingDefinition(
        id = "about.devs",
        title = R.string.devs,
        desc = R.string.devs_desc,
        icon = R.drawable.ic_round_code_24,
        type = SettingType.ACTION,
        page = SettingsPage.ABOUT
    )

    val disclaimer = SettingDefinition(
        id = "about.disclaimer",
        title = R.string.disclaimer,
        desc = R.string.disclaimer_desc,
        icon = R.drawable.ic_round_info_24,
        type = SettingType.ACTION,
        page = SettingsPage.ABOUT
    )

    val privacyPolicy = SettingDefinition(
        id = "about.privacy_policy",
        title = R.string.privacy_policy,
        desc = R.string.privacy_policy_desc,
        icon = R.drawable.ic_shield,
        type = SettingType.ACTION,
        page = SettingsPage.ABOUT
    )

    val all = listOf(
        checkForUpdates,
        checkAppUpdates,
        changelog,
        faq,
        devs,
        privacyPolicy,
        disclaimer,
        logToFile
    )
}
