package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.ReaderSettingsActivity

internal fun MutableList<SearchableSetting>.addReaderSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.reader_settings),
            desc = context.getString(R.string.reader_settings_desc),
            icon = R.drawable.ic_round_reader_settings,
            category = context.getString(R.string.manga),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.manga)}",
            targetActivity = ReaderSettingsActivity::class.java,
            highlightKey = context.getString(R.string.reader_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.true_colors),
            desc = context.getString(R.string.true_colors),
            icon = R.drawable.ic_palette,
            category = context.getString(R.string.reader_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.manga)} > ${context.getString(R.string.reader_settings)}",
            targetActivity = ReaderSettingsActivity::class.java,
            highlightKey = context.getString(R.string.true_colors)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.crop_borders),
            desc = context.getString(R.string.crop_borders),
            icon = R.drawable.ic_round_screen_rotation_alt_24,
            category = context.getString(R.string.reader_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.manga)} > ${context.getString(R.string.reader_settings)}",
            targetActivity = ReaderSettingsActivity::class.java,
            highlightKey = context.getString(R.string.crop_borders)
        )
    )
}
