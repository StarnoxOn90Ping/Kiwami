package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.StreakSettingsActivity

internal fun MutableList<SearchableSetting>.addStreakSettings(context: Context) {
    listOf(
        R.string.streak_settings to R.string.streak_settings_desc,
        R.string.streak_button_fire to R.string.streak_settings_desc,
        R.string.streak_debug to R.string.streak_debug_info,
        R.string.streak_grace to R.string.streak_stages_text
    ).forEach { (title, desc) ->
        add(
            SearchableSetting(
                title = context.getString(title),
                desc = context.getString(desc).lineSequence().first(),
                icon = R.drawable.ic_streak_fire_24,
                category = context.getString(R.string.streak_settings),
                breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.streak_settings)}",
                targetActivity = StreakSettingsActivity::class.java,
                highlightKey = context.getString(title)
            )
        )
    }
}
