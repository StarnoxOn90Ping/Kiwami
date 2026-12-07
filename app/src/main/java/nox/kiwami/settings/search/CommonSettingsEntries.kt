package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.settings.SettingsCommonActivity
import nox.kiwami.settings.UserInterfaceSettingsActivity

internal fun MutableList<SearchableSetting>.addCommonSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.ui_settings),
            desc = context.getString(R.string.ui_settings_desc),
            icon = R.drawable.ic_round_auto_awesome_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = UserInterfaceSettingsActivity::class.java,
            highlightKey = context.getString(R.string.ui_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.download_manager_select),
            desc = context.getString(R.string.download_manager_select_desc),
            icon = R.drawable.ic_download_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.download_manager_select)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.download_wifi_only),
            desc = context.getString(R.string.download_wifi_only_desc),
            icon = R.drawable.lan_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.download_wifi_only)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.app_lock),
            desc = context.getString(R.string.app_lock_desc),
            icon = R.drawable.ic_round_lock_open_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.app_lock)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.backup_restore),
            desc = context.getString(R.string.backup_restore_desc),
            icon = R.drawable.backup_restore,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.backup_restore)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.change_download_location),
            desc = context.getString(R.string.change_download_location_desc),
            icon = R.drawable.ic_round_source_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.change_download_location)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.always_continue_content),
            desc = context.getString(R.string.always_continue_content_desc),
            icon = R.drawable.ic_round_delete_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.always_continue_content)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.hide_private),
            desc = context.getString(R.string.hide_private_desc),
            icon = R.drawable.ic_round_remove_red_eye_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.hide_private)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.search_source_list),
            desc = context.getString(R.string.search_source_list_desc),
            icon = R.drawable.ic_round_search_sources_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.search_source_list)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.recentlyListOnly),
            desc = context.getString(R.string.recentlyListOnly_desc),
            icon = R.drawable.ic_round_new_releases_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.recentlyListOnly)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.adult_only_content),
            desc = context.getString(R.string.adult_only_content_desc),
            icon = R.drawable.ic_round_nsfw_24,
            category = context.getString(R.string.common),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.common)}",
            targetActivity = SettingsCommonActivity::class.java,
            highlightKey = context.getString(R.string.adult_only_content),
            isVisible = Anilist.adult
        )
    )
}
