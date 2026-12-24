package nox.kiwami.settings.definition

import nox.kiwami.R

object LinkingDefinitions {
    val linkingSettings = SettingDefinition(
        id = "linking.linking_settings",
        title = R.string.linking_settings,
        desc = R.string.linking_settings_desc,
        icon = R.drawable.format_link_24,
        type = SettingType.LINK,
        page = SettingsPage.LINKING,
        category = R.string.settings,
        path = emptyList()
    )

    val linkCenterTitle = SettingDefinition(
        id = "linking.link_center_title",
        title = R.string.link_center_title,
        desc = R.string.link_center_desc,
        icon = R.drawable.format_link_24,
        type = SettingType.LINK,
        page = SettingsPage.LINKING,
        category = R.string.settings
    )

    private fun syncRow(id: String, title: Int, fields: Boolean = false) = SettingDefinition(
        id = "linking.$id", title = title, icon = R.drawable.ic_mal_m,
        type = SettingType.ACTION, page = SettingsPage.LINKING,
        path = if (fields) SettingsPage.LINKING.path + R.string.sync_field_title else SettingsPage.LINKING.path,
        target = if (fields) nox.kiwami.settings.MalSettingsActivity::class.java else SettingsPage.LINKING.activity,
        isAvailable = AccountDefinitions.malSettings.isAvailable
    )

    val all = listOf(
        syncRow("fields", R.string.sync_field_title),
        syncRow("keep_history", R.string.sync_history_keep),
        syncRow("clear_history", R.string.sync_history_clear),
        syncRow("field_status", R.string.sync_field_status, true),
        syncRow("field_progress", R.string.sync_field_progress, true),
        syncRow("field_score", R.string.sync_field_score, true),
        syncRow("field_dates", R.string.sync_field_dates, true),
        syncRow("field_repeat", R.string.sync_field_repeat, true),
        syncRow("field_notes", R.string.sync_field_notes, true),

        linkingSettings,
        linkCenterTitle
    ) + listOf(
        "sync_queue" to R.string.index_sync_queue,
        "link_strictness" to R.string.index_link_strictness,
        "re_check_unsettled_links" to R.string.index_re_check_unsettled_links,
        "check_links_when_opening_a_title" to R.string.index_check_links_when_opening_a_title,
        "show_link_bar" to R.string.index_show_link_bar,
        "sync_on_wi_fi_only" to R.string.index_sync_on_wi_fi_only,
        "sync_now" to R.string.index_sync_now,
        "retry_failed" to R.string.index_retry_failed,
        "clear_queue" to R.string.index_clear_queue,
        "reset_all_links" to R.string.index_reset_all_links
    ).map { (id, title) ->
        SettingDefinition(
            id = "linking.$id", title = title, icon = R.drawable.ic_settings_ui,
            type = SettingType.ACTION, page = SettingsPage.LINKING
        )
    }
}
