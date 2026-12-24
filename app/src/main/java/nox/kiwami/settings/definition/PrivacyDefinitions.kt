package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.settings.saving.PrefName

object PrivacyDefinitions {
    val appLock = SettingDefinition(
        id = "common.app_lock",
        title = R.string.app_lock,
        desc = R.string.settings_lock_summary,
        icon = R.drawable.ic_round_lock_24,
        type = SettingType.LINK,
        page = SettingsPage.PRIVACY,
        group = SettingsGroup.PRIVACY
    )

    val incognito = SettingDefinition(
        id = "privacy.incognito_mode",
        title = R.string.incognito_mode,
        icon = R.drawable.ic_round_lock_24,
        type = SettingType.SWITCH,
        page = SettingsPage.PRIVACY,
        key = PrefName.Incognito,
        desc = R.string.settings_incognito_summary
    )

    val hidePrivate = SettingDefinition(
        id = "common.hide_private",
        key = PrefName.HidePrivate,
        title = R.string.hide_private,
        desc = R.string.hide_private_desc,
        icon = R.drawable.ic_round_remove_red_eye_24,
        type = SettingType.SWITCH,
        page = SettingsPage.PRIVACY,
        group = SettingsGroup.PRIVACY
    )

    val adultOnlyContent = SettingDefinition(
        id = "common.adult_only_content",
        key = PrefName.AdultOnly,
        title = R.string.adult_only_content,
        desc = R.string.adult_only_content_desc,
        icon = R.drawable.ic_round_nsfw_24,
        type = SettingType.SWITCH,
        page = SettingsPage.PRIVACY,
        group = SettingsGroup.PRIVACY,
        isAvailable = { Anilist.adult }
    )

    val commentsButton = SettingDefinition(
        id = "accounts.comments_button",
        key = PrefName.CommentsEnabled,
        title = R.string.comments_button,
        desc = R.string.comments_button_desc,
        icon = R.drawable.ic_round_comment_24,
        type = SettingType.SWITCH,
        page = SettingsPage.PRIVACY,
        isAvailable = { (Anilist.token != null) }
    )

    val all = listOf(
        SettingDefinition(
            id = "privacy.spoilers", title = R.string.hide_spoiler_tags, key = PrefName.HideSpoilerTags,
            icon = R.drawable.format_spoiler_24, type = SettingType.SWITCH, page = SettingsPage.PRIVACY
        ),
        appLock,
        incognito,
        hidePrivate,
        adultOnlyContent,
        commentsButton
    )
}
