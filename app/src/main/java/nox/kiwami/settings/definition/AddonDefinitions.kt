package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object AddonDefinitions {
    val addons = SettingDefinition(
        id = "addons.addons",
        title = R.string.addons,
        desc = R.string.addons_desc,
        icon = R.drawable.ic_extension,
        type = SettingType.LINK,
        page = SettingsPage.ADDONS
    )

    val extensions = SettingDefinition(
        id = "addons.extensions",
        key = PrefName.ExtensionsEnabled,
        title = R.string.extensions,
        desc = R.string.addons_extensions_desc,
        icon = R.drawable.ic_extension,
        type = SettingType.SWITCH,
        page = SettingsPage.ADDONS
    )

    val addonsDownloader = SettingDefinition(
        id = "addons.addons_downloader",
        key = PrefName.DownloaderEnabled,
        title = R.string.addons_downloader,
        desc = R.string.addons_downloader_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ADDONS
    )

    val all = listOf(
        addons,
        extensions,
        addonsDownloader
    )
}
