package nox.kiwami.settings.definition

import android.content.Context
import nox.kiwami.databinding.ItemSettingsBinding
import nox.kiwami.databinding.ItemSettingsSwitchBinding
import nox.kiwami.settings.Settings
import nox.kiwami.settings.saving.PrefManager

class RowHandlers {
    internal val switches = HashMap<String, (Boolean) -> Unit>()
    internal val clicks = HashMap<String, (ItemSettingsBinding) -> Unit>()
    internal val descriptions = HashMap<String, () -> String>()
    internal val switchViews = HashMap<String, (ItemSettingsSwitchBinding) -> Unit>()

    fun onSwitch(definition: SettingDefinition, block: (Boolean) -> Unit) {
        switches[definition.id] = block
    }

    fun onClick(definition: SettingDefinition, block: (ItemSettingsBinding) -> Unit) {
        clicks[definition.id] = block
    }

    fun description(definition: SettingDefinition, block: () -> String) {
        descriptions[definition.id] = block
    }

    fun attachToSwitch(definition: SettingDefinition, block: (ItemSettingsSwitchBinding) -> Unit) {
        switchViews[definition.id] = block
    }
}

object SettingRows {

    fun build(
        context: Context,
        page: SettingsPage,
        configure: RowHandlers.() -> Unit = {}
    ): ArrayList<Settings> {
        val handlers = RowHandlers().apply(configure)
        val rows = ArrayList<Settings>()
        SettingDefinitions.forPage(page).forEach { definition ->
            toRow(context, definition, handlers)?.let { rows.add(it) }
        }
        return rows
    }

    private fun toRow(
        context: Context,
        definition: SettingDefinition,
        handlers: RowHandlers
    ): Settings? {
        val name = context.getString(definition.title)
        val desc = handlers.descriptions[definition.id]?.invoke()
            ?: definition.desc?.let {
                if (definition.descArgs.isEmpty()) {
                    context.getString(it)
                } else {
                    context.getString(it, *definition.descArgs.toTypedArray())
                }
            }
            ?: ""

        if (definition.type == SettingType.SWITCH) {
            val key = definition.key ?: return null
            if (key.data.type != Boolean::class) return null
            return Settings(
                type = 2,
                name = name,
                desc = desc,
                icon = definition.icon,
                isChecked = PrefManager.getVal(key),
                switch = { isChecked, _ ->
                    PrefManager.setVal(key, isChecked)
                    handlers.switches[definition.id]?.invoke(isChecked)
                },
                attachToSwitch = handlers.switchViews[definition.id],
                isVisible = definition.isAvailable()
            )
        }

        val onClick = handlers.clicks[definition.id] ?: return null
        return Settings(
            type = 1,
            name = name,
            desc = desc,
            icon = definition.icon,
            onClick = onClick,
            isActivity = definition.type == SettingType.LINK,
            isVisible = definition.isAvailable()
        )
    }
}
