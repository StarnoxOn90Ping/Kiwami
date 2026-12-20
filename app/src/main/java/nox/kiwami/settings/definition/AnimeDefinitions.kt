package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.PlayerSettingsActivity
import nox.kiwami.settings.saving.PrefName

object AnimeDefinitions {
    val playerSettings = SettingDefinition(
        id = "anime.player_settings",
        title = R.string.player_settings,
        desc = R.string.player_settings_desc,
        icon = R.drawable.ic_round_video_settings_24,
        type = SettingType.LINK,
        page = SettingsPage.ANIME,
        target = PlayerSettingsActivity::class.java
    )

    val externalPlayer = SettingDefinition(
        id = "anime.external_player",
        title = R.string.external_player,
        desc = R.string.external_player_desc,
        icon = R.drawable.ic_open_24,
        type = SettingType.ACTION,
        page = SettingsPage.ANIME
    )

    val preferDub = SettingDefinition(
        id = "anime.prefer_dub",
        key = PrefName.SettingsPreferDub,
        title = R.string.prefer_dub,
        desc = R.string.prefer_dub_desc,
        icon = R.drawable.ic_round_audiotrack_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME
    )

    val showYt = SettingDefinition(
        id = "anime.show_yt",
        key = PrefName.ShowYtButton,
        title = R.string.show_yt,
        desc = R.string.show_yt_desc,
        icon = R.drawable.ic_round_play_circle_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME
    )

    val includeList = SettingDefinition(
        id = "anime.include_list",
        key = PrefName.IncludeAnimeList,
        title = R.string.include_list,
        desc = R.string.include_list_anime_desc,
        icon = R.drawable.view_list_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME
    )

    val all = listOf(
        playerSettings,
        externalPlayer,
        preferDub,
        showYt,
        includeList
    )
}
