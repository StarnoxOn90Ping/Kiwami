package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.PlayerSettingsActivity
import nox.kiwami.settings.saving.PrefName

object AnimeDefinitions {
    val playerSettings = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "anime.player_settings",
        title = R.string.player_settings,
        desc = R.string.player_settings_desc,
        icon = R.drawable.ic_round_video_settings_24,
        type = SettingType.LINK,
        page = SettingsPage.ANIME,
        target = PlayerSettingsActivity::class.java
    )

    val externalPlayer = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "anime.external_player",
        title = R.string.external_player,
        key = PrefName.ExternalPlayer,
        desc = R.string.external_player_desc,
        icon = R.drawable.ic_open_24,
        type = SettingType.ACTION,
        page = SettingsPage.ANIME
    )

    val defaultAnimeExtension = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "anime.default_anime_extension",
        title = R.string.default_anime_extension,
        icon = R.drawable.ic_extension,
        type = SettingType.ACTION,
        page = SettingsPage.ANIME,
        key = PrefName.DefaultAnimeSource
    )

    val autoSelectServer = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "anime.auto_select_server_title",
        title = R.string.auto_select_server_title,
        desc = R.string.auto_select_server_desc,
        icon = R.drawable.ic_round_auto_awesome_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME,
        key = PrefName.AutoSelectServer
    )

    val preferDub = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "anime.prefer_dub",
        title = R.string.prefer_dub,
        desc = R.string.prefer_dub_desc,
        icon = R.drawable.ic_round_audiotrack_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME,
        key = PrefName.SettingsPreferDub
    )

    val showYt = SettingDefinition(
        id = "anime.show_yt",
        title = R.string.show_yt,
        desc = R.string.show_yt_desc,
        icon = R.drawable.ic_round_play_circle_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME,
        key = PrefName.ShowYtButton
    )

    val includeList = SettingDefinition(
        id = "anime.include_list",
        title = R.string.include_list,
        desc = R.string.include_list_anime_desc,
        icon = R.drawable.view_list_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME,
        key = PrefName.IncludeAnimeList
    )

    val defaultView = SettingDefinition(
        id = "anime.default_view",
        key = PrefName.AnimeDefaultView,
        title = R.string.default_ep_view,
        icon = R.drawable.ic_settings_anime,
        type = SettingType.CHOICE,
        page = SettingsPage.ANIME,
        focusView = R.id.settingsEpList
    )

    val all = listOf(
        defaultView,
        playerSettings,
        defaultAnimeExtension,
        autoSelectServer,
        preferDub,
        includeList,
        showYt,
        externalPlayer
    )
}
