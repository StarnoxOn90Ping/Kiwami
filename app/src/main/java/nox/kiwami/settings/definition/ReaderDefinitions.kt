package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object ReaderDefinitions {
    val trueColors = SettingDefinition(
        id = "reader.true_colors",
        key = PrefName.TrueColors,
        title = R.string.true_colors,
        desc = R.string.true_colors,
        icon = R.drawable.ic_palette,
        type = SettingType.SWITCH,
        page = SettingsPage.READER
    )

    val cropBorders = SettingDefinition(
        id = "reader.crop_borders",
        key = PrefName.CropBorders,
        title = R.string.crop_borders,
        desc = R.string.crop_borders,
        icon = R.drawable.ic_round_screen_rotation_alt_24,
        type = SettingType.SWITCH,
        page = SettingsPage.READER
    )

    val all = listOf(
        trueColors,
        cropBorders
    )
}
