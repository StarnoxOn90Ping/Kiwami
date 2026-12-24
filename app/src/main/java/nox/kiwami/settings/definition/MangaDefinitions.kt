package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.ReaderSettingsActivity
import nox.kiwami.settings.saving.PrefName

object MangaDefinitions {
    val readerSettings = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "manga.reader_settings",
        title = R.string.reader_settings,
        desc = R.string.media_reader_summary,
        icon = R.drawable.ic_round_reader_settings,
        type = SettingType.LINK,
        page = SettingsPage.MANGA,
        target = ReaderSettingsActivity::class.java
    )

    val defaultMangaExtension = SettingDefinition(
        isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) },
        id = "manga.default_manga_extension",
        title = R.string.default_manga_extension,
        icon = R.drawable.ic_extension,
        type = SettingType.ACTION,
        page = SettingsPage.MANGA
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
        includeList
    )
}
