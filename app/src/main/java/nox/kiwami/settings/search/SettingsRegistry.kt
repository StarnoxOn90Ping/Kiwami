package nox.kiwami.settings.search

import nox.kiwami.settings.definition.DataDefinitions
import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.definition.SettingDefinition
import nox.kiwami.settings.definition.SettingDefinitions
import nox.kiwami.settings.definition.SettingsPage

object SettingsRegistry {

    fun getAllSettings(context: Context): List<SearchableSetting> =
        SettingDefinitions.all.map { it.toSearchable(context) }

    private fun SettingDefinition.toSearchable(context: Context): SearchableSetting {
        val description = desc?.let {
            val text = if (descArgs.isEmpty()) {
                context.getString(it)
            } else {
                context.getString(it, *descArgs.toTypedArray())
            }
            if (descFirstLineOnly) text.lineSequence().first() else text
        }
        val resolvedTitle = context.getString(title)
        return SearchableSetting(
            title = resolvedTitle,
            desc = description,
            icon = icon,
            category = context.getString(category),
            breadcrumbs = (listOf(R.string.settings) + path).joinToString(" > ") {
                context.getString(it)
            },
            targetActivity = target,
            highlightKey = if (focusView == 0) resolvedTitle else id,
            isVisible = isAvailable(),
            network = page == SettingsPage.NETWORK || id == "addons.network",
            aliases = when (id) {
                "theme.mode" -> listOf(R.string.search_theme_modes)
                "ui.presets" -> listOf(R.string.search_presets_alias)
                "quick_load.storage_limit", "quick_load.storage_used" -> listOf(R.string.quick_load)
                DataDefinitions.clearCache.id -> listOf(R.string.search_storage_alias)
                DataDefinitions.purgeDownloads.id -> listOf(
                    R.string.purge_downloads,
                    R.string.purge_anime_downloads,
                    R.string.purge_manga_downloads,
                    R.string.purge_novel_downloads
                )
                DataDefinitions.changeDownloadDirectory.id -> listOf(R.string.change_download_location)
                DataDefinitions.selective.id -> listOf(R.string.backup_restore)
                else -> when (page) {
                    SettingsPage.ANIME, SettingsPage.PLAYER -> listOf(R.string.anime)
                    SettingsPage.MANGA -> listOf(R.string.manga)
                    else -> emptyList()
                }
            }.map { context.getString(it) }
        )
    }

    fun search(context: Context, query: String): List<SearchableSetting> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return emptyList()

        val all = getAllSettings(context).filter { it.isVisible }

        val scored = all.mapNotNull { setting ->
            val title = setting.title.lowercase()
            val desc = setting.desc?.lowercase() ?: ""
            val category = setting.category.lowercase()

            val path = setting.breadcrumbs.substringAfter(" > ", "").lowercase()
            var score = 0
            when {
                title == trimmed -> score += 100
                setting.aliases.any { it.contains(trimmed, ignoreCase = true) } -> score += 80
                title.startsWith(trimmed) -> score += 75
                title.contains(trimmed) -> score += 50
                desc.contains(trimmed) -> score += 25
                category.contains(trimmed) -> score += 15
                path.contains(trimmed) -> score += 10
                else -> {
                    val queryWords = trimmed.split(" ").filter { it.isNotBlank() }
                    var wordMatches = 0
                    for (word in queryWords) {
                        if (title.contains(word) || desc.contains(word) || category.contains(word) || path.contains(word)) {
                            wordMatches++
                        }
                    }
                    if (wordMatches == queryWords.size) {
                        score += wordMatches * 10
                    }
                }
            }

            if (score > 0) setting to score else null
        }

        return scored.sortedByDescending { it.second }.map { it.first }
    }
}
