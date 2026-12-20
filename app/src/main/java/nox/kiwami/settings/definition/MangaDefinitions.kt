package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.ReaderSettingsActivity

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

    val all = listOf(
        readerSettings
    )
}
