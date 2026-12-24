package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object QuickLoadDefinitions {
    val quickLoad = SettingDefinition(
        id = "quick_load.quick_load",
        title = R.string.quick_load,
        desc = R.string.quick_load_desc,
        icon = R.drawable.ic_round_auto_awesome_24,
        type = SettingType.SWITCH,
        page = SettingsPage.QUICK_LOAD,
        key = PrefName.SmartCacheEnabled
    )

    val all = listOf(quickLoad) + listOf(
        "storage_used" to R.string.index_storage_used,
        "storage_limit" to R.string.index_storage_limit,
        "media_details" to R.string.index_media_details,
        "images" to R.string.index_images,
        "keep_my_library_images" to R.string.index_keep_my_library_images,
        "pin_images_on_wi_fi_only" to R.string.index_pin_images_on_wi_fi_only,
        "clear_media_details" to R.string.index_clear_media_details,
        "clear_images" to R.string.index_clear_images,
        "clear_all" to R.string.index_clear_all
    ).map { (id, title) ->
        SettingDefinition(
            id = "quick_load.$id", title = title, icon = R.drawable.ic_settings_ui,
            type = SettingType.ACTION, page = SettingsPage.QUICK_LOAD
        )
    }
}
