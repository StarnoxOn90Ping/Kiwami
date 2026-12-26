package nox.kiwami.connections.links

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import nox.kiwami.R

enum class LinkBarSample { InSync, Queued, Doubtful, Failed, NotLinked, SyncOff }

class LinkBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    internal data class Look(
        @StringRes val label: Int,
        val tint: Int,
        val breathMillis: Long = 0,
        val badge: String? = null
    )

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var look = Look(R.string.link_bar_unchecked_title, GREY)
    private var glow = 0f
    private var breathing: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun render(state: LinkUiState) {
        isVisible = state.connected
        if (!state.connected) return
        val next = lookFor(state)
        contentDescription = context.getString(next.label)
        if (next == look && breathing != null) return
        look = next
        breathe()
    }

    fun showSample(sample: LinkBarSample) {
        isVisible = true
        isClickable = false
        isFocusable = false
        look = sampleLook(sample)
        contentDescription = context.getString(look.label)
        breathe()
    }

    private fun breathe() {
        breathing?.cancel()
        breathing = null
        glow = 0f
        invalidate()
        if (look.breathMillis == 0L || !isAttachedToWindow) return
        breathing = ValueAnimator.ofFloat(0.15f, 1f).apply {
            duration = look.breathMillis / 2
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                glow = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        breathe()
    }

    override fun onDetachedFromWindow() {
        breathing?.cancel()
        breathing = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = 6 * density
        val box = RectF(inset, inset, width - inset, height - inset)
        val radius = 16 * density
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 1.5f * density
        paint.color = look.tint
        if (look.breathMillis > 0L) {
            paint.style = Paint.Style.FILL
            paint.color = ColorUtils.setAlphaComponent(look.tint, (25 + 70 * glow).toInt())
            canvas.drawRoundRect(box, radius, radius, paint)
            paint.style = Paint.Style.STROKE
            for (ring in 4 downTo 1) {
                val spread = inset * glow * ring / 4f
                paint.strokeWidth = spread * 2
                paint.color = ColorUtils.setAlphaComponent(look.tint, (20 + 90 * glow / ring).toInt())
                canvas.drawRoundRect(box, radius, radius, paint)
            }
        }
        paint.strokeWidth = 2 * density
        paint.color = look.tint
        canvas.drawRoundRect(box, radius, radius, paint)

        paint.strokeWidth = 2 * density
        canvas.save()
        canvas.rotate(-45f, box.centerX(), box.centerY())
        listOf(-1, 1).forEach { side ->
            val x = box.centerX() + side * 4 * density
            canvas.drawRoundRect(
                x - 6 * density, box.centerY() - 4 * density,
                x + 6 * density, box.centerY() + 4 * density,
                4 * density, 4 * density, paint
            )
        }
        canvas.restore()

        val badge = look.badge ?: return
        val x = box.right - 4 * density
        val y = box.top + 4 * density
        paint.style = Paint.Style.FILL
        canvas.drawCircle(x, y, 8 * density, paint)
        paint.color = Color.BLACK
        paint.textSize = 12 * density
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true
        canvas.drawText(badge, x, y - (paint.ascent() + paint.descent()) / 2, paint)
        paint.isFakeBoldText = false
    }

    private fun sampleLook(sample: LinkBarSample) = when (sample) {
        LinkBarSample.InSync -> Look(R.string.link_bar_in_sync, GREEN, IN_SYNC_MILLIS)
        LinkBarSample.Queued -> Look(R.string.link_bar_sync_queued, BLUE, QUEUED_MILLIS)
        LinkBarSample.Doubtful -> Look(R.string.link_bar_doubtful, AMBER, DOUBTFUL_MILLIS, "?")
        LinkBarSample.Failed -> Look(R.string.link_bar_sync_failed, RED, FAILED_MILLIS, "!")
        LinkBarSample.NotLinked -> Look(R.string.link_bar_mismatch_title, GREY, badge = "+")
        LinkBarSample.SyncOff -> Look(R.string.link_bar_sync_off, DIM)
    }

    companion object {
        internal fun lookFor(state: LinkUiState): Look {
            val link = state.link
            return when {
                link == null && state.failure != null -> Look(R.string.link_status_failed, RED, FAILED_MILLIS, "!")
                link == null -> Look(R.string.link_bar_unchecked_title, GREY, badge = "+")
                link.state == LinkState.Skipped -> Look(R.string.link_bar_skipped_title, DIM)
                link.state == LinkState.Mismatch || link.remoteId == null ->
                    Look(R.string.link_bar_mismatch_title, GREY, badge = "+")

                link.state == LinkState.Doubtful -> Look(R.string.link_bar_doubtful, AMBER, DOUBTFUL_MILLIS, "?")
                state.badge == SyncBadge.Failed -> Look(R.string.link_bar_sync_failed, RED, FAILED_MILLIS, "!")
                !state.syncEnabled || !link.syncEnabled -> Look(R.string.link_bar_sync_off, DIM)
                state.badge == SyncBadge.Waiting || state.badge == SyncBadge.Queued ->
                    Look(R.string.link_bar_sync_queued, BLUE, QUEUED_MILLIS)

                else -> Look(R.string.link_bar_in_sync, GREEN, IN_SYNC_MILLIS)
            }
        }

        private const val IN_SYNC_MILLIS = 3000L
        private const val QUEUED_MILLIS = 1100L
        private const val DOUBTFUL_MILLIS = 2000L
        private const val FAILED_MILLIS = 1600L
        private val GREEN = 0xFF5BCB67.toInt()
        private val BLUE = 0xFF4AA8FF.toInt()
        private val AMBER = 0xFFF2B83D.toInt()
        private val RED = 0xFFFF5C5C.toInt()
        private val GREY = 0xFFAAAAAA.toInt()
        private val DIM = 0xFF666666.toInt()

        fun tintOf(sample: LinkBarSample): Int = when (sample) {
            LinkBarSample.InSync -> GREEN
            LinkBarSample.Queued -> BLUE
            LinkBarSample.Doubtful -> AMBER
            LinkBarSample.Failed -> RED
            LinkBarSample.NotLinked -> GREY
            LinkBarSample.SyncOff -> DIM
        }
    }
}
