package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object LibraryDefinitions {
    val alwaysContinueContent = SettingDefinition(
        id = "common.always_continue_content",
        key = PrefName.ContinueMedia,
        title = R.string.always_continue_content,
        desc = R.string.always_continue_content_desc,
        icon = R.drawable.ic_round_replay_24,
        type = SettingType.SWITCH,
        page = SettingsPage.LIBRARY
    )

    val recentlyListOnly = SettingDefinition(
        id = "common.recentlyListOnly",
        key = PrefName.RecentlyListOnly,
        title = R.string.recentlyListOnly,
        desc = R.string.recentlyListOnly_desc,
        icon = R.drawable.ic_round_person_24,
        type = SettingType.SWITCH,
        page = SettingsPage.LIBRARY
    )

    val animeExplore = SettingDefinition(
        id = "anime.include_list",
        title = R.string.explore_anime_library,
        desc = R.string.include_list_anime_desc,
        icon = R.drawable.view_list_24,
        type = SettingType.SWITCH,
        page = SettingsPage.LIBRARY,
        key = PrefName.IncludeAnimeList
    )

    val mangaExplore = SettingDefinition(
        id = "manga.include_list",
        title = R.string.explore_manga_library,
        desc = R.string.include_list_desc,
        icon = R.drawable.view_list_24,
        type = SettingType.SWITCH,
        page = SettingsPage.LIBRARY,
        key = PrefName.IncludeMangaList
    )

    val all = listOf(
        mangaExplore,
        animeExplore,
        alwaysContinueContent,
        recentlyListOnly
    )
}
