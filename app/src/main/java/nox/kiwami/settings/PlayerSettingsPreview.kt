package nox.kiwami.settings

import android.annotation.SuppressLint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.media3.ui.DefaultTimeBar
import nox.kiwami.R
import nox.kiwami.databinding.ActivityPlayerSettingsBinding
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.settings.saving.internal.Location
import nox.kiwami.toPx
import androidx.media3.ui.R as MediaR

@SuppressLint("UnsafeOptInUsageError")
internal class PlayerSettingsPreview(
    private val binding: ActivityPlayerSettingsBinding,
    private val speed: () -> String
) : MediaSettingsPreview(binding.root.context, Location.Player) {
    private val art = ImageView(context)
    private val controls = View.inflate(context, R.layout.exo_player_control_view, null)
    private val caption = TextView(context)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        art.setImageResource(R.drawable.preview_amber_line)
        addView(art, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(controls, LayoutParams(720.toPx, 400.toPx, Gravity.CENTER))
        controls.findViewById<View>(R.id.exo_ep_sel).isVisible = false
        controls.findViewById<TextView>(MediaR.id.exo_position).text = "06:18"
        controls.findViewById<TextView>(MediaR.id.exo_duration).text = "24:00"
        controls.findViewById<DefaultTimeBar>(MediaR.id.exo_progress).apply {
            setDuration(1440000L)
            setPosition(378000L)
        }
        controls.findViewById<View>(R.id.exo_black_screen).alpha = 0.55f
        caption.setText(R.string.sub_text_example)
        caption.maxLines = 1
        caption.gravity = Gravity.CENTER
        addView(caption, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 56.toPx })
    }

    override fun onInterceptTouchEvent(ev: MotionEvent) = true

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        controls.scaleX = w.toFloat() / 720.toPx
        controls.scaleY = h.toFloat() / 400.toPx
    }

    override fun render() {
        art.scaleType = when (PrefManager.getVal<Int>(PrefName.Resize)) {
            1 -> ImageView.ScaleType.CENTER_CROP
            2 -> ImageView.ScaleType.FIT_XY
            else -> ImageView.ScaleType.FIT_CENTER
        }
        controls.findViewById<TextView>(R.id.exo_anime_title).text =
            context.getString(R.string.media_preview_episode, speed())
        controls.findViewById<TextView>(R.id.exo_skip_time).text =
            PrefManager.getVal<Int>(PrefName.SkipTime).toString()
        fun toggle(id: Int, key: PrefName) {
            controls.findViewById<View>(id).isVisible = PrefManager.getVal(key)
        }
        toggle(R.id.exo_pip, PrefName.Pip)
        toggle(R.id.exo_cast, PrefName.Cast)
        toggle(R.id.exo_rotate, PrefName.RotationPlayer)
        toggle(R.id.exo_sub, PrefName.Subtitles)
        val showSeek = !PrefManager.getVal<Boolean>(PrefName.DoubleTap)
        controls.findViewById<View>(R.id.exo_fast_forward_button_cont).isVisible = showSeek
        controls.findViewById<View>(R.id.exo_fast_rewind_button_cont).isVisible = showSeek
        caption.isVisible = PrefManager.getVal(PrefName.Subtitles)
        caption.typeface = binding.subtitleTestText.typeface
        caption.textSize = PrefManager.getVal<Int>(PrefName.FontSize).coerceIn(8, 48) * 0.6f
        caption.setTextColor(PrefManager.getVal<Int>(PrefName.PrimaryColor))
        caption.setBackgroundColor(PrefManager.getVal(PrefName.SubBackground))
        caption.alpha = PrefManager.getVal(PrefName.SubAlpha)
    }
}
