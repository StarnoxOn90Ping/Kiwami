package nox.kiwami.settings

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.bumptech.glide.Glide
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toPx

internal class HomeSettingsPreview(context: Context) : LinearLayout(context) {
    private var ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
    private var surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface)
    val primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
    private var tab = 0
    private var offset = 0
    private var tint = primary
    private val covers = listOf(R.drawable.preview_amber_carriage, R.drawable.onb_tile_02,
        R.drawable.preview_amber_manga, R.drawable.onb_tile_04, R.drawable.onb_tile_09)

    fun insertInto(parent: LinearLayout) {
        orientation = VERTICAL
        isSaveFromParentEnabled = false
        clipToOutline = true
        parent.addView(this, 1, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(16.toPx, 0, 16.toPx, 14.toPx)
        })
        render()
    }

    private fun shape(color: Int, radius: Int = 12) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toPx.toFloat()
    }

    private fun line() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun cell(height: Int) = LayoutParams(0, height, 1f).apply {
        marginStart = 4.toPx
        marginEnd = 4.toPx
    }

    private fun label(title: Int) = TextView(context).apply {
        setText(title)
        setTextColor(ink)
        textSize = 13f
        typeface = if (PrefManager.getVal<Boolean>(PrefName.UseSystemFont))
            android.graphics.Typeface.DEFAULT_BOLD else resources.getFont(R.font.poppins_semi_bold)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun art(res: Int) = ImageView(context).apply {
        Glide.with(context).load(res).centerCrop().dontAnimate().into(this)
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = shape(surface)
        clipToOutline = true
    }

    private fun icon(res: Int, title: Int, tint: Int, action: () -> Unit) = ImageView(context).apply {
        setImageResource(res)
        contentDescription = context.getString(title)
        setColorFilter(tint)
        setPadding(10.toPx, 10.toPx, 10.toPx, 10.toPx)
        setOnClickListener { action() }
    }

    private fun select(index: Int) {
        tab = index
        offset = 0
        render(tint)
    }

    fun showPalette(source: Context) {
        ink = MaterialColors.getColor(source, com.google.android.material.R.attr.colorOnSurface, ink)
        surface = MaterialColors.getColor(source, com.google.android.material.R.attr.colorSurface, surface)
        render(MaterialColors.getColor(source, androidx.appcompat.R.attr.colorPrimary, primary))
    }

    fun render(accent: Int = primary) {
        tint = accent
        removeAllViews()
        val base = ColorUtils.blendARGB(surface, ink, 0.08f)
        background = shape(base, 20)
        val enabled = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout)
        val order = PrefManager.getVal<List<Int>>(PrefName.HomeLayoutOrder)
        val labels = resources.getStringArray(R.array.home_layouts)
        val banner = FrameLayout(context)
        banner.addView(art(R.drawable.preview_amber_line), MATCH_PARENT, MATCH_PARENT)
        val controls = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(ColorUtils.setAlphaComponent(surface, 180), base))
            setPadding(10.toPx, 6.toPx, 10.toPx, 0)
        }
        val top = line()
        top.addView(art(R.drawable.kiwami_icon_round), 34.toPx, 34.toPx)
        top.addView(label(R.string.settings_guest).apply { setPaddingRelative(8.toPx, 0, 0, 0) }, cell(WRAP_CONTENT))
        top.addView(icon(R.drawable.ic_round_search_24, R.string.search, ink) { select(3) }, 44.toPx, 44.toPx)
        top.addView(icon(R.drawable.ic_round_notifications_24, R.string.notifications, ink) { select(4) }, 44.toPx, 44.toPx)
        controls.addView(top)
        val lists = line()
        listOf(R.string.anime_list, R.string.manga_list).forEachIndexed { index, name ->
            lists.addView(label(name).apply {
                background = shape(if (tab == index + 1) ColorUtils.blendARGB(surface, accent, 0.22f) else surface)
                gravity = Gravity.CENTER
                minHeight = 44.toPx
                setOnClickListener { select(index + 1) }
            }, cell(WRAP_CONTENT))
        }
        controls.addView(lists, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = 24.toPx })
        banner.addView(controls, MATCH_PARENT, WRAP_CONTENT)
        addView(banner, MATCH_PARENT, WRAP_CONTENT)
        if (enabled.getOrElse(9) { true } && PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)) {
            val resume = line().apply {
                background = shape(surface)
                setPadding(6.toPx, 6.toPx, 6.toPx, 6.toPx)
            }
            val reading = tab == 2
            resume.addView(art(if (reading) R.drawable.preview_amber_manga else R.drawable.preview_amber_line),
                68.toPx, 44.toPx)
            resume.addView(label(R.string.appearance_preview_title).apply {
                append("\n" + context.getString(if (reading) R.string.continue_reading else R.string.continue_watching))
                textSize = 12f
            }, cell(WRAP_CONTENT))
            resume.addView(icon(if (reading) R.drawable.ic_round_menu_book_24 else R.drawable.ic_round_play_arrow_24,
                R.string.preview, accent) { select(if (reading) 1 else 2) }, 44.toPx, 44.toPx)
            addView(resume, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(14.toPx, 10.toPx, 14.toPx, 0)
            })
        }
        val first = order.firstOrNull { it in labels.indices && enabled.getOrNull(it) == true }
        if (first != null || tab != 0) {
            val title = label(when (tab) {
                1 -> R.string.anime_list
                2 -> R.string.manga_list
                3 -> R.string.search
                4 -> R.string.notifications
                else -> R.string.home
            })
            if (tab == 0 && first != null) title.text = labels[first]
            title.setPadding(14.toPx, 10.toPx, 14.toPx, 6.toPx)
            addView(title)
            val posters = line()
            val small = PrefManager.getVal<Boolean>(PrefName.SmallView)
            repeat(if (small) 5 else 4) { i ->
                posters.addView(art(covers[(i + tab + offset) % covers.size]), cell(if (small) 75.toPx else 96.toPx))
            }
            posters.setPadding(10.toPx, 0, 10.toPx, 0)
            posters.setOnClickListener {
                offset = (offset + 1) % covers.size
                render(accent)
            }
            addView(posters)
        }
        val nav = line()
        listOf(R.drawable.ic_settings_anime, R.drawable.ic_round_home_24, R.drawable.ic_settings_manga)
            .forEachIndexed { i, res ->
                val index = listOf(1, 0, 2)[i]
                val title = listOf(R.string.anime, R.string.home, R.string.manga)[i]
                val button = icon(res, title, if (index == tab) accent else ink) { select(index) }
                if (tab == index) button.background = shape(ColorUtils.setAlphaComponent(accent, 40), 24)
                nav.addView(button, cell(44.toPx))
            }
        nav.setPadding(20.toPx, 8.toPx, 20.toPx, 8.toPx)
        addView(nav)
    }
}
