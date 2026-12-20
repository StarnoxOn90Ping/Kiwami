package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object DataDefinitions {
    val downloadStorage = SettingDefinition(
        id = "data.download_storage",
        title = R.string.download_storage,
        desc = R.string.download_storage_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.LINK,
        page = SettingsPage.DATA
    )

    val autoDeleteDownloads = SettingDefinition(
        id = "data.auto_delete_downloads",
        title = R.string.auto_delete_downloads,
        desc = R.string.auto_delete_downloads_desc,
        icon = R.drawable.ic_round_delete_24,
        type = SettingType.SWITCH,
        page = SettingsPage.DATA
    )

    val clearCache = SettingDefinition(
        id = "data.clear_cache",
        title = R.string.clear_cache,
        desc = R.string.clear_cache_desc,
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
        type = SettingType.ACTION,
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
        key = PrefName.DownloadsDir
    )

    val rebuildDownloadIndex = SettingDefinition(
        id = "data.rebuild_download_index",
        title = R.string.rebuild_download_index,
        desc = R.string.rebuild_download_index_desc,
        icon = R.drawable.ic_round_refresh_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA
    )

    val purgeDownloads = SettingDefinition(
        id = "data.purge_downloads",
        title = R.string.purge_downloads,
        desc = R.string.purge_downloads_desc,
        icon = R.drawable.ic_round_delete_forever_24,
        type = SettingType.ACTION,
        page = SettingsPage.DATA
    )

    val all = listOf(
        downloadStorage,
        autoDeleteDownloads,
        clearCache,
        autoBackupInterval,
        autoBackupMaxCopies,
        autoBackup,
        backupNow,
        restoreBackup,
        changeDownloadDirectory,
        rebuildDownloadIndex,
        purgeDownloads
    )
}
