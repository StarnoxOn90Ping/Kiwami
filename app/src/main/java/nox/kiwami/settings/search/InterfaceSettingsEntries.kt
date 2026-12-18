package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.UserInterfaceSettingsActivity

internal fun MutableList<SearchableSetting>.addInterfaceSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.ui_settings),
            desc = context.getString(R.string.ui_settings_desc),
            icon = R.drawable.ic_round_auto_awesome_24,
            category = context.getString(R.string.settings),
            breadcrumbs = context.getString(R.string.settings),
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.ui_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.immersive_mode),
            desc = context.getString(R.string.immersive_mode_info),
            icon = R.drawable.ic_round_fullscreen_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.immersive_mode)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.hide_notification_dot),
            desc = context.getString(R.string.hide_notification_dot),
            icon = R.drawable.ic_round_notifications_active_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.hide_notification_dot)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.home_layout_show),
            desc = context.getString(R.string.home_layout_show),
            icon = R.drawable.ic_round_playlist_add_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.home_layout_show)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.small_view),
            desc = context.getString(R.string.small_view),
            icon = R.drawable.ic_round_art_track_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.small_view)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.airing_dot_position),
            desc = context.getString(R.string.airing_dot_position),
            icon = R.drawable.ic_round_tune_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.airing_dot_position)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.episode_numbers_style),
            desc = context.getString(R.string.episode_numbers_style),
            icon = R.drawable.ic_round_view_list_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.episode_numbers_style)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.carousel_clearlogo),
            desc = context.getString(R.string.carousel_clearlogo_desc),
            icon = R.drawable.ic_round_auto_awesome_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.carousel_clearlogo)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.banner_animations),
            desc = context.getString(R.string.banner_animations),
            icon = R.drawable.ic_round_animation_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.banner_animations)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.layout_animations),
            desc = context.getString(R.string.layout_animations),
            icon = R.drawable.ic_round_animation_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.layout_animations)
        )
    )

    add(
        SearchableSetting(
            title = context.getString(R.string.watched_shimmer),
            desc = context.getString(R.string.watched_shimmer_desc),
            icon = R.drawable.ic_round_animation_24,
            category = context.getString(R.string.ui_settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.ui_settings)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.watched_shimmer)
        )
    )
}
