package nox.kiwami.settings.definition

import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object DataDefinitions {
    fun downloadsEnabled(): Boolean =
        PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled) &&
            PrefManager.getVal<Boolean>(PrefName.DownloaderEnabled)

    val downloadStorage = SettingDefinition(
        id = "data.download_storage",
        title = R.string.download_storage,
        desc = R.string.download_storage_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.LINK,
        page = SettingsPage.DATA,
        isAvailable = ::downloadsEnabled
    )

    val autoDeleteDownloads = SettingDefinition(
        id = "data.auto_delete_downloads",
        title = R.string.auto_delete_downloads,
        desc = R.string.auto_delete_downloads_desc,
        icon = R.drawable.ic_round_delete_24,
        type = SettingType.SWITCH,
        page = SettingsPage.DATA,
        isAvailable = ::downloadsEnabled
    )

    val clearCache = SettingDefinition(
        id = "data.clear_cache",
        title = R.string.clear_cache,
        desc = R.string.settings_cache_summary,
        icon = R.drawable.ic_round_delete_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA
    )

    val autoBackupInterval = SettingDefinition(
        id = "data.auto_backup_interval",
        title = R.string.auto_backup_interval,
        icon = R.drawable.ic_round_schedule_24,
        type = SettingType.CHOICE,
        page = SettingsPage.DATA,
        key = PrefName.AutoBackupInterval
    )

    val autoBackupMaxCopies = SettingDefinition(
        id = "data.auto_backup_max_copies",
        title = R.string.auto_backup_max_copies,
        icon = R.drawable.backup_restore,
        type = SettingType.CHOICE,
        page = SettingsPage.DATA,
        key = PrefName.AutoBackupMaxCopies
    )

    val autoBackup = SettingDefinition(
        id = "data.auto_backup",
        title = R.string.auto_backup,
        icon = R.drawable.backup_restore,
        type = SettingType.INFO,
        page = SettingsPage.DATA
    )

    val backupNow = SettingDefinition(
        id = "data.backup_now",
        title = R.string.backup_now,
        desc = R.string.backup_now_desc,
        icon = R.drawable.ic_round_save_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA
    )

    val restoreBackup = SettingDefinition(
        id = "data.restore_backup",
        title = R.string.restore_backup,
        desc = R.string.restore_backup_desc,
        icon = R.drawable.backup_restore,
        type = SettingType.ACTION,
        page = SettingsPage.DATA
    )

    val changeDownloadDirectory = SettingDefinition(
        id = "data.change_download_directory",
        title = R.string.change_download_directory,
        desc = R.string.change_download_directory_desc,
        icon = R.drawable.ic_round_folder_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA,
        key = PrefName.DownloadsDir,
        isAvailable = ::downloadsEnabled
    )

    val rebuildDownloadIndex = SettingDefinition(
        id = "data.rebuild_download_index",
        title = R.string.rebuild_download_index,
        desc = R.string.rebuild_download_index_desc,
        icon = R.drawable.ic_round_refresh_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA,
        isAvailable = ::downloadsEnabled
    )

    val purgeDownloads = SettingDefinition(
        id = "data.purge_downloads",
        title = R.string.settings_delete_downloads,
        desc = R.string.settings_purge_summary,
        icon = R.drawable.ic_round_delete_forever_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA,
        isAvailable = ::downloadsEnabled
    )

    val preferredDownloadResolutions = SettingDefinition(
        id = "anime.preferred_download_resolutions",
        title = R.string.preferred_download_resolutions,
        icon = R.drawable.ic_round_high_quality_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA,
        key = PrefName.PreferredDownloadResolutions,
        isAvailable = ::downloadsEnabled
    )

    val smartDownloadAnime = SettingDefinition(
        id = "anime.smart_download_anime",
        title = R.string.smart_download_anime,
        desc = R.string.smart_download_anime_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.SWITCH,
        page = SettingsPage.DATA,
        key = PrefName.SmartDownloadAnime,
        isAvailable = ::downloadsEnabled
    )

    val smartDownloadManga = SettingDefinition(
        id = "manga.smart_download_manga",
        title = R.string.smart_download_manga,
        desc = R.string.smart_download_manga_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.SWITCH,
        page = SettingsPage.DATA,
        key = PrefName.SmartDownloadManga,
        isAvailable = ::downloadsEnabled
    )

    val downloadManagerSelect = SettingDefinition(
        id = "common.download_manager_select",
        key = PrefName.DownloadManager,
        title = R.string.download_manager_select,
        desc = R.string.download_manager_select_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.CHOICE,
        page = SettingsPage.DATA,
        group = SettingsGroup.DOWNLOADS,
        isAvailable = ::downloadsEnabled
    )

    val downloadWifiOnly = SettingDefinition(
        id = "common.download_wifi_only",
        key = PrefName.DownloadWifiOnly,
        title = R.string.download_wifi_only,
        desc = R.string.download_wifi_only_desc,
        icon = R.drawable.ic_round_wifi_24,
        type = SettingType.SWITCH,
        page = SettingsPage.DATA,
        group = SettingsGroup.DOWNLOADS,
        isAvailable = ::downloadsEnabled
    )

    val parallel = SettingDefinition(
        id = "data.settings_parallel",
        title = R.string.settings_parallel,
        icon = R.drawable.ic_download_24,
        type = SettingType.CHOICE,
        page = SettingsPage.DATA,
        key = PrefName.MaxParallelDownloads,
        desc = R.string.settings_parallel_desc,
        isAvailable = ::downloadsEnabled
    )

    val selective = SettingDefinition(
        id = "data.settings_selective",
        title = R.string.settings_selective,
        icon = R.drawable.backup_restore,
        type = SettingType.ACTION,
        page = SettingsPage.DATA,
        desc = R.string.settings_selective_desc
    )

    val clearFetchedImages = SettingDefinition(
        id = "data.clear_fetched_images", title = R.string.fetched_images_clear,
        desc = R.string.fetched_images_desc, icon = R.drawable.ic_round_delete_24,
        type = SettingType.ACTION, page = SettingsPage.DATA
    )

    val all = listOf(
        downloadStorage,
        clearCache,
        clearFetchedImages,
        downloadManagerSelect,
        parallel,
        downloadWifiOnly,
        changeDownloadDirectory,
        autoDeleteDownloads,
        preferredDownloadResolutions,
        smartDownloadAnime,
        smartDownloadManga,
        autoBackupInterval,
        autoBackupMaxCopies,
        autoBackup,
        backupNow,
        selective,
        restoreBackup,
        rebuildDownloadIndex,
        purgeDownloads
    )
}
