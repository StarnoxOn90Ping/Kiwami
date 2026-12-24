package nox.kiwami.settings.definition

import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object ReaderDefinitions {
    private fun control(
        key: PrefName,
        title: Int,
        view: Int,
        type: SettingType,
        section: Int? = null
    ): SettingDefinition {
        val page = SettingsPage.READER
        return SettingDefinition(
            id = "reader." + key.name.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase(),
            key = key,
            title = title,
            icon = R.drawable.ic_round_reader_settings,
            type = type,
            page = page,
            focusView = view,
            category = section ?: page.category,
            path = if (section == null) page.path else page.path + section,
            isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
        )
    }

    val all = listOf(
        SettingDefinition(
            id = "reader.novel_font", title = R.string.preset_novel_font, type = SettingType.ACTION,
            page = SettingsPage.READER, icon = R.drawable.ic_round_reader_settings,
            category = R.string.novels, path = SettingsPage.READER.path + R.string.novels,
            focusView = R.id.novelFontChoice, isAvailable = { PrefManager.getVal(PrefName.ExtensionsEnabled) }
        ),
        control(PrefName.ShowSource, R.string.source_info, R.id.readerSettingsSourceName, SettingType.SWITCH, R.string.manga),
        control(PrefName.ShowSystemBars, R.string.show_system_bars, R.id.readerSettingsSystemBars, SettingType.SWITCH),
        control(PrefName.AutoDetectWebtoon, R.string.auto_detect_webtoon, R.id.readerSettingsAutoWebToon, SettingType.SWITCH, R.string.manga),
        control(PrefName.LayoutReader, R.string.media_page_layout, R.id.readerSettingsLayoutText, SettingType.CHOICE, R.string.manga),
        control(PrefName.Direction, R.string.media_reading_direction, R.id.readerSettingsDirectionText, SettingType.CHOICE, R.string.manga),
        control(PrefName.DualPageModeReader, R.string.dual_page, R.id.readerSettingsDualPageText, SettingType.CHOICE, R.string.manga),
        control(PrefName.TrueColors, R.string.true_colors, R.id.readerSettingsTrueColors, SettingType.SWITCH, R.string.manga),
        control(PrefName.CropBorders, R.string.crop_borders, R.id.readerSettingsCropBorders, SettingType.SWITCH, R.string.manga),
        control(PrefName.Rotation, R.string.image_rotation, R.id.readerSettingsImageRotation, SettingType.SWITCH, R.string.manga),
        control(PrefName.HorizontalScrollBar, R.string.horizontal_scroll_bar, R.id.readerSettingsHorizontalScrollBar, SettingType.SWITCH, R.string.manga),
        control(PrefName.Padding, R.string.spaced_pages, R.id.readerSettingsPadding, SettingType.SWITCH, R.string.manga),
        control(PrefName.KeepScreenOn, R.string.keep_screen_on, R.id.readerSettingsKeepScreenOn, SettingType.SWITCH, R.string.manga),
        control(PrefName.HideScrollBar, R.string.hide_scroll_bar, R.id.readerSettingsHideScrollBar, SettingType.SWITCH, R.string.manga),
        control(PrefName.HidePageNumbers, R.string.hide_page_numbers, R.id.readerSettingsHidePageNumbers, SettingType.SWITCH, R.string.manga),
        control(PrefName.OverScrollMode, R.string.over_scroll, R.id.readerSettingsOverscroll, SettingType.SWITCH, R.string.manga),
        control(PrefName.VolumeButtonsReader, R.string.volume_buttons, R.id.readerSettingsVolumeButton, SettingType.SWITCH, R.string.manga),
        control(PrefName.WrapImages, R.string.wrap_images, R.id.readerSettingsWrapImages, SettingType.SWITCH, R.string.manga),
        control(PrefName.LongClickImage, R.string.image_long_clicking, R.id.readerSettingsLongClickImage, SettingType.SWITCH, R.string.manga),
        control(PrefName.LayoutNovel, R.string.media_page_layout, R.id.LNlayoutText, SettingType.CHOICE, R.string.novels),
        control(PrefName.DualPageModeNovel, R.string.dual_page, R.id.LNdualPageText, SettingType.CHOICE, R.string.novels),
        control(PrefName.LineHeight, R.string.novel_line_height, R.id.LNlineHeight, SettingType.CHOICE, R.string.novels),
        control(PrefName.Margin, R.string.novel_margin, R.id.LNmargin, SettingType.CHOICE, R.string.novels),
        control(PrefName.MaxInlineSize, R.string.novel_inline_size, R.id.LNmaxInlineSize, SettingType.CHOICE, R.string.novels),
        control(PrefName.MaxBlockSize, R.string.novel_block_size, R.id.LNmaxBlockSize, SettingType.CHOICE, R.string.novels),
        control(PrefName.UseDarkThemeNovel, R.string.use_dark_theme, R.id.LNuseDarkTheme, SettingType.SWITCH, R.string.novels),
        control(PrefName.UseOledThemeNovel, R.string.use_oled_theme, R.id.LNuseOledTheme, SettingType.SWITCH, R.string.novels),
        control(PrefName.KeepScreenOnNovel, R.string.keep_screen_on, R.id.LNkeepScreenOn, SettingType.SWITCH, R.string.novels),
        control(PrefName.VolumeButtonsNovel, R.string.volume_buttons, R.id.LNvolumeButton, SettingType.SWITCH, R.string.novels),
        control(PrefName.AskIndividualReader, R.string.ask_update_progress_manga, R.id.readerSettingsAskUpdateProgress, SettingType.SWITCH, R.string.manga),
        control(PrefName.ChapterZeroReader, R.string.ask_update_progress_chapter_zero, R.id.readerSettingsAskChapterZero, SettingType.SWITCH, R.string.manga),
        control(PrefName.UpdateForHReader, R.string.ask_update_progress_doujin, R.id.readerSettingsAskUpdateDoujins, SettingType.SWITCH, R.string.manga)
    )
}
