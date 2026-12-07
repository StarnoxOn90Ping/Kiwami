package nox.kiwami.settings.search

import android.content.Context

object SettingsRegistry {

    fun getAllSettings(context: Context): List<SearchableSetting> {
        val list = mutableListOf<SearchableSetting>()

        list.addStreakSettings(context)
        list.addThemeSettings(context)
        list.addCommonSettings(context)
        list.addInterfaceSettings(context)
        list.addAnimeSettings(context)
        list.addPlayerSettings(context)
        list.addReaderSettings(context)
        list.addAddonSettings(context)
        list.addExtensionSettings(context)
        list.addNotificationSettings(context)
        list.addAccountSettings(context)
        list.addAboutSettings(context)

        return list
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
