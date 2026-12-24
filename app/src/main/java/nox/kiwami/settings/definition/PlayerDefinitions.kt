package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object PlayerDefinitions {
    private fun control(
        key: PrefName,
        title: Int,
        view: Int,
        type: SettingType
    ): SettingDefinition {
        val page = SettingsPage.PLAYER
        return SettingDefinition(
            id = "player." + key.name.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase(),
            key = key,
            title = title,
            icon = R.drawable.ic_round_video_settings_24,
            type = type,
            page = page,
            focusView = view,
            isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
        )
    }

    val all = listOf(
        control(PrefName.DefaultSpeed, R.string.media_playback_speed, R.id.playerSettingsSpeed, SettingType.CHOICE),
        control(PrefName.CursedSpeeds, R.string.cursed_speeds, R.id.playerSettingsCursedSpeeds, SettingType.SWITCH),
        control(PrefName.TimeStampsEnabled, R.string.always_load_time_stamps, R.id.playerSettingsTimeStamps, SettingType.SWITCH),
        control(PrefName.UseProxyForTimeStamps, R.string.timestamp_proxy, R.id.playerSettingsTimeStampsProxy, SettingType.SWITCH),
        control(PrefName.ShowTimeStampButton, R.string.show_skip_time_stamp_button, R.id.playerSettingsShowTimeStamp, SettingType.SWITCH),
        control(PrefName.AutoHideTimeStamps, R.string.auto_hide_time_stamps, R.id.playerSettingsTimeStampsAutoHide, SettingType.SWITCH),
        control(PrefName.AutoSkipOPED, R.string.auto_skip_op_ed, R.id.playerSettingsAutoSkipOpEd, SettingType.SWITCH),
        control(PrefName.AutoSkipRecap, R.string.auto_skip_recap, R.id.playerSettingsAutoSkipRecap, SettingType.SWITCH),
        control(PrefName.AutoPlay, R.string.auto_play_next_episode, R.id.playerSettingsAutoPlay, SettingType.SWITCH),
        control(PrefName.AutoSkipFiller, R.string.auto_skip_fillers, R.id.playerSettingsAutoSkip, SettingType.SWITCH),
        control(PrefName.AskIndividualPlayer, R.string.ask_update_progress_anime, R.id.playerSettingsAskUpdateProgress, SettingType.SWITCH),
        control(PrefName.ChapterZeroPlayer, R.string.ask_update_progress_chapter_zero, R.id.playerSettingsAskChapterZero, SettingType.SWITCH),
        control(PrefName.UpdateForHPlayer, R.string.ask_update_progress_hentai, R.id.playerSettingsAskUpdateHentai, SettingType.SWITCH),
        control(PrefName.WatchPercentage, R.string.watch_complete_percentage, R.id.playerSettingsCompletePercentage, SettingType.SLIDER),
        control(PrefName.AlwaysContinue, R.string.always_continue, R.id.playerSettingsAlwaysContinue, SettingType.SWITCH),
        control(PrefName.FocusPause, R.string.pause_video_focus, R.id.playerSettingsPauseVideo, SettingType.SWITCH),
        control(PrefName.Gestures, R.string.gestures, R.id.playerSettingsVerticalGestures, SettingType.SWITCH),
        control(PrefName.DoubleTap, R.string.double_tap, R.id.playerSettingsDoubleTap, SettingType.SWITCH),
        control(PrefName.FastForward, R.string.fast_forward, R.id.playerSettingsFastForward, SettingType.SWITCH),
        control(PrefName.SeekTime, R.string.seek_time, R.id.playerSettingsSeekTime, SettingType.SLIDER),
        control(PrefName.SkipTime, R.string.skip_time, R.id.exo_skip_time, SettingType.CHOICE),
        control(PrefName.Pip, R.string.picture_in_picture, R.id.playerSettingsPiP, SettingType.SWITCH),
        control(PrefName.Cast, R.string.show_cast_button, R.id.playerSettingsCast, SettingType.SWITCH),
        control(PrefName.RotationPlayer, R.string.show_rotate_button, R.id.playerSettingsRotate, SettingType.SWITCH),
        control(PrefName.DefaultLandscapePlayer, R.string.default_landscape_player, R.id.playerSettingsDefaultLandscape, SettingType.SWITCH),
        control(PrefName.UseInternalCast, R.string.try_internal_cast_experimental, R.id.playerSettingsInternalCast, SettingType.SWITCH),
        control(PrefName.UseAdditionalCodec, R.string.use_additional_codec, R.id.playerSettingsAdditionalCodec, SettingType.SWITCH),
        control(PrefName.Resize, R.string.resize_mode_button, R.id.playerResizeMode, SettingType.CHOICE),
        control(PrefName.OnlineSubtitlesEnabled, R.string.media_online_subs, R.id.playerSettingsOnlineSubtitles, SettingType.SWITCH),
        control(PrefName.OnlineSubtitleProviders, R.string.media_sub_providers, R.id.playerSettingsOnlineProviders, SettingType.CHOICE),
        control(PrefName.OnlineSubtitleLanguages, R.string.media_sub_languages, R.id.playerSettingsOnlineLanguages, SettingType.CHOICE),
        control(PrefName.Subtitles, R.string.subtitle_toggle, R.id.subSwitch, SettingType.SWITCH),
        control(PrefName.TextviewSubtitles, R.string.textview_sub, R.id.subTextSwitch, SettingType.SWITCH),
        control(PrefName.SubLanguage, R.string.media_sub_language, R.id.videoSubLanguage, SettingType.CHOICE),
        control(PrefName.PrimaryColor, R.string.primary_sub_color_select, R.id.videoSubColorPrimary, SettingType.CHOICE),
        control(PrefName.SecondaryColor, R.string.secondary_sub_color_select, R.id.videoSubColorSecondary, SettingType.CHOICE),
        control(PrefName.Outline, R.string.secondary_sub_outline_type_select, R.id.videoSubOutline, SettingType.CHOICE),
        control(PrefName.SubBackground, R.string.sub_background_color_select, R.id.videoSubColorBackground, SettingType.CHOICE),
        control(PrefName.SubWindow, R.string.sub_window_color_select, R.id.videoSubColorWindow, SettingType.CHOICE),
        control(PrefName.SubAlpha, R.string.sub_alpha, R.id.videoSubAlpha, SettingType.SLIDER),
        control(PrefName.SubStroke, R.string.textview_sub_stroke, R.id.videoSubStroke, SettingType.SLIDER),
        control(PrefName.SubBottomMargin, R.string.textview_sub_bottom_margin, R.id.videoSubBottomMargin, SettingType.SLIDER),
        control(PrefName.Font, R.string.sub_font_select, R.id.videoSubFont, SettingType.CHOICE),
        control(PrefName.FontSize, R.string.subtitle_font_size, R.id.subtitleFontSize, SettingType.CHOICE)
    )
}
