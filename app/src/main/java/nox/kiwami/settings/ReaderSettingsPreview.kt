package nox.kiwami.settings

import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Layout
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.databinding.ActivityReaderSettingsBinding
import nox.kiwami.media.novel.novelreader.ExtraNovelReaderPrefs
import nox.kiwami.media.novel.novelreader.novelReaderThemes
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.internal.Location
import nox.kiwami.toPx

internal class ReaderSettingsPreview(
    private val binding: ActivityReaderSettingsBinding,
    initialNovel: Boolean
) : MediaSettingsPreview(binding.root.context, Location.Reader) {
    private val accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
    private val ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
    private val selectedInk = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary)
    private val tabs = LinearLayout(context)
    private val themes = novelReaderThemes()
    private val mangaArt by lazy { context.getDrawable(R.drawable.preview_amber_manga)!! }
    private val carriageArt by lazy { context.getDrawable(R.drawable.preview_amber_carriage)!! }
    var onSectionChanged: (() -> Unit)? = null
    var novels = initialNovel
        private set

    init {
        val container = binding.readerSettingsContainer
        SettingsCardStyle.card(tabs, true, true)
        tabs.setPadding(3.toPx, 3.toPx, 3.toPx, 3.toPx)
        listOf(R.string.manga, R.string.novels).forEachIndexed { index, title ->
            val tab = TextView(context).apply {
                setText(title)
                typeface = resources.getFont(R.font.poppins_bold)
                gravity = Gravity.CENTER
                minHeight = 46.toPx
                setOnClickListener {
                    binding.root.findFocus()?.clearFocus()
                    novels = index == 1
                    render()
                    onSectionChanged?.invoke()
                }
            }
            tabs.addView(tab, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        container.addView(tabs, 1, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(16.toPx, 4.toPx, 16.toPx, 6.toPx)
        })
        dividers(binding.mangaOptions)
        dividers(binding.novelOptions)
        install(container, binding.mediaOptions)
    }

    fun refreshFont() = render()

    override fun render() {
        binding.mangaOptions.isVisible = !novels
        binding.novelOptions.isVisible = novels
        repeat(2) { index ->
            val tab = tabs.getChildAt(index) as TextView
            tab.isSelected = novels == (index == 1)
            tab.setTextColor(if (tab.isSelected) selectedInk else ink)
            tab.background = if (tab.isSelected) GradientDrawable().apply {
                cornerRadius = 18.toPx.toFloat()
                setColor(accent)
            } else null
        }
        val wide = if (novels) {
            CurrentNovelReaderSettings().dualPageMode == CurrentNovelReaderSettings.DualPageModes.Force
        } else {
            val mode = CurrentReaderSettings().dualPageMode
            mode == CurrentReaderSettings.DualPageModes.Force ||
                (mode == CurrentReaderSettings.DualPageModes.Automatic &&
                    resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        }
        val pageWidth = minOf(224.toPx, (resources.displayMetrics.widthPixels - 32.toPx)
            .coerceAtLeast(1) / if (wide) 2 else 1)
        val params = layoutParams as LinearLayout.LayoutParams
        params.gravity = Gravity.CENTER_HORIZONTAL
        params.width = pageWidth * if (wide) 2 else 1
        params.height = pageWidth * 3 / 2
        layoutParams = params
        removeAllViews()
        if (novels) novel(CurrentNovelReaderSettings()) else manga(CurrentReaderSettings())
    }

    private fun counter(label: Int, color: Int) = TextView(context).apply {
        setText(label)
        setTextColor(color)
        gravity = Gravity.CENTER
        textSize = 12f
        typeface = resources.getFont(R.font.poppins_bold)
        setPadding(8.toPx, 2.toPx, 8.toPx, 2.toPx)
    }

    private fun manga(settings: CurrentReaderSettings) {
        val dual = when (settings.dualPageMode) {
            CurrentReaderSettings.DualPageModes.No -> false
            CurrentReaderSettings.DualPageModes.Automatic ->
                resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            CurrentReaderSettings.DualPageModes.Force -> true
        }
        val direction = settings.direction
        val vertical = direction == CurrentReaderSettings.Directions.TOP_TO_BOTTOM ||
            direction == CurrentReaderSettings.Directions.BOTTOM_TO_TOP
        val scroll = vertical && settings.layout != CurrentReaderSettings.Layouts.PAGED
        val strip = LinearLayout(context).apply {
            layoutDirection = if (direction == CurrentReaderSettings.Directions.RIGHT_TO_LEFT)
                LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
        }
        repeat(if (dual) 2 else 1) { index ->
            val page = ImageView(context).apply {
                setImageDrawable(if (index == 0) mangaArt else carriageArt)
                adjustViewBounds = true
                scaleType = if (scroll) ImageView.ScaleType.FIT_START else ImageView.ScaleType.FIT_CENTER
                if (settings.cropBorders) {
                    scaleX = 1.02f
                    scaleY = 1.02f
                }
                if (settings.padding) setPadding(4.toPx, 4.toPx, 4.toPx, 4.toPx)
            }
            strip.addView(page, LinearLayout.LayoutParams(0, if (scroll) WRAP_CONTENT else MATCH_PARENT, 1f))
        }
        if (scroll) {
            val viewport = NestedScrollView(context).apply {
                isVerticalScrollBarEnabled = !settings.hideScrollBar
                addView(strip, MATCH_PARENT, WRAP_CONTENT)
            }
            addView(viewport, MATCH_PARENT, MATCH_PARENT)
            viewport.post {
                val bottom = (strip.height - viewport.height).coerceAtLeast(0)
                viewport.scrollTo(0, if (direction == CurrentReaderSettings.Directions.BOTTOM_TO_TOP)
                    bottom else if (settings.layout == CurrentReaderSettings.Layouts.CONTINUOUS) bottom / 4 else 0)
            }
        } else addView(strip, MATCH_PARENT, MATCH_PARENT)
        if (!settings.hidePageNumbers) {
            val number = counter(if (dual) R.string.preview_manga_pair else R.string.preview_manga_page,
                context.getColor(R.color.bg_white))
            number.background = GradientDrawable().apply {
                cornerRadius = 12.toPx.toFloat()
                setColor(context.getColor(R.color.bg_black_50))
            }
            addView(number, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = 5.toPx })
        }
    }

    private fun novel(settings: CurrentNovelReaderSettings) {
        val theme = themes.firstOrNull { it.name.equals(settings.currentThemeName, true) } ?: themes.first()
        val textInk = when {
            settings.useOledTheme -> themes.first().darkFg
            settings.useDarkTheme -> theme.darkFg
            else -> theme.lightFg
        }
        val paperColor = when {
            settings.useOledTheme -> context.getColor(R.color.bg_black)
            settings.useDarkTheme -> theme.darkBg
            else -> theme.lightBg
        }
        val paper = LinearLayout(context).apply {
            setBackgroundColor(paperColor)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val columns = if (settings.dualPageMode == CurrentReaderSettings.DualPageModes.Force) 2 else 1
        val passage = context.getString(R.string.preview_novel_passage)
        val scrolled = settings.layout == CurrentNovelReaderSettings.Layouts.SCROLLED
        val margin = when {
            settings.margin in 0.001f..0.4f -> settings.margin / 0.06f
            settings.margin > 0.4f -> settings.margin
            else -> 1f
        }.coerceIn(0.2f, 4f)
        val inset = (16.toPx * margin).toInt()
        repeat(columns) { column ->
            val page = TextView(context).apply {
                text = if (columns == 1) passage else passage.split("\n\n").getOrNull(column).orEmpty()
                setTextColor(textInk)
                textSize = 16f * (PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_FONT_SIZE_PX, 100) / 100f)
                    .coerceIn(0.5f, 3f)
                val face = when (PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_FONT_FAMILY, "Default")) {
                    "Poppins" -> resources.getFont(R.font.poppins)
                    "Sans-Serif" -> Typeface.SANS_SERIF
                    "Monospace" -> Typeface.MONOSPACE
                    "Cursive" -> Typeface.create("cursive", Typeface.NORMAL)
                    else -> Typeface.SERIF
                }
                typeface = Typeface.create(face, if (PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_BOLD_FONT, false))
                    Typeface.BOLD else Typeface.NORMAL)
                setLineSpacing(0f, settings.lineHeight.coerceIn(0.5f, 4f))
                letterSpacing = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_LETTER_SPACING, 0f)
                val align = PrefManager.getCustomVal(ExtraNovelReaderPrefs.PREF_TEXT_ALIGN, 0)
                if (align == 2) gravity = Gravity.CENTER_HORIZONTAL
                if (align == 3 || (align == 0 && settings.justify)) justificationMode = Layout.JUSTIFICATION_MODE_INTER_WORD
                setPadding(inset / columns, 12.toPx, inset / columns, 4.toPx)
            }
            paper.addView(page, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val viewport = if (scrolled) NestedScrollView(context).apply {
            isFillViewport = true
            addView(paper, MATCH_PARENT, WRAP_CONTENT)
        } else paper
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paperColor)
            addView(viewport, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(counter(if (scrolled) R.string.preview_novel_scroll else R.string.preview_novel_progress, textInk))
            addView(android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                progress = 20
                progressTintList = android.content.res.ColorStateList.valueOf(accent)
            }, LinearLayout.LayoutParams(MATCH_PARENT, 12.toPx).apply {
                setMargins(24.toPx, 0, 24.toPx, 8.toPx)
            })
        }
        addView(content, MATCH_PARENT, MATCH_PARENT)
    }
}
