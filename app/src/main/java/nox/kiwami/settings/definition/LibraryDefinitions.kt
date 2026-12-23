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

    val searchSourceList = SettingDefinition(
        id = "common.search_source_list",
        key = PrefName.SearchSources,
        title = R.string.search_source_list,
        desc = R.string.search_source_list_desc,
        icon = R.drawable.ic_round_search_sources_24,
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

    val all = listOf(
        alwaysContinueContent,
        searchSourceList,
        recentlyListOnly
    )
}
