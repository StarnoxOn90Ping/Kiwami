package nox.kiwami.media

import android.view.animation.PathInterpolator
import androidx.core.graphics.ColorUtils
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

class TrackerWheel(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val labels = listOf("All", "AniList", "MAL")
    private val accent = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, Color.WHITE)
    private val idle = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnBackground, Color.WHITE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14 * resources.displayMetrics.scaledDensity
        typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
    }
    private var position = 0f
    private var downX = 0f
    private var downPosition = 0f
    private var glide: ValueAnimator? = null
    var onPick: (Int) -> Unit = {}

    var selected: Int
        get() = Math.floorMod(position.roundToInt(), 3)
        set(value) {
            glide?.cancel()
            position = value.toFloat()
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val slot = width / 3f
        val inset = height / 12f
        paint.color = idle
        paint.alpha = 25
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, paint)
        paint.color = accent
        val stretch = abs(position - position.roundToInt()) * slot * 0.5f
        val squash = stretch / slot * inset * 2
        canvas.drawRoundRect(
            slot - stretch, inset + squash, slot * 2 + stretch, height - inset - squash,
            height / 2f, height / 2f, paint
        )
        val centre = position.roundToInt()
        for (i in centre - 2..centre + 2) {
            val offset = i - position
            val focus = (1f - abs(offset)).coerceIn(0f, 1f)
            paint.color = ColorUtils.blendARGB(idle, Color.BLACK, focus)
            paint.alpha = (150 + 105 * focus).toInt()
            paint.textSize = (13 + 2 * focus) * resources.displayMetrics.scaledDensity
            val baseline = height / 2f - (paint.ascent() + paint.descent()) / 2
            canvas.drawText(labels[Math.floorMod(i, 3)], slot * (1.5f + offset), baseline, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val slot = width / 3f
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                glide?.cancel()
                parent.requestDisallowInterceptTouchEvent(true)
                downX = event.x
                downPosition = position
            }
            MotionEvent.ACTION_MOVE -> position = downPosition - (event.x - downX) / slot
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tapped = if (abs(event.x - downX) < slot / 8) floor(event.x / slot) - 1 else 0f
                val target = (position + tapped).roundToInt().toFloat()
                glide = ValueAnimator.ofFloat(position, target).apply {
                    duration = 420
                    interpolator = PathInterpolator(0.2f, 1.15f, 0.35f, 1f)
                    addUpdateListener {
                        position = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
                onPick(Math.floorMod(target.toInt(), 3))
            }
        }
        invalidate()
        return true
    }
}
