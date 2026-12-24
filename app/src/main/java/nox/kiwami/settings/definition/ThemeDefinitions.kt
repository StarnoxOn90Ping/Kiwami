package nox.kiwami.settings.definition

import android.os.Build
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object ThemeDefinitions {
    val oledThemeVariant = SettingDefinition(
        id = "theme.oled_theme_variant",
        key = PrefName.UseOLED,
        title = R.string.oled_theme_variant,
        desc = R.string.oled_theme_variant_desc,
        icon = R.drawable.ic_round_brightness_4_24,
        type = SettingType.SWITCH,
        page = SettingsPage.THEME
    )

    val useSystemFont = SettingDefinition(
        id = "theme.use_system_font",
        key = PrefName.UseSystemFont,
        title = R.string.use_system_font,
        desc = R.string.use_system_font_desc,
        icon = R.drawable.ic_round_font_size_24,
        type = SettingType.SWITCH,
        page = SettingsPage.THEME
    )

    val useMaterialYou = SettingDefinition(
        id = "theme.use_material_you",
        key = PrefName.UseMaterialYou,
        title = R.string.use_material_you,
        desc = R.string.use_material_you_desc,
        icon = R.drawable.ic_round_auto_awesome_24,
        type = SettingType.SWITCH,
        page = SettingsPage.THEME,
        isAvailable = { Build.VERSION.SDK_INT > Build.VERSION_CODES.R }
    )

    val useUniqueThemeForEachItem = SettingDefinition(
        id = "theme.use_unique_theme_for_each_item",
        key = PrefName.UseSourceTheme,
        title = R.string.use_unique_theme_for_each_item,
        desc = R.string.use_unique_theme_for_each_item_desc,
        icon = R.drawable.ic_round_image_24,
        type = SettingType.SWITCH,
        page = SettingsPage.THEME,
        isAvailable = { Build.VERSION.SDK_INT > Build.VERSION_CODES.R }
    )

    val useCustomTheme = SettingDefinition(
        id = "theme.use_custom_theme",
        key = PrefName.UseCustomTheme,
        title = R.string.use_custom_theme,
        desc = R.string.use_custom_theme_desc,
        icon = R.drawable.ic_palette,
        type = SettingType.SWITCH,
        page = SettingsPage.THEME,
        isAvailable = { Build.VERSION.SDK_INT > Build.VERSION_CODES.R }
    )

    val colorPicker = SettingDefinition(
        id = "theme.color_picker",
        key = PrefName.CustomThemeInt,
        title = R.string.color_picker,
        desc = R.string.color_picker_desc,
        icon = R.drawable.ic_round_colorize_24,
        type = SettingType.ACTION,
        page = SettingsPage.THEME,
        isAvailable = { Build.VERSION.SDK_INT > Build.VERSION_CODES.R }
    )

    val all = listOf(
        SettingDefinition(
            id = "theme.palette", title = R.string.theme, key = PrefName.Theme,
            icon = R.drawable.ic_settings_theme, type = SettingType.CHOICE, page = SettingsPage.THEME,
            focusView = R.id.themeSwitcher
        ),
        SettingDefinition(
            id = "theme.mode", title = R.string.defaults_mode, key = PrefName.DarkMode,
            icon = R.drawable.ic_settings_theme, type = SettingType.CHOICE, page = SettingsPage.THEME,
            focusView = R.id.settingsUiAuto
        ),
        oledThemeVariant,
        useSystemFont,
        useMaterialYou,
        useUniqueThemeForEachItem,
        useCustomTheme,
        colorPicker
    )
}
