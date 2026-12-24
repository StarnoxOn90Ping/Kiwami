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

    private fun option(key: PrefName, title: Int, view: Int) = SettingDefinition(
        id = "streak.${key.name}", key = key, title = title,
        type = if (key.data.type == Boolean::class) SettingType.SWITCH else SettingType.SLIDER,
        page = SettingsPage.STREAK, icon = R.drawable.ic_streak_fire_24, focusView = view
    )

    val all = listOf(
        streakSettings,
        option(PrefName.StreakShow, R.string.streak_show, R.id.streakShow),
        option(PrefName.StreakFireAnimated, R.string.streak_animated, R.id.streakAnimated),
        streakButtonFire.copy(focusView = R.id.streakButtonFire),
        option(PrefName.StreakSparks, R.string.streak_sparks, R.id.streakSparks),
        option(PrefName.StreakLines, R.string.streak_lines, R.id.streakLines),
        option(PrefName.StreakHaptics, R.string.streak_haptics, R.id.streakHaptics),
        streakGrace.copy(focusView = R.id.streakGrace),
        option(PrefName.StreakDayStart, R.string.index_day_start, R.id.streakDayStart),
        option(PrefName.StreakThreshold, R.string.index_threshold, R.id.streakThreshold),
        streakDebug.copy(focusView = R.id.streakDebug)
    )
}
