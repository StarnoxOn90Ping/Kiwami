package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.PlayerSettingsActivity
import nox.kiwami.settings.SettingsAnimeActivity

internal fun MutableList<SearchableSetting>.addAnimeSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.player_settings),
            desc = context.getString(R.string.player_settings_desc),
            icon = R.drawable.ic_round_video_settings_24,
            category = context.getString(R.string.anime),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)}",
            targetActivity = PlayerSettingsActivity::class.java,
            highlightKey = context.getString(R.string.player_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.external_player),
            desc = context.getString(R.string.external_player_desc),
            icon = R.drawable.ic_open_24,
            category = context.getString(R.string.anime),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)}",
            targetActivity = SettingsAnimeActivity::class.java,
            highlightKey = context.getString(R.string.external_player)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.prefer_dub),
            desc = context.getString(R.string.prefer_dub_desc),
            icon = R.drawable.ic_round_audiotrack_24,
            category = context.getString(R.string.anime),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)}",
            targetActivity = SettingsAnimeActivity::class.java,
            highlightKey = context.getString(R.string.prefer_dub)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.show_yt),
            desc = context.getString(R.string.show_yt_desc),
            icon = R.drawable.ic_round_play_circle_24,
            category = context.getString(R.string.anime),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)}",
            targetActivity = SettingsAnimeActivity::class.java,
            highlightKey = context.getString(R.string.show_yt)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.include_list),
            desc = context.getString(R.string.include_list_anime_desc),
            icon = R.drawable.view_list_24,
            category = context.getString(R.string.anime),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)}",
            targetActivity = SettingsAnimeActivity::class.java,
            highlightKey = context.getString(R.string.include_list)
        )
    )
}

internal fun MutableList<SearchableSetting>.addPlayerSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.default_speed),
            desc = context.getString(R.string.default_playback_speed, "1x"),
            icon = R.drawable.ic_round_play_circle_24,
            category = context.getString(R.string.player_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)} > ${context.getString(R.string.player_settings)}",
            targetActivity = PlayerSettingsActivity::class.java,
            highlightKey = context.getString(R.string.default_speed)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.cursed_speeds),
            desc = context.getString(R.string.cursed_speeds),
            icon = R.drawable.ic_round_play_circle_24,
            category = context.getString(R.string.player_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.anime)} > ${context.getString(R.string.player_settings)}",
            targetActivity = PlayerSettingsActivity::class.java,
            highlightKey = context.getString(R.string.cursed_speeds)
        )
    )
}
