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

    val searchSourceList = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "common.search_source_list",
        key = PrefName.SearchSources,
        title = R.string.search_source_list,
        desc = R.string.search_source_list_desc,
        icon = R.drawable.ic_round_search_sources_24,
        type = SettingType.SWITCH,
        page = SettingsPage.EXTENSIONS
    )

    val all = listOf(
        searchSourceList,
        animeAddRepository,
        mangaAddRepository,
        proxy,
        nsfwExtention
    ) + listOf(
        "novel_repository" to R.string.novel_add_repository,
        "test" to R.string.extension_test,
        "installer" to R.string.index_installer,
        "skip_icons" to R.string.skip_loading_extension_icons
    ).map { (id, title) ->
        SettingDefinition(
            id = "extensions.$id", title = title, icon = R.drawable.ic_settings_ui,
            type = SettingType.ACTION, page = SettingsPage.EXTENSIONS,
            isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
        )
    }
}
