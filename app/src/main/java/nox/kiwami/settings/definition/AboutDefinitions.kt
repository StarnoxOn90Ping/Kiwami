package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.changelog.ChangelogActivity
import nox.kiwami.settings.FAQActivity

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

    val devs = SettingDefinition(
        id = "about.devs",
        title = R.string.devs,
        desc = R.string.devs_desc,
        icon = R.drawable.ic_round_code_24,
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
        faq,
        changelog,
        devs,
        privacyPolicy
    )
}
