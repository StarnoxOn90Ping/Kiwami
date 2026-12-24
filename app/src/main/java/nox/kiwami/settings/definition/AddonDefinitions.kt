package nox.kiwami.settings.definition

import nox.kiwami.settings.saving.PrefManager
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

    val manage = SettingDefinition(
        id = "addons.addons_manage_extensions",
        title = R.string.addons_manage_extensions,
        icon = R.drawable.ic_extension,
        type = SettingType.LINK,
        page = SettingsPage.ADDONS,
        desc = R.string.addons_manage_extensions_desc,
        isAvailable = { PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled) }
    )

    val dns = SettingDefinition(
        id = "addons.settings_dns_provider",
        title = R.string.settings_dns_provider,
        icon = R.drawable.ic_round_dns_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NETWORK,
        key = PrefName.DohProvider,
        desc = R.string.selected_dns
    )

    val network = SettingDefinition(
        id = "addons.network", title = R.string.settings_network_title,
        desc = R.string.settings_network_desc, icon = R.drawable.ic_round_dns_24,
        type = SettingType.LINK, page = SettingsPage.ADDONS
    )
    val setup = SettingDefinition(
        id = "network.setup", title = R.string.proxy_setup, desc = R.string.proxy_setup_desc,
        icon = R.drawable.lan_24, type = SettingType.ACTION, page = SettingsPage.NETWORK
    )
    val agent = SettingDefinition(
        id = "network.agent", title = R.string.user_agent, desc = R.string.user_agent_desc,
        icon = R.drawable.ic_round_smartphone_24, type = SettingType.ACTION, page = SettingsPage.NETWORK
    )

    val all = listOf(
        addons,
        extensions,
        manage,
        addonsDownloader,
        network, dns, ExtensionDefinitions.proxy, setup, agent
    )
}
