package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object StreakDefinitions {
    val streakSettings = SettingDefinition(
        id = "streak.streak_settings",
        title = R.string.streak_settings,
        desc = R.string.streak_settings_desc,
        descFirstLineOnly = true,
        icon = R.drawable.ic_streak_fire_24,
        type = SettingType.LINK,
        page = SettingsPage.STREAK
    )

    val streakButtonFire = SettingDefinition(
        id = "streak.streak_button_fire",
        key = PrefName.StreakButtonFire,
        title = R.string.streak_button_fire,
        desc = R.string.streak_settings_desc,
        descFirstLineOnly = true,
        icon = R.drawable.ic_streak_fire_24,
        type = SettingType.SWITCH,
        page = SettingsPage.STREAK
    )

    val streakDebug = SettingDefinition(
        id = "streak.streak_debug",
        key = PrefName.StreakDebug,
        title = R.string.streak_debug,
        desc = R.string.streak_debug_info,
        descFirstLineOnly = true,
        icon = R.drawable.ic_streak_fire_24,
        type = SettingType.SWITCH,
        page = SettingsPage.STREAK,
        advanced = true
    )

    val streakGrace = SettingDefinition(
        id = "streak.streak_grace",
        key = PrefName.StreakGraceDay,
        title = R.string.streak_grace,
        desc = R.string.streak_stages_text,
        descFirstLineOnly = true,
        icon = R.drawable.ic_streak_fire_24,
        type = SettingType.SWITCH,
        page = SettingsPage.STREAK
    )

    val all = listOf(
        streakSettings,
        streakButtonFire,
        streakDebug,
        streakGrace
    )
}
