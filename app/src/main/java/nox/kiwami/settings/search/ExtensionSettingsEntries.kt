package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.SettingsAddonActivity
import nox.kiwami.settings.SettingsExtensionsActivity
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

internal fun MutableList<SearchableSetting>.addAddonSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.addons),
            desc = context.getString(R.string.addons_desc),
            icon = R.drawable.ic_extension,
            category = context.getString(R.string.addons),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)}",
            targetActivity = SettingsAddonActivity::class.java,
            highlightKey = context.getString(R.string.addons)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.extensions),
            desc = context.getString(R.string.addons_extensions_desc),
            icon = R.drawable.ic_extension,
            category = context.getString(R.string.addons),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)}",
            targetActivity = SettingsAddonActivity::class.java,
            highlightKey = context.getString(R.string.extensions)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.addons_downloader),
            desc = context.getString(R.string.addons_downloader_desc),
            icon = R.drawable.ic_download_24,
            category = context.getString(R.string.addons),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)}",
            targetActivity = SettingsAddonActivity::class.java,
            highlightKey = context.getString(R.string.addons_downloader)
        )
    )
}

internal fun MutableList<SearchableSetting>.addExtensionSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.anime_add_repository),
            desc = context.getString(R.string.anime_add_repository_desc),
            icon = R.drawable.ic_github,
            category = context.getString(R.string.extensions),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)} > ${context.getString(R.string.extensions)}",
            targetActivity = SettingsExtensionsActivity::class.java,
            isVisible = PrefManager.getVal(PrefName.ExtensionsEnabled),
            highlightKey = context.getString(R.string.anime_add_repository)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.manga_add_repository),
            desc = context.getString(R.string.manga_add_repository_desc),
            icon = R.drawable.ic_github,
            category = context.getString(R.string.extensions),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)} > ${context.getString(R.string.extensions)}",
            targetActivity = SettingsExtensionsActivity::class.java,
            isVisible = PrefManager.getVal(PrefName.ExtensionsEnabled),
            highlightKey = context.getString(R.string.manga_add_repository)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.proxy),
            desc = context.getString(R.string.proxy_desc),
            icon = R.drawable.swap_horizontal_circle_24,
            category = context.getString(R.string.extensions),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)} > ${context.getString(R.string.extensions)}",
            targetActivity = SettingsExtensionsActivity::class.java,
            isVisible = PrefManager.getVal(PrefName.ExtensionsEnabled),
            highlightKey = context.getString(R.string.proxy)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.NSFWExtention),
            desc = context.getString(R.string.NSFWExtention_desc),
            icon = R.drawable.ic_round_nsfw_24,
            category = context.getString(R.string.extensions),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.addons)} > ${context.getString(R.string.extensions)}",
            targetActivity = SettingsExtensionsActivity::class.java,
            isVisible = PrefManager.getVal(PrefName.ExtensionsEnabled),
            highlightKey = context.getString(R.string.NSFWExtention)
        )
    )
}
