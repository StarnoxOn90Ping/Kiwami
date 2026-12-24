package nox.kiwami.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import kotlin.math.abs
import kotlin.math.min

class WaveNavigation(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val density = resources.displayMetrics.density
    private val accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
    private val surface = MaterialColors.getColor(this, android.R.attr.colorBackground)
    private val ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
    private val muted = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)
    private val base = ColorUtils.blendARGB(surface, ink, 0.085f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val curve = Path()
    private val fill = Path()
    private val pill = Path()
    private val shapes = listOf(
        "M5 6H19Q21 6 21 8V18Q21 20 19 20H5Q3 20 3 18V8Q3 6 5 6Z M8 2L12 6 16 2",
        "M3 10L12 3 21 10V20H15V14H9V20H3Z",
        "M12 6Q7 3 2 5V19Q7 17 12 20Q17 17 22 19V5Q17 3 12 6Z M12 6V20"
    ).map { requireNotNull(PathParser.createPathFromPathData(it)) }
    private val detail = requireNotNull(PathParser.createPathFromPathData("M3 11H21"))
    private val glint = LinearGradient(-7f, 0f, 7f, 5f,
        intArrayOf(ColorUtils.setAlphaComponent(ink, 0), ColorUtils.blendARGB(ink, surface, 0.05f),
            ColorUtils.setAlphaComponent(ink, 0)), null, Shader.TileMode.CLAMP)
    private val matrix = Matrix()
    private lateinit var tabs: LinearLayout
    private lateinit var status: TextView
    private var current = 1
    private var position = 1f
    private var expanded = 0f
    private var shine = 1f
    private var glow = 0f
    private var offline = false
    private var swiping = false
    private var motion: ValueAnimator? = null
    private var breathing: ValueAnimator? = null
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    var onTabSelected: ((Int) -> Unit)? = null

    override fun onFinishInflate() {
        super.onFinishInflate()
        setWillNotDraw(false)
        tabs = findViewById(R.id.wave_tabs)
        status = findViewById(R.id.offline_pill)
        listOf(R.string.anime, R.string.home, R.string.manga).forEachIndexed { index, title ->
            val target = View(context).apply {
                contentDescription = context.getString(title)
                isFocusable = true
                setOnClickListener { selectTabAt(index) }
            }
            tabs.addView(target, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val limit = min(MeasureSpec.getSize(widthMeasureSpec), (440 * density).toInt())
        super.onMeasure(MeasureSpec.makeMeasureSpec(limit, MeasureSpec.EXACTLY), heightMeasureSpec)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pill.rewind()
        pill.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), h / 2f, h / 2f, Path.Direction.CW)
    }

    fun initialize(index: Int, disconnected: Boolean) {
        current = index.coerceIn(0, 2)
        position = current.toFloat()
        updateSelection()
        setConnection(disconnected, false)
        visibility = VISIBLE
    }

    private fun updateSelection() {
        repeat(3) { tabs.getChildAt(it).isSelected = it == current }
    }

    fun selectTabAt(index: Int) {
        if (index !in 0..2 || offline) return
        val changed = current != index
        current = index
        updateSelection()
        moveTo(current.toFloat(), 0f, true)
        if (changed) onTabSelected?.invoke(current)
    }

    fun setConnection(disconnected: Boolean, animate: Boolean = true) {
        offline = disconnected
        tabs.visibility = if (offline) GONE else VISIBLE
        status.animate().cancel()
        status.scaleX = 1f
        status.scaleY = 1f
        status.isEnabled = offline
        if (offline) {
            status.visibility = VISIBLE
            status.alpha = if (animate) 0f else 1f
            status.contentDescription = context.getString(R.string.wave_retry)
            status.setText(R.string.offline_title)
            status.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_wifi_off_24, 0, 0, 0)
            status.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(accent)
        }
        updateGlow()
        moveTo(if (offline) 1f else current.toFloat(), if (offline) 1f else 0f, animate)
    }

    fun showRecovery() {
        status.isEnabled = false
        status.contentDescription = null
        status.setText(R.string.wave_online)
        status.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_source_check_24, 0, 0, 0)
        if (ValueAnimator.areAnimatorsEnabled()) {
            status.animate().scaleX(1.07f).scaleY(1.07f).setDuration(165L).withEndAction {
                status.animate().scaleX(1f).scaleY(1f).setDuration(240L).start()
            }.start()
        }
    }

    private fun moveTo(target: Float, open: Float, animate: Boolean) {
        motion?.cancel()
        val start = position
        val previous = expanded
        fun render(ms: Float) {
            val t = (ms / 490f).coerceIn(0f, 1f)
            val eased = t * t * t * (10f + t * (-15f + 6f * t))
            position = start + (target - start) * eased
            expanded = previous + (open - previous) * eased
            shine = ((ms - 295f) / 600f).coerceIn(0f, 1f)
            status.alpha = (expanded * 2.5f - 1.5f).coerceIn(0f, 1f)
            if (!offline && t == 1f) status.visibility = GONE
            invalidate()
        }
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            render(900f)
            return
        }
        val length = if (offline) 490L else 895L
        motion = ValueAnimator.ofFloat(0f, length.toFloat()).apply {
            duration = length
            interpolator = LinearInterpolator()
            addUpdateListener { render(it.animatedValue as Float) }
            start()
        }
    }

    private fun updateGlow() {
        breathing?.cancel()
        breathing = null
        glow = 0f
        if (!offline || !isAttachedToWindow || windowVisibility != VISIBLE ||
            !ValueAnimator.areAnimatorsEnabled()) return
        breathing = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1450L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                glow = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateGlow()
    }

    override fun onDetachedFromWindow() {
        motion?.cancel()
        breathing?.cancel()
        super.onDetachedFromWindow()
    }

    private fun slot(index: Float): Float {
        val logical = if (layoutDirection == LAYOUT_DIRECTION_RTL) 2f - index else index
        return width * (logical + 1.5f) / 5f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = slot(position)
        val unit = min(density, width / 330f)
        val wide = expanded * width * 0.169f
        val floor = height - 6f * density
        val peak = 5f * density
        val end = min(20f * density, width * 0.055f)
        val left = cx - wide
        val right = cx + wide
        curve.rewind()
        curve.moveTo(end, floor)
        curve.lineTo(left - 55f * unit, floor)
        curve.cubicTo(left - 22f * unit, floor, left - 42f * unit, peak, left, peak)
        curve.lineTo(right, peak)
        curve.cubicTo(right + 42f * unit, peak, right + 22f * unit, floor, right + 55f * unit, floor)
        curve.lineTo(width - end, floor)
        canvas.save()
        canvas.clipPath(pill)
        canvas.drawColor(base)
        fill.set(curve)
        fill.lineTo(width.toFloat(), floor)
        fill.lineTo(width.toFloat(), height.toFloat())
        fill.lineTo(0f, height.toFloat())
        fill.lineTo(0f, floor)
        fill.close()
        paint.style = Paint.Style.FILL
        paint.color = surface
        canvas.drawPath(fill, paint)
        paint.style = Paint.Style.STROKE
        if (expanded > 0f) {
            for (i in 1..4) {
                paint.color = ColorUtils.setAlphaComponent(accent, ((6f + 10f * glow) * expanded).toInt())
                paint.strokeWidth = (1f + 3f * i) * density
                canvas.drawPath(curve, paint)
            }
        }
        paint.color = accent
        paint.strokeWidth = 1.5f * density
        canvas.drawPath(curve, paint)
        paint.style = Paint.Style.FILL
        canvas.restore()
        val iconOpacity = (1f - expanded * 2.4f).coerceIn(0f, 1f)
        if (iconOpacity == 0f) return
        paint.color = ColorUtils.setAlphaComponent(accent, (255 * iconOpacity).toInt())
        canvas.drawCircle(cx, 40f * density, 2f * density, paint)
        for (i in 0..2) {
            val active = (1f - abs(position - i) * 1.45f).coerceIn(0f, 1f)
            canvas.save()
            canvas.translate(slot(i.toFloat()), (28f - 3f * active) * density)
            canvas.scale(density, density)
            canvas.translate(-12f, -12f)
            val shape = shapes[i]
            paint.style = Paint.Style.FILL
            paint.color = ColorUtils.setAlphaComponent(accent, (255 * active * iconOpacity).toInt())
            canvas.drawPath(shape, paint)
            if (i == current && shine > 0f && shine < 1f) {
                matrix.setTranslate(shine * 58f - 17f, 0f)
                glint.setLocalMatrix(matrix)
                paint.shader = glint
                canvas.drawPath(shape, paint)
                paint.shader = null
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.75f
            paint.color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(muted, accent, active),
                (255 * iconOpacity).toInt())
            canvas.drawPath(shape, paint)
            if (i == 0) canvas.drawPath(detail, paint)
            if (i == 2) {
                paint.color = ColorUtils.setAlphaComponent(surface, (255 * active * iconOpacity).toInt())
                canvas.drawLine(12f, 6f, 12f, 20f, paint)
            }
            canvas.restore()
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (offline) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swiping = false
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(event.x - downX)
                swiping = dx > slop && dx > abs(event.y - downY)
                return swiping
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (swiping && event.actionMasked == MotionEvent.ACTION_UP && abs(event.x - downX) > 30f * density) {
            val forward = (event.x < downX) != (layoutDirection == LAYOUT_DIRECTION_RTL)
            selectTabAt(current + if (forward) 1 else -1)
        }
        return true
    }
}
