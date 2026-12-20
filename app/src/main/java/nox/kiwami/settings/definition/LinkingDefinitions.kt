package nox.kiwami.settings.definition

import nox.kiwami.R

object LinkingDefinitions {
    val linkingSettings = SettingDefinition(
        id = "linking.linking_settings",
        title = R.string.linking_settings,
        desc = R.string.linking_settings_desc,
        icon = R.drawable.format_link_24,
        type = SettingType.LINK,
        page = SettingsPage.LINKING,
        category = R.string.settings,
        path = emptyList()
    )

    val linkCenterTitle = SettingDefinition(
        id = "linking.link_center_title",
        title = R.string.link_center_title,
        desc = R.string.link_center_desc,
        icon = R.drawable.format_link_24,
        type = SettingType.LINK,
        page = SettingsPage.LINKING,
        category = R.string.settings
    )

    val all = listOf(
        linkingSettings,
        linkCenterTitle
    )
}
