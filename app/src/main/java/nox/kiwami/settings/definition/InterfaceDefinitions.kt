package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefName

object InterfaceDefinitions {
    val uiSettings = SettingDefinition(
        id = "ui.ui_settings",
        title = R.string.ui_settings,
        desc = R.string.ui_settings_desc,
        icon = R.drawable.ic_round_auto_awesome_24,
        type = SettingType.LINK,
        page = SettingsPage.UI,
        category = R.string.settings,
        path = emptyList()
    )

    val immersiveMode = SettingDefinition(
        id = "ui.immersive_mode",
        focusView = R.id.uiSettingsImmersive,
        key = PrefName.ImmersiveMode,
        title = R.string.immersive_mode,
        desc = R.string.immersive_mode_info,
        icon = R.drawable.ic_round_fullscreen_24,
        type = SettingType.SWITCH,
        page = SettingsPage.UI
    )

    val homeLayoutShow = SettingDefinition(
        id = "ui.home_layout_show",
        focusView = R.id.uiSettingsHomeLayout,
        key = PrefName.HomeLayout,
        title = R.string.home_layout_show,
        desc = R.string.home_layout_show,
        icon = R.drawable.ic_round_playlist_add_24,
        type = SettingType.ACTION,
        page = SettingsPage.UI
    )

    val continueLayout = SettingDefinition(
        id = "ui.continue_layout",
        focusView = R.id.continue_layout_picker,
        key = PrefName.ContinueStyle,
        title = R.string.home_continue_style,
        desc = R.string.home_continue_style,
        icon = R.drawable.ic_round_art_track_24,
        type = SettingType.ACTION,
        page = SettingsPage.UI
    )

    val smallView = SettingDefinition(
        id = "ui.small_view",
        focusView = R.id.uiSettingsSmallView,
        key = PrefName.SmallView,
        title = R.string.small_view,
        desc = R.string.small_view,
        icon = R.drawable.ic_round_art_track_24,
        type = SettingType.SWITCH,
        page = SettingsPage.UI
    )

    val airingDotPosition = SettingDefinition(
        id = "ui.airing_dot_position",
        focusView = R.id.uiSettingsAiringDot,
        key = PrefName.AiringDotPosition,
        title = R.string.airing_dot_position,
        desc = R.string.airing_dot_position,
        icon = R.drawable.ic_round_tune_24,
        type = SettingType.CHOICE,
        page = SettingsPage.UI
    )

    val episodeNumbersStyle = SettingDefinition(
        id = "ui.episode_numbers_style",
        focusView = R.id.uiSettingsEpisodeNumbers,
        key = PrefName.EpisodeNumbersStyle,
        title = R.string.episode_numbers_style,
        desc = R.string.episode_numbers_style,
        icon = R.drawable.ic_round_view_list_24,
        type = SettingType.CHOICE,
        page = SettingsPage.UI
    )

    val carouselClearlogo = SettingDefinition(
        id = "ui.carousel_clearlogo",
        focusView = R.id.uiSettingsClearLogo,
        key = PrefName.CarouselClearLogo,
        title = R.string.carousel_clearlogo,
        desc = R.string.carousel_clearlogo_desc,
        icon = R.drawable.ic_round_auto_awesome_24,
        type = SettingType.SWITCH,
        page = SettingsPage.UI
    )

    val bannerAnimations = SettingDefinition(
        id = "ui.banner_animations",
        focusView = R.id.uiSettingsBannerAnimation,
        key = PrefName.BannerAnimations,
        title = R.string.banner_animations,
        desc = R.string.banner_animations,
        icon = R.drawable.ic_round_animation_24,
        type = SettingType.SWITCH,
        page = SettingsPage.UI
    )

    val layoutAnimations = SettingDefinition(
        id = "ui.layout_animations",
        focusView = R.id.uiSettingsLayoutAnimation,
        key = PrefName.LayoutAnimations,
        title = R.string.layout_animations,
        desc = R.string.layout_animations,
        icon = R.drawable.ic_round_animation_24,
        type = SettingType.SWITCH,
        page = SettingsPage.UI
    )

    val watchedShimmer = SettingDefinition(
        id = "ui.watched_shimmer",
        focusView = R.id.uiSettingsWatchedShimmer,
        key = PrefName.WatchedShimmer,
        title = R.string.watched_shimmer,
        desc = R.string.watched_shimmer_desc,
        icon = R.drawable.ic_round_animation_24,
        type = SettingType.SWITCH,
        page = SettingsPage.UI
    )

    val startup = SettingDefinition(
        id = "ui.startUpTab",
        title = R.string.startUpTab,
        icon = R.drawable.ic_round_home_24,
        type = SettingType.CHOICE,
        page = SettingsPage.UI,
        focusView = R.id.startupTab,
        key = PrefName.DefaultStartUpTab
    )

    val all = listOf(
        SettingDefinition(
            id = "ui.animation_speed", title = R.string.animation_speed, key = PrefName.AnimationSpeed,
            icon = R.drawable.ic_settings_ui, type = SettingType.SLIDER, page = SettingsPage.UI,
            focusView = R.id.uiSettingsAnimationSpeed
        ),
        SettingDefinition(
            id = "ui.trending", title = R.string.trending_scroller, key = PrefName.TrendingScroller,
            icon = R.drawable.ic_settings_ui, type = SettingType.SWITCH, page = SettingsPage.UI,
            focusView = R.id.uiSettingsTrendingScroller
        ),
        SettingDefinition(
            id = "ui.image_sources", title = R.string.image_sources_enabled,
            key = PrefName.ImageSourcesEnabled, type = SettingType.SWITCH, page = SettingsPage.UI,
            icon = R.drawable.ic_round_image_24, focusView = R.id.imageSourcesEnabled
        ),
        SettingDefinition(
            id = "ui.covers", title = R.string.image_priority_cover, type = SettingType.ACTION,
            icon = R.drawable.ic_round_image_24, page = SettingsPage.UI, focusView = R.id.coverOrder
        ),
        SettingDefinition(
            id = "ui.banners", title = R.string.image_priority_banner, type = SettingType.ACTION,
            icon = R.drawable.ic_round_image_24, page = SettingsPage.UI, focusView = R.id.bannerOrder
        ),
        SettingDefinition(
            id = "ui.presets", title = R.string.settings_presets,
            desc = R.string.preset_description, icon = R.drawable.ic_settings_ui,
            type = SettingType.ACTION, page = SettingsPage.UI
        ),
        startup,
        uiSettings,
        immersiveMode,
        homeLayoutShow,
        continueLayout,
        smallView,
        airingDotPosition,
        episodeNumbersStyle,
        carouselClearlogo,
        bannerAnimations,
        layoutAnimations,
        watchedShimmer
    )
}
