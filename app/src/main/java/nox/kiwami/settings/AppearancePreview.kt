package nox.kiwami.settings

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toPx
import nox.kiwami.util.AiringDot
import nox.kiwami.util.EpisodeNumbers
import nox.kiwami.util.EpisodeNumbersView

internal class AppearancePreview(context: Context) : LinearLayout(context) {
    private val dot = AiringDot(context)
    private val numbers = EpisodeNumbersView(context)
    private val progress = TextView(context)
    private val sample = EpisodeNumbers(6, 9, 12)

    init {
        gravity = Gravity.CENTER_VERTICAL
        SettingsCardStyle.card(this, true, true)
        setPadding(12.toPx, 12.toPx, 12.toPx, 12.toPx)
        val poster = FrameLayout(context).apply {
            SettingsCardStyle.tile(this, false)
            clipToOutline = true
            addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageResource(R.drawable.onb_tile_01)
            }, MATCH_PARENT, MATCH_PARENT)
            addView(dot, 28.toPx, 28.toPx)
        }
        addView(poster, LayoutParams(76.toPx, 106.toPx).apply { marginEnd = 12.toPx })
        val accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
        val ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
        val details = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(TextView(context).apply {
                setText(R.string.appearance_preview_label)
                textSize = 12f
                setTextColor(accent)
            })
            addView(TextView(context).apply {
                setText(R.string.appearance_preview_title)
                textSize = 18f
                setTextColor(ink)
                typeface = if (PrefManager.getVal<Boolean>(PrefName.UseSystemFont)) {
                    Typeface.DEFAULT_BOLD
                } else resources.getFont(R.font.poppins_bold)
            })
            progress.text = context.getString(R.string.appearance_preview_progress, sample.watched ?: 0, sample.total ?: 0)
            progress.setTextColor(ink)
            addView(progress)
            addView(numbers, MATCH_PARENT, WRAP_CONTENT)
        }
        addView(details, LayoutParams(0, WRAP_CONTENT, 1f))
        showStyle(PrefManager.getVal(PrefName.EpisodeNumbersStyle))
    }

    fun showStyle(style: Int) {
        numbers.showStyle(sample, style)
        progress.visibility = if (numbers.visibility == VISIBLE) GONE else VISIBLE
    }

    fun showTheme() {
        numbers.showBar(sample)
        progress.visibility = GONE
    }

    fun showPosition(position: Int) {
        dot.previewPosition = position
    }

    fun insertInto(container: LinearLayout, index: Int) {
        container.addView(this, index, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(16.toPx, 8.toPx, 16.toPx, 12.toPx)
        })
    }
}
