package nox.kiwami.settings.search

import android.content.Context
import android.os.Build
import nox.kiwami.R
import nox.kiwami.settings.SettingsThemeActivity

internal fun MutableList<SearchableSetting>.addThemeSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.oled_theme_variant),
            desc = context.getString(R.string.oled_theme_variant_desc),
            icon = R.drawable.ic_round_brightness_4_24,
            category = context.getString(R.string.theme),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.theme)}",
            targetActivity = SettingsThemeActivity::class.java,
            highlightKey = context.getString(R.string.oled_theme_variant)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.use_system_font),
            desc = context.getString(R.string.use_system_font_desc),
            icon = R.drawable.ic_round_font_size_24,
            category = context.getString(R.string.theme),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.theme)}",
            targetActivity = SettingsThemeActivity::class.java,
            highlightKey = context.getString(R.string.use_system_font)
        )
    )
    if (Build.VERSION.SDK_INT > Build.VERSION_CODES.R) {
        add(
            SearchableSetting(
                title = context.getString(R.string.use_material_you),
                desc = context.getString(R.string.use_material_you_desc),
                icon = R.drawable.ic_round_auto_awesome_24,
                category = context.getString(R.string.theme),
                breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.theme)}",
                targetActivity = SettingsThemeActivity::class.java,
                highlightKey = context.getString(R.string.use_material_you)
            )
        )
        add(
            SearchableSetting(
                title = context.getString(R.string.use_unique_theme_for_each_item),
                desc = context.getString(R.string.use_unique_theme_for_each_item_desc),
                icon = R.drawable.ic_round_image_24,
                category = context.getString(R.string.theme),
                breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.theme)}",
                targetActivity = SettingsThemeActivity::class.java,
                highlightKey = context.getString(R.string.use_unique_theme_for_each_item)
            )
        )
        add(
            SearchableSetting(
                title = context.getString(R.string.use_custom_theme),
                desc = context.getString(R.string.use_custom_theme_desc),
                icon = R.drawable.ic_palette,
                category = context.getString(R.string.theme),
                breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.theme)}",
                targetActivity = SettingsThemeActivity::class.java,
                highlightKey = context.getString(R.string.use_custom_theme)
            )
        )
        add(
            SearchableSetting(
                title = context.getString(R.string.color_picker),
                desc = context.getString(R.string.color_picker_desc),
                icon = R.drawable.ic_round_colorize_24,
                category = context.getString(R.string.theme),
                breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.theme)}",
                targetActivity = SettingsThemeActivity::class.java,
                highlightKey = context.getString(R.string.color_picker)
            )
        )
    }
}
