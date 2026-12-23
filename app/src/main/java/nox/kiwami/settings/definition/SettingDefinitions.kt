package nox.kiwami.settings.definition

object SettingDefinitions {

    val all: List<SettingDefinition> by lazy {
        listOf(
            StreakDefinitions.all,
            ThemeDefinitions.all,
            LibraryDefinitions.all,
            PrivacyDefinitions.all,
            CommonDefinitions.all,
            InterfaceDefinitions.all,
            AnimeDefinitions.all,
            PlayerDefinitions.all,
            MangaDefinitions.all,
            ReaderDefinitions.all,
            AddonDefinitions.all,
            ExtensionDefinitions.all,
            NotificationDefinitions.all,
            AccountDefinitions.all,
            LinkingDefinitions.all,
            AboutDefinitions.all,
            DataDefinitions.all,
            QuickLoadDefinitions.all
        ).flatten()
    }

    fun forPage(page: SettingsPage): List<SettingDefinition> = all.filter { it.page == page }

    fun forGroup(group: SettingsGroup): List<SettingDefinition> = all.filter { it.group == group }

    fun find(id: String): SettingDefinition? = all.firstOrNull { it.id == id }
}
