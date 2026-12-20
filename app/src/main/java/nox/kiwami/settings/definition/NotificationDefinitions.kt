package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object NotificationDefinitions {
    val subscriptionsCheckingTime = SettingDefinition(
        id = "notifications.subscriptions_checking_time",
        key = PrefName.SubscriptionNotificationInterval,
        title = R.string.subscriptions_checking_time,
        desc = R.string.subscriptions_checking_time,
        icon = R.drawable.ic_round_notifications_none_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NOTIFICATIONS
    )

    val commentNotificationCheckingTime = SettingDefinition(
        id = "notifications.comment_notification_checking_time",
        key = PrefName.CommentNotificationInterval,
        title = R.string.comment_notification_checking_time,
        desc = R.string.comment_notification_checking_time_desc,
        icon = R.drawable.ic_round_notifications_none_24,
        type = SettingType.CHOICE,
        page = SettingsPage.NOTIFICATIONS
    )

    val all = listOf(
        subscriptionsCheckingTime,
        commentNotificationCheckingTime
    )
}
