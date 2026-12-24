package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.settings.saving.PrefName

object NotificationDefinitions {
    val subscriptionsCheckingTime = SettingDefinition(
        id = "notifications.subscriptions_checking_time",
        title = R.string.subscriptions_checking_time,
        icon = R.drawable.ic_round_notifications_none_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.SubscriptionNotificationInterval,
        desc = R.string.subscriptions_info
    )

    val viewSubscriptions = SettingDefinition(
        id = "notifications.view_subscriptions",
        title = R.string.view_subscriptions,
        icon = R.drawable.ic_round_notifications_24,
        type = SettingType.ACTION,
        page = SettingsPage.NOTIFICATIONS,
        desc = R.string.view_subscriptions_desc
    )

    val importLists = SettingDefinition(
        isAvailable = { Anilist.token != null },
        id = "notifications.import_anilist_lists_to_subscriptions",
        title = R.string.import_anilist_lists_to_subscriptions,
        icon = R.drawable.ic_round_playlist_add_24,
        type = SettingType.ACTION,
        page = SettingsPage.NOTIFICATIONS,
        desc = R.string.import_anilist_lists_to_subscriptions_desc
    )

    val importStatuses = SettingDefinition(
        isAvailable = { Anilist.token != null },
        id = "notifications.import_anilist_statuses_to_subscriptions",
        title = R.string.import_anilist_statuses_to_subscriptions,
        icon = R.drawable.ic_round_playlist_add_24,
        type = SettingType.ACTION,
        page = SettingsPage.NOTIFICATIONS,
        desc = R.string.import_anilist_statuses_to_subscriptions_desc
    )

    val filters = SettingDefinition(
        isAvailable = { Anilist.token != null },
        id = "notifications.anilist_notification_filters",
        title = R.string.anilist_notification_filters,
        icon = R.drawable.ic_round_filter_list_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.AnilistFilteredTypes,
        desc = R.string.anilist_notification_filters_desc
    )

    val anilistChecks = SettingDefinition(
        isAvailable = { Anilist.token != null },
        id = "notifications.settings_anilist_checks",
        title = R.string.settings_anilist_checks,
        icon = R.drawable.ic_round_notifications_none_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.AnilistNotificationInterval,
        desc = R.string.anilist_notifications_checking_time_desc
    )

    val commentNotificationCheckingTime = SettingDefinition(
        isAvailable = { Anilist.token != null && PrefManager.getVal<Int>(PrefName.CommentsEnabled) == 1 },
        id = "notifications.settings_comment_checks",
        title = R.string.settings_comment_checks,
        icon = R.drawable.ic_round_notifications_none_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.CommentNotificationInterval,
        desc = R.string.comment_notification_checking_time_desc
    )

    val checking = SettingDefinition(
        id = "notifications.notification_for_checking_subscriptions",
        title = R.string.notification_for_checking_subscriptions,
        icon = R.drawable.ic_round_smart_button_24,
        type = SettingType.SWITCH,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.SubscriptionCheckingNotifications,
        desc = R.string.notification_for_checking_subscriptions_desc
    )

    val prompt = SettingDefinition(
        isAvailable = { PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled) },
        id = "notifications.subscription_prompt_at_end",
        title = R.string.subscription_prompt_at_end,
        icon = R.drawable.ic_round_smart_button_24,
        type = SettingType.SWITCH,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.SubscriptionPromptAtEnd,
        desc = R.string.subscription_prompt_at_end_desc
    )

    val alarm = SettingDefinition(
        id = "notifications.use_alarm_manager_reliable",
        title = R.string.use_alarm_manager_reliable,
        icon = R.drawable.ic_round_alarm_24,
        type = SettingType.SWITCH,
        page = SettingsPage.NOTIFICATIONS,
        key = PrefName.UseAlarmManager,
        desc = R.string.use_alarm_manager_reliable_desc
    )

    val hideNotificationDot = SettingDefinition(
        id = "ui.hide_notification_dot",
        title = R.string.hide_notification_dot,
        key = PrefName.ShowNotificationRedDot,
        icon = R.drawable.ic_round_notifications_active_24,
        type = SettingType.SWITCH,
        page = SettingsPage.NOTIFICATIONS
    )

    val all = listOf(
        hideNotificationDot,
        viewSubscriptions,
        importLists,
        importStatuses,
        subscriptionsCheckingTime,
        checking,
        prompt,
        filters,
        anilistChecks,
        commentNotificationCheckingTime,
        alarm
    )
}
