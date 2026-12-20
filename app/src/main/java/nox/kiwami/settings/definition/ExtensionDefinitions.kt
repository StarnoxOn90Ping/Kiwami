package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object ExtensionDefinitions {
    val animeAddRepository = SettingDefinition(
        id = "extensions.anime_add_repository",
        title = R.string.anime_add_repository,
        desc = R.string.anime_add_repository_desc,
        icon = R.drawable.ic_github,
        type = SettingType.ACTION,
        page = SettingsPage.EXTENSIONS,
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
    )

    val mangaAddRepository = SettingDefinition(
        id = "extensions.manga_add_repository",
        title = R.string.manga_add_repository,
        desc = R.string.manga_add_repository_desc,
        icon = R.drawable.ic_github,
        type = SettingType.ACTION,
        page = SettingsPage.EXTENSIONS,
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
    )

    val proxy = SettingDefinition(
        id = "extensions.proxy",
        key = PrefName.EnableSocks5Proxy,
        title = R.string.proxy,
        desc = R.string.proxy_desc,
        icon = R.drawable.swap_horizontal_circle_24,
        type = SettingType.SWITCH,
        page = SettingsPage.EXTENSIONS,
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
    )

    val nsfwExtention = SettingDefinition(
        id = "extensions.NSFWExtention",
        key = PrefName.NSFWExtension,
        title = R.string.NSFWExtention,
        desc = R.string.NSFWExtention_desc,
        icon = R.drawable.ic_round_nsfw_24,
        type = SettingType.SWITCH,
        page = SettingsPage.EXTENSIONS,
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
    )

    val all = listOf(
        animeAddRepository,
        mangaAddRepository,
        proxy,
        nsfwExtention
    )
}
