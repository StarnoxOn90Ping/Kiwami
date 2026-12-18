package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalConfig
import nox.kiwami.settings.AnilistSettingsActivity
import nox.kiwami.settings.LinkingSettingsActivity
import nox.kiwami.settings.MalSettingsActivity
import nox.kiwami.settings.TransferSettingsActivity
import nox.kiwami.settings.DiscordSettingsActivity
import nox.kiwami.settings.SettingsAccountActivity
import nox.kiwami.settings.SettingsNotificationActivity

internal fun MutableList<SearchableSetting>.addNotificationSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.subscriptions_checking_time),
            desc = context.getString(R.string.subscriptions_checking_time),
            icon = R.drawable.ic_round_notifications_none_24,
            category = context.getString(R.string.notifications),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.notifications)}",
            targetActivity = SettingsNotificationActivity::class.java,
            highlightKey = context.getString(R.string.subscriptions_checking_time)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.comment_notification_checking_time),
            desc = context.getString(R.string.comment_notification_checking_time_desc),
            icon = R.drawable.ic_round_notifications_none_24,
            category = context.getString(R.string.notifications),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.notifications)}",
            targetActivity = SettingsNotificationActivity::class.java,
            highlightKey = context.getString(R.string.comment_notification_checking_time)
        )
    )
}

internal fun MutableList<SearchableSetting>.addAccountSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.discord_settings),
            desc = context.getString(R.string.discord_settings_desc),
            icon = R.drawable.ic_discord,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)}",
            targetActivity = SettingsAccountActivity::class.java,
            highlightKey = context.getString(R.string.discord_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.enable_rpc),
            desc = context.getString(R.string.enable_rpc_desc),
            icon = R.drawable.interests_24,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)} > ${context.getString(R.string.discord_settings)}",
            targetActivity = DiscordSettingsActivity::class.java,
            highlightKey = context.getString(R.string.enable_rpc)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.discord_status_title),
            icon = R.drawable.discord_status_online,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)} > ${context.getString(R.string.discord_settings)}",
            targetActivity = DiscordSettingsActivity::class.java,
            highlightKey = context.getString(R.string.discord_status_title)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.discord_rpc_display),
            desc = context.getString(R.string.discord_rpc_display_desc),
            icon = R.drawable.ic_discord,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)} > ${context.getString(R.string.discord_settings)}",
            targetActivity = DiscordSettingsActivity::class.java,
            highlightKey = context.getString(R.string.discord_rpc_display)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.anilist_settings),
            desc = context.getString(R.string.alsettings_desc),
            icon = R.drawable.ic_anilist,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)}",
            targetActivity = AnilistSettingsActivity::class.java,
            highlightKey = context.getString(R.string.anilist_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.mal_settings),
            desc = context.getString(R.string.mal_settings_desc),
            icon = R.drawable.ic_mal_m,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)}",
            targetActivity = MalSettingsActivity::class.java,
            highlightKey = context.getString(R.string.mal_settings),
            isVisible = MalConfig.isConfigured && MalAuth.isLoggedIn
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.transfer_settings),
            desc = context.getString(R.string.transfer_settings_desc),
            icon = R.drawable.swap_horizontal_circle_24,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)}",
            targetActivity = TransferSettingsActivity::class.java,
            highlightKey = context.getString(R.string.transfer_settings),
            isVisible = MalConfig.isConfigured && MalAuth.isLoggedIn
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.import_title),
            desc = context.getString(R.string.import_desc),
            icon = R.drawable.swap_horizontal_circle_24,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)} > ${context.getString(R.string.transfer_settings)}",
            targetActivity = TransferSettingsActivity::class.java,
            highlightKey = context.getString(R.string.import_title),
            isVisible = MalConfig.isConfigured && MalAuth.isLoggedIn
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.history_title),
            desc = context.getString(R.string.history_desc),
            icon = R.drawable.ic_round_history_24,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)} > ${context.getString(R.string.transfer_settings)}",
            targetActivity = TransferSettingsActivity::class.java,
            highlightKey = context.getString(R.string.history_title),
            isVisible = MalConfig.isConfigured && MalAuth.isLoggedIn
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.linking_settings),
            desc = context.getString(R.string.linking_settings_desc),
            icon = R.drawable.format_link_24,
            category = context.getString(R.string.settings),
            breadcrumbs = context.getString(R.string.settings),
            targetActivity = LinkingSettingsActivity::class.java,
            highlightKey = context.getString(R.string.linking_settings)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.link_center_title),
            desc = context.getString(R.string.link_center_desc),
            icon = R.drawable.format_link_24,
            category = context.getString(R.string.settings),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.linking_settings)}",
            targetActivity = LinkingSettingsActivity::class.java,
            highlightKey = context.getString(R.string.link_center_title)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.comments_button),
            desc = context.getString(R.string.comments_button_desc),
            icon = R.drawable.ic_round_comment_24,
            category = context.getString(R.string.accounts),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.accounts)}",
            targetActivity = SettingsAccountActivity::class.java,
            highlightKey = context.getString(R.string.comments_button),
            isVisible = (Anilist.token != null)
        )
    )
}
