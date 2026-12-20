package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.ReaderSettingsActivity
import nox.kiwami.settings.saving.PrefName

object MangaDefinitions {
    val readerSettings = SettingDefinition(
        id = "manga.reader_settings",
        title = R.string.reader_settings,
        desc = R.string.reader_settings_desc,
        icon = R.drawable.ic_round_reader_settings,
        type = SettingType.LINK,
        page = SettingsPage.MANGA,
        target = ReaderSettingsActivity::class.java
    )

    val defaultMangaExtension = SettingDefinition(
        id = "manga.default_manga_extension",
        title = R.string.default_manga_extension,
        icon = R.drawable.ic_extension,
        type = SettingType.ACTION,
        page = SettingsPage.MANGA
    )

    val purgeMangaDownloads = SettingDefinition(
        id = "manga.purge_manga_downloads",
        title = R.string.purge_manga_downloads,
        desc = R.string.purge_manga_downloads_desc,
        icon = R.drawable.ic_round_delete_forever_24,
        type = SettingType.ACTION,
        page = SettingsPage.MANGA
    )

    val purgeNovelDownloads = SettingDefinition(
        id = "manga.purge_novel_downloads",
        title = R.string.purge_novel_downloads,
        desc = R.string.purge_novel_downloads_desc,
        icon = R.drawable.ic_round_delete_forever_24,
        type = SettingType.ACTION,
        page = SettingsPage.MANGA
    )

    val smartDownloadManga = SettingDefinition(
        id = "manga.smart_download_manga",
        title = R.string.smart_download_manga,
        desc = R.string.smart_download_manga_desc,
        icon = R.drawable.ic_download_24,
        type = SettingType.SWITCH,
        page = SettingsPage.MANGA,
        key = PrefName.SmartDownloadManga
    )

    val includeList = SettingDefinition(
        id = "manga.include_list",
        title = R.string.include_list,
        desc = R.string.include_list_desc,
        icon = R.drawable.view_list_24,
        type = SettingType.SWITCH,
        page = SettingsPage.MANGA,
        key = PrefName.IncludeMangaList
    )

    val all = listOf(
        readerSettings,
        defaultMangaExtension,
        purgeMangaDownloads,
        purgeNovelDownloads,
        smartDownloadManga,
        includeList
    )
}
