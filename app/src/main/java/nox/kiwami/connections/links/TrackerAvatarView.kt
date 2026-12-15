package nox.kiwami.connections.links

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import nox.kiwami.R
import nox.kiwami.databinding.ViewTrackerAvatarBinding

class TrackerAvatarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val binding = ViewTrackerAvatarBinding.inflate(LayoutInflater.from(context), this)
    private val density = resources.displayMetrics.density
    private var animator: ValueAnimator? = null
    private var pulsing = false

    fun bind(label: String, brand: Int, tint: Int, pulse: Boolean) {
        binding.avatarLabel.text = label
        binding.avatarLabel.background = GradientDrawable().apply {
            cornerRadius = 8f * density
            setColor(brand)
        }
        binding.avatarDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(tint)
            setStroke((2f * density).toInt(), ContextCompat.getColor(context, R.color.bg))
        }
        pulsing = pulse
        updatePulse()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updatePulse()
    }

    override fun onDetachedFromWindow() {
        stopPulse()
        super.onDetachedFromWindow()
    }

    private fun updatePulse() {
        if (!pulsing || !isAttachedToWindow || !animationsEnabled()) {
            stopPulse()
            return
        }
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1100L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                val v = it.animatedValue as Float
                binding.avatarDot.alpha = 1f - 0.5f * v
                binding.avatarDot.scaleX = 1f + 0.3f * v
                binding.avatarDot.scaleY = 1f + 0.3f * v
            }
            start()
        }
    }

    private fun stopPulse() {
        animator?.cancel()
        animator = null
        binding.avatarDot.alpha = 1f
        binding.avatarDot.scaleX = 1f
        binding.avatarDot.scaleY = 1f
    }

    private fun animationsEnabled(): Boolean = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) > 0f
}
