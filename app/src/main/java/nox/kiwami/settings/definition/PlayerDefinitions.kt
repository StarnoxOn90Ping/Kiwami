package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object PlayerDefinitions {
    val defaultSpeed = SettingDefinition(
        id = "player.default_speed",
        key = PrefName.DefaultSpeed,
        title = R.string.default_speed,
        desc = R.string.default_playback_speed,
        descArgs = listOf("1x"),
        icon = R.drawable.ic_round_play_circle_24,
        type = SettingType.CHOICE,
        page = SettingsPage.PLAYER
    )

    val cursedSpeeds = SettingDefinition(
        id = "player.cursed_speeds",
        key = PrefName.CursedSpeeds,
        title = R.string.cursed_speeds,
        desc = R.string.cursed_speeds,
        icon = R.drawable.ic_round_play_circle_24,
        type = SettingType.SWITCH,
        page = SettingsPage.PLAYER
    )

    val all = listOf(
        defaultSpeed,
        cursedSpeeds
    )
}
