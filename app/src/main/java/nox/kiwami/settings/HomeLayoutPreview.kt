package nox.kiwami.settings

import android.content.Context
import android.text.TextUtils
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.toPx

internal class HomeLayoutPreview(context: Context, private val titles: Array<String>) : LinearLayout(context) {
    private val art = intArrayOf(
        R.drawable.onb_tile_02, R.drawable.onb_tile_03, R.drawable.onb_tile_04,
        R.drawable.onb_tile_05, R.drawable.onb_tile_06, R.drawable.onb_tile_07,
        R.drawable.onb_tile_08, R.drawable.onb_tile_09, R.drawable.onb_tile_10
    )
    private val heading = label(androidx.appcompat.R.attr.colorPrimary)
    private val rows = List(if (resources.configuration.screenHeightDp < 520) 1 else 2) {
        val title = label(com.google.android.material.R.attr.colorOnSurface)
        val rail = LinearLayout(context)
        repeat(4) {
            val image = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                SettingsCardStyle.tile(this, false)
                clipToOutline = true
            }
            rail.addView(image, LayoutParams(0, 36.toPx, 1f).apply { marginEnd = 4.toPx })
        }
        addView(rail)
        title to rail
    }

    init {
        orientation = VERTICAL
        SettingsCardStyle.card(this, true, true)
        setPadding(12.toPx, 4.toPx, 12.toPx, 10.toPx)
    }

    private fun label(attr: Int) = TextView(context).apply {
        setTextColor(MaterialColors.getColor(this, attr))
        textSize = 12f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        this@HomeLayoutPreview.addView(this, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun update(order: List<Int>, fixed: List<Int>, enabled: List<Boolean>, focus: Int?) {
        val sections = order.filter { it !in fixed && enabled[it] }
        val extras = fixed.filter { enabled[it] }.map { titles[it] }
        heading.text = (listOf(context.getString(R.string.appearance_preview_label)) + extras).joinToString(" · ")
        val target = order.takeWhile { it != focus }.count { it !in fixed && enabled[it] }
            .takeIf { focus != null && focus !in fixed } ?: 0
        val start = target.coerceAtMost((sections.size - rows.size).coerceAtLeast(0))
        rows.forEachIndexed { offset, (title, rail) ->
            val position = start + offset
            val section = sections.getOrNull(position)
            title.visibility = if (section != null || (offset == 0 && extras.isEmpty())) VISIBLE else GONE
            rail.visibility = if (section == null) GONE else VISIBLE
            if (section == null) {
                title.setText(R.string.home_empty_title)
            } else {
                title.text = "${position + 1}   ${titles[section]}"
                repeat(rail.childCount) { column ->
                    val image = rail.getChildAt(column) as ImageView
                    image.setImageResource(art[(section + column) % art.size])
                }
            }
        }
    }
}
