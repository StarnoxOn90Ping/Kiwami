package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.settings.saving.PrefName

object CommonDefinitions {
    val downloadManagerSelect = SettingDefinition(
        id = "common.download_manager_select",
        key = PrefName.DownloadManager,
        title = R.string.download_manager_select,
        desc = R.string.download_manager_select_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.CHOICE,
        page = SettingsPage.COMMON,
        group = SettingsGroup.DOWNLOADS
    )

    val downloadWifiOnly = SettingDefinition(
        id = "common.download_wifi_only",
        key = PrefName.DownloadWifiOnly,
        title = R.string.download_wifi_only,
        desc = R.string.download_wifi_only_desc,
        icon = R.drawable.ic_round_wifi_24,
        type = SettingType.SWITCH,
        page = SettingsPage.COMMON,
        group = SettingsGroup.DOWNLOADS
    )

    val appLock = SettingDefinition(
        id = "common.app_lock",
        title = R.string.app_lock,
        desc = R.string.app_lock_desc,
        icon = R.drawable.ic_round_lock_24,
        type = SettingType.LINK,
        page = SettingsPage.COMMON,
        group = SettingsGroup.PRIVACY
    )

    val backupRestore = SettingDefinition(
        id = "common.backup_restore",
        title = R.string.backup_restore,
        desc = R.string.backup_restore_desc,
        icon = R.drawable.backup_restore,
        type = SettingType.LINK,
        page = SettingsPage.COMMON,
        group = SettingsGroup.DOWNLOADS
    )

    val changeDownloadLocation = SettingDefinition(
        id = "common.change_download_location",
        key = PrefName.DownloadsDir,
        title = R.string.change_download_location,
        desc = R.string.change_download_location_desc,
        icon = R.drawable.ic_round_source_24,
        type = SettingType.ACTION,
        page = SettingsPage.COMMON,
        group = SettingsGroup.DOWNLOADS
    )

    val alwaysContinueContent = SettingDefinition(
        id = "common.always_continue_content",
        key = PrefName.ContinueMedia,
        title = R.string.always_continue_content,
        desc = R.string.always_continue_content_desc,
        icon = R.drawable.ic_round_replay_24,
        type = SettingType.SWITCH,
        page = SettingsPage.COMMON
    )

    val hidePrivate = SettingDefinition(
        id = "common.hide_private",
        key = PrefName.HidePrivate,
        title = R.string.hide_private,
        desc = R.string.hide_private_desc,
        icon = R.drawable.ic_round_remove_red_eye_24,
        type = SettingType.SWITCH,
        page = SettingsPage.COMMON,
        group = SettingsGroup.PRIVACY
    )

    val searchSourceList = SettingDefinition(
        id = "common.search_source_list",
        key = PrefName.SearchSources,
        title = R.string.search_source_list,
        desc = R.string.search_source_list_desc,
        icon = R.drawable.ic_round_search_sources_24,
        type = SettingType.SWITCH,
        page = SettingsPage.COMMON
    )

    val recentlyListOnly = SettingDefinition(
        id = "common.recentlyListOnly",
        key = PrefName.RecentlyListOnly,
        title = R.string.recentlyListOnly,
        desc = R.string.recentlyListOnly_desc,
        icon = R.drawable.ic_round_person_24,
        type = SettingType.SWITCH,
        page = SettingsPage.COMMON
    )

    val adultOnlyContent = SettingDefinition(
        id = "common.adult_only_content",
        key = PrefName.AdultOnly,
        title = R.string.adult_only_content,
        desc = R.string.adult_only_content_desc,
        icon = R.drawable.ic_round_nsfw_24,
        type = SettingType.SWITCH,
        page = SettingsPage.COMMON,
        group = SettingsGroup.PRIVACY,
        isAvailable = { Anilist.adult }
    )

    val all = listOf(
        downloadManagerSelect,
        downloadWifiOnly,
        appLock,
        backupRestore,
        changeDownloadLocation,
        alwaysContinueContent,
        hidePrivate,
        searchSourceList,
        recentlyListOnly,
        adultOnlyContent
    )
}
