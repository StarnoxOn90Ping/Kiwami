package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.settings.definition.SettingDefinition
import nox.kiwami.settings.definition.SettingDefinitions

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
            highlightKey = resolvedTitle,
            isVisible = isAvailable()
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

            var score = 0
            when {
                title == trimmed -> score += 100
                title.startsWith(trimmed) -> score += 75
                title.contains(trimmed) -> score += 50
                desc.contains(trimmed) -> score += 25
                category.contains(trimmed) -> score += 15
                else -> {
                    val queryWords = trimmed.split(" ").filter { it.isNotBlank() }
                    var wordMatches = 0
                    for (word in queryWords) {
                        if (title.contains(word) || desc.contains(word) || category.contains(word)) {
                            wordMatches++
                        }
                    }
                    if (wordMatches > 0) {
                        score += wordMatches * 10
                    }
                }
            }

            if (score > 0) setting to score else null
        }

        return scored.sortedByDescending { it.second }.map { it.first }
    }
}
