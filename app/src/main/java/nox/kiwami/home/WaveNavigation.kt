package nox.kiwami.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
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
import kotlin.math.sin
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
    private val rear = ColorUtils.blendARGB(base, accent, 0.15f)
    private val halo = RadialGradient(0f, 0f, 36f * density,
        ColorUtils.setAlphaComponent(accent, 46), ColorUtils.setAlphaComponent(accent, 0),
        Shader.TileMode.CLAMP)
    private val front = Path()
    private val back = Path()
    private val weights = FloatArray(3)
    private var lift = 0f
    private val shapes = listOf(
        "M5 6H19Q22 6 22 9V17Q22 20 19 20H5Q2 20 2 17V9Q2 6 5 6Z",
        "M3 11Q3 10 4 9L11 3Q12 2 13 3L20 9Q21 10 21 11V20Q21 21 20 21H15V15H9V21H4Q3 21 3 20Z",
        "M12 6Q7 3 2 5V19Q7 17 12 20Q17 17 22 19V5Q17 3 12 6Z"
    ).map { requireNotNull(PathParser.createPathFromPathData(it)) }
    private val detail = requireNotNull(PathParser.createPathFromPathData("M10 10L15 13L10 16Z"))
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val radius = min(30f * density, w * 0.08f)
        val corners = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        back.rewind()
        back.addRoundRect(w * 0.04f, 0f, w * 0.96f, h.toFloat(), corners, Path.Direction.CW)
        front.rewind()
        front.addRoundRect(0f, paddingTop.toFloat(), w.toFloat(), h.toFloat(), corners, Path.Direction.CW)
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
        val initial = weights.copyOf()
        val previous = expanded
        fun render(ms: Float) {
            val t = (ms / 490f).coerceIn(0f, 1f)
            val eased = t * t * t * (10f + t * (-15f + 6f * t))
            position = start + (target - start) * eased
            for (i in weights.indices) {
                val end = if (i == current) 1f else 0f
                weights[i] = initial[i] + (end - initial[i]) * eased
            }
            lift = sin(t * Math.PI).toFloat()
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
        val cy = (paddingTop + height) / 2f
        paint.style = Paint.Style.FILL
        paint.color = rear
        canvas.drawPath(back, paint)
        paint.color = accent
        val half = min(24f * density, width * 0.065f)
        val mid = paddingTop / 2f
        canvas.drawRoundRect(width / 2f - half, mid - 2f * density,
            width / 2f + half, mid + 2f * density, density * 2f, density * 2f, paint)
        paint.color = base
        canvas.drawPath(front, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = ColorUtils.setAlphaComponent(ink, 24)
        canvas.drawPath(front, paint)
        paint.style = Paint.Style.FILL
        canvas.save()
        canvas.clipPath(front)
        canvas.translate(cx, cy)
        canvas.scale(1f + expanded * (1.6f + glow), 1f)
        paint.alpha = 255
        paint.shader = halo
        canvas.drawPaint(paint)
        paint.shader = null
        canvas.restore()
        val iconOpacity = (1f - expanded * 2.4f).coerceIn(0f, 1f)
        if (iconOpacity == 0f) return
        for (i in 0..2) {
            val active = weights[i]
            val bounce = if (i == current) lift else 0f
            canvas.save()
            canvas.translate(slot(i.toFloat()), cy - (2f * active + 2f * bounce) * density)
            val scale = density * (1f + 0.07f * active + 0.09f * bounce)
            canvas.scale(scale, scale)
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
            if (i == 0) {
                canvas.drawLine(8f, 2f, 12f, 6f, paint)
                canvas.drawLine(16f, 2f, 12f, 6f, paint)
                canvas.drawLine(6f, 20f, 5f, 22f, paint)
                canvas.drawLine(18f, 20f, 19f, 22f, paint)
            }
            paint.color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(muted, base, active),
                (255 * iconOpacity).toInt())
            if (i == 0) canvas.drawPath(detail, paint)
            if (i == 2) {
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
