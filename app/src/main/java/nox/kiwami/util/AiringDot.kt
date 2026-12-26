package nox.kiwami.util

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

internal const val LIVE_GREEN = 0xFF4ADE80.toInt()

class AiringDot @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LIVE_GREEN }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LIVE_GREEN }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73000000 }
    private val pulses = ValueAnimator.areAnimatorsEnabled()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyPosition()
        invalidate()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) invalidate()
    }

    internal var previewPosition: Int? = null
        set(value) {
            field = value
            applyPosition()
        }

    private fun applyPosition() {
        if (isInEditMode) return
        val params = layoutParams as? FrameLayout.LayoutParams ?: return
        val gravity = when (previewPosition ?: PrefManager.getVal<Int>(PrefName.AiringDotPosition)) {
            1 -> Gravity.TOP or Gravity.END
            2 -> Gravity.BOTTOM or Gravity.START
            else -> Gravity.TOP or Gravity.START
        }
        if (params.gravity != gravity) {
            params.gravity = gravity
            layoutParams = params
        }
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = 5f * density
        if (pulses) {
            val t = (SystemClock.uptimeMillis() % PERIOD_MS) / PERIOD_MS.toFloat()
            val eased = 1f - (1f - t) * (1f - t)
            ripplePaint.alpha = (RIPPLE_ALPHA * (1f - eased) * 255f).toInt()
            canvas.drawCircle(cx, cy, radius * (1f + RIPPLE_GROWTH * eased), ripplePaint)
        }
        canvas.drawCircle(cx, cy, radius + 2f * density, edgePaint)
        canvas.drawCircle(cx, cy, radius, corePaint)
        if (pulses && isShown) postInvalidateOnAnimation()
    }

    private companion object {
        const val PERIOD_MS = 1800L
        const val RIPPLE_ALPHA = 0.7f
        const val RIPPLE_GROWTH = 2.2f
    }
}
