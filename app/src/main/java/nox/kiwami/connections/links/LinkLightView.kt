package nox.kiwami.connections.links

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import nox.kiwami.R

class LinkLightView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val tile = RectF()
    private val tileFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x668A8A8A }
    private val tileStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = 0x55FFFFFF
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgeFill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val check = glyph(R.drawable.ic_link_check)
    private val question = glyph(R.drawable.ic_link_question)
    private val alert = glyph(R.drawable.ic_link_alert)
    private val dash = glyph(R.drawable.ic_link_dash)
    private val clock = glyph(R.drawable.ic_round_schedule_24)
    private val pause = glyph(R.drawable.ic_round_pause_24)

    private var light = LightColor.Grey
    private var badge = SyncBadge.None
    private var phase = 0f
    private var animator: ValueAnimator? = null

    init {
        applyColors()
    }

    fun render(state: LinkUiState) {
        light = state.light
        badge = state.badge
        applyColors()
        contentDescription = describe()
        updateAnimation()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val inset = dp(3f)
        tile.set(inset, inset, w - inset, h - inset)
        canvas.drawRoundRect(tile, dp(8f), dp(8f), tileFill)
        canvas.drawRoundRect(tile, dp(8f), dp(8f), tileStroke)

        val cx = w / 2f
        val cy = h / 2f
        val radius = dp(8f)
        val pulsing = isPulsing()
        if (pulsing) {
            halo.alpha = ((1f - phase) * 110f).toInt()
            canvas.drawCircle(cx, cy, radius + dp(5f) * phase, halo)
            dot.alpha = (255f * (1f - 0.4f * phase)).toInt()
        } else {
            dot.alpha = 255
        }
        canvas.drawCircle(cx, cy, radius, dot)
        drawGlyph(canvas, lightGlyph(), cx, cy, dp(11f))

        if (badge != SyncBadge.None) {
            val bx = w - dp(8f)
            val by = h - dp(8f)
            canvas.drawCircle(bx, by, dp(6f), badgeFill)
            drawGlyph(canvas, badgeGlyph(), bx, by, dp(8f))
        }
    }

    private fun drawGlyph(canvas: Canvas, drawable: Drawable, cx: Float, cy: Float, size: Float) {
        val half = (size / 2f).toInt()
        drawable.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
        drawable.draw(canvas)
    }

    private fun applyColors() {
        val color = when (light) {
            LightColor.Green -> 0xFF43A047.toInt()
            LightColor.Yellow -> 0xFFFFB300.toInt()
            LightColor.Red -> 0xFFE53935.toInt()
            LightColor.Grey -> 0xFF9E9E9E.toInt()
            LightColor.Slate -> 0xFF78909C.toInt()
        }
        dot.color = color
        halo.color = color
        val glyphTint = if (light == LightColor.Yellow) 0xFF3B2A00.toInt() else 0xFFFFFFFF.toInt()
        check.setTint(glyphTint)
        question.setTint(glyphTint)
        alert.setTint(0xFFFFFFFF.toInt())
        clock.setTint(0xFFFFFFFF.toInt())
        pause.setTint(0xFFFFFFFF.toInt())
        dash.setTint(glyphTint)
        badgeFill.color = when (badge) {
            SyncBadge.Queued -> 0xFF5C6BC0.toInt()
            SyncBadge.Waiting -> 0xFFFFA000.toInt()
            SyncBadge.Failed -> 0xFFD32F2F.toInt()
            SyncBadge.None -> 0
        }
    }

    private fun lightGlyph(): Drawable = when (light) {
        LightColor.Green -> check
        LightColor.Yellow -> question
        LightColor.Red -> alert
        LightColor.Grey -> dash
        LightColor.Slate -> alert
    }

    private fun badgeGlyph(): Drawable = when (badge) {
        SyncBadge.Queued -> clock
        SyncBadge.Waiting -> pause
        else -> alert
    }

    private fun describe(): String {
        val base = context.getString(
            when (light) {
                LightColor.Green -> R.string.link_light_green
                LightColor.Yellow -> R.string.link_light_yellow
                LightColor.Red -> R.string.link_light_red
                LightColor.Grey -> R.string.link_light_grey
                LightColor.Slate -> R.string.link_light_slate
            }
        )
        val extra = when (badge) {
            SyncBadge.Queued -> R.string.link_badge_queued
            SyncBadge.Waiting -> R.string.link_badge_waiting
            SyncBadge.Failed -> R.string.link_badge_failed
            SyncBadge.None -> return base
        }
        return "$base, ${context.getString(extra)}"
    }

    private fun isPulsing() = light == LightColor.Yellow || light == LightColor.Red

    private fun animationsEnabled(): Boolean = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) > 0f

    private fun updateAnimation() {
        if (isPulsing() && isAttachedToWindow && animationsEnabled()) {
            if (animator?.isRunning == true) return
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1400L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            stopAnimation()
        }
    }

    private fun stopAnimation() {
        animator?.cancel()
        animator = null
        phase = 0f
    }

    private fun glyph(id: Int): Drawable = ContextCompat.getDrawable(context, id)!!.mutate()

    private fun dp(value: Float) = value * density
}
