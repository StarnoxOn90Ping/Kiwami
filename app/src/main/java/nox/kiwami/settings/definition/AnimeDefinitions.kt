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

    val purgeAnimeDownloads = SettingDefinition(
        id = "anime.purge_anime_downloads",
        title = R.string.purge_anime_downloads,
        desc = R.string.purge_anime_downloads_desc,
        icon = R.drawable.ic_round_delete_forever_24,
        type = SettingType.ACTION,
        page = SettingsPage.ANIME
    )

    val defaultAnimeExtension = SettingDefinition(
        id = "anime.default_anime_extension",
        title = R.string.default_anime_extension,
        icon = R.drawable.ic_extension,
        type = SettingType.ACTION,
        page = SettingsPage.ANIME,
        key = PrefName.DefaultAnimeSource
    )

    val preferredDownloadResolutions = SettingDefinition(
        id = "anime.preferred_download_resolutions",
        title = R.string.preferred_download_resolutions,
        icon = R.drawable.ic_round_high_quality_24,
        type = SettingType.ACTION,
        page = SettingsPage.ANIME,
        key = PrefName.PreferredDownloadResolutions
    )

    val autoSelectServer = SettingDefinition(
        id = "anime.auto_select_server_title",
        title = R.string.auto_select_server_title,
        desc = R.string.auto_select_server_desc,
        icon = R.drawable.ic_round_auto_awesome_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME,
        key = PrefName.AutoSelectServer
    )

    val smartDownloadAnime = SettingDefinition(
        id = "anime.smart_download_anime",
        title = R.string.smart_download_anime,
        desc = R.string.smart_download_anime_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ANIME,
        key = PrefName.SmartDownloadAnime
    )

    val preferDub = SettingDefinition(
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

    val all = listOf(
        playerSettings,
        externalPlayer,
        purgeAnimeDownloads,
        defaultAnimeExtension,
        preferredDownloadResolutions,
        autoSelectServer,
        smartDownloadAnime,
        preferDub,
        showYt,
        includeList
    )
}
