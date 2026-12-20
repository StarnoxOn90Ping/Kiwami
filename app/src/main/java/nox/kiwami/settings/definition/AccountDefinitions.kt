package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalConfig
import nox.kiwami.settings.AnilistSettingsActivity
import nox.kiwami.settings.MalSettingsActivity
import nox.kiwami.settings.TransferSettingsActivity
import nox.kiwami.settings.saving.PrefName

object AccountDefinitions {
    val discordSettings = SettingDefinition(
        id = "accounts.discord_settings",
        title = R.string.discord_settings,
        desc = R.string.discord_settings_desc,
        icon = R.drawable.ic_discord,
        type = SettingType.LINK,
        page = SettingsPage.ACCOUNTS
    )

    val anilistSettings = SettingDefinition(
        id = "accounts.anilist_settings",
        title = R.string.anilist_settings,
        desc = R.string.alsettings_desc,
        icon = R.drawable.ic_anilist,
        type = SettingType.LINK,
        page = SettingsPage.ACCOUNTS,
        target = AnilistSettingsActivity::class.java,
        isAvailable = { Anilist.token != null }
    )

    val malSettings = SettingDefinition(
        id = "accounts.mal_settings",
        title = R.string.mal_settings,
        desc = R.string.mal_settings_desc,
        icon = R.drawable.ic_mal_m,
        type = SettingType.LINK,
        page = SettingsPage.ACCOUNTS,
        target = MalSettingsActivity::class.java,
        isAvailable = { MalConfig.isConfigured && MalAuth.isLoggedIn }
    )

    val transferSettings = SettingDefinition(
        id = "accounts.transfer_settings",
        title = R.string.transfer_settings,
        desc = R.string.transfer_settings_desc,
        icon = R.drawable.swap_horizontal_circle_24,
        type = SettingType.LINK,
        page = SettingsPage.ACCOUNTS,
        target = TransferSettingsActivity::class.java,
        isAvailable = { MalConfig.isConfigured && MalAuth.isLoggedIn }
    )

    val commentsButton = SettingDefinition(
        id = "accounts.comments_button",
        title = R.string.comments_button,
        desc = R.string.comments_button_desc,
        icon = R.drawable.ic_round_comment_24,
        type = SettingType.SWITCH,
        page = SettingsPage.ACCOUNTS,
        isAvailable = { (Anilist.token != null) }
    )

    val enableRpc = SettingDefinition(
        id = "discord.enable_rpc",
        key = PrefName.rpcEnabled,
        title = R.string.enable_rpc,
        desc = R.string.enable_rpc_desc,
        icon = R.drawable.interests_24,
        type = SettingType.SWITCH,
        page = SettingsPage.DISCORD
    )

    val discordStatusTitle = SettingDefinition(
        id = "discord.discord_status_title",
        key = PrefName.DiscordStatus,
        title = R.string.discord_status_title,
        icon = R.drawable.discord_status_online,
        type = SettingType.CHOICE,
        page = SettingsPage.DISCORD
    )

    val discordRpcDisplay = SettingDefinition(
        id = "discord.discord_rpc_display",
        title = R.string.discord_rpc_display,
        desc = R.string.discord_rpc_display_desc,
        icon = R.drawable.ic_discord,
        type = SettingType.ACTION,
        page = SettingsPage.DISCORD
    )

    val importTitle = SettingDefinition(
        id = "transfer.import_title",
        title = R.string.import_title,
        desc = R.string.import_desc,
        icon = R.drawable.swap_horizontal_circle_24,
        type = SettingType.LINK,
        page = SettingsPage.TRANSFER,
        isAvailable = { MalConfig.isConfigured && MalAuth.isLoggedIn }
    )

    val historyTitle = SettingDefinition(
        id = "transfer.history_title",
        title = R.string.history_title,
        desc = R.string.history_desc,
        icon = R.drawable.ic_round_history_24,
        type = SettingType.LINK,
        page = SettingsPage.TRANSFER,
        isAvailable = { MalConfig.isConfigured && MalAuth.isLoggedIn }
    )

    val all = listOf(
        discordSettings,
        anilistSettings,
        malSettings,
        transferSettings,
        commentsButton,
        enableRpc,
        discordStatusTitle,
        discordRpcDisplay,
        importTitle,
        historyTitle
    )
}
