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

    val all = listOf(quickLoad)
}
