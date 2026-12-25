package nox.kiwami.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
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
    private val haloRadius = 36f * density
    private val halo = RadialGradient(0f, 0f, haloRadius,
        ColorUtils.setAlphaComponent(accent, 46), ColorUtils.setAlphaComponent(accent, 0),
        Shader.TileMode.CLAMP)
    private val rim = Path()
    private val rimMeasure = PathMeasure()
    private val progressPath = Path()
    private var progress = 0f
    private var progressTarget = -1
    private var progressMotion: ValueAnimator? = null
    private var frontShade: Shader? = null
    private var rearShade: Shader? = null
    private val front = Path()
    private val back = Path()
    private val weights = FloatArray(3)
    private var lift = 0f
    private val shapes = listOf(
        "M3 9Q3 7 5 7H19Q21 7 21 9V18Q21 20 19 20H5Q3 20 3 18Z",
        "M3 11Q3 10 4 9L11 3Q12 2 13 3L20 9Q21 10 21 11V20Q21 21 20 21H15V15H9V21H4Q3 21 3 20Z",
        "M5 6Q5 4 7 4H19V20H7Q5 20 5 18Z"
    ).map { requireNotNull(PathParser.createPathFromPathData(it)) }
    private val settingsIcons = listOf(R.drawable.ic_settings_anime, R.drawable.ic_settings_manga).map {
        requireNotNull(context.getDrawable(it)).mutate().apply { setBounds(0, 0, 96, 96) }
    }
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
        val radius = min(44f * density, w * 0.11f)
        val right = w.toFloat()
        val top = paddingTop.toFloat()
        rim.rewind()
        rim.moveTo(0f, radius)
        rim.quadTo(0f, 0f, radius, 0f)
        rim.lineTo(right - radius, 0f)
        rim.quadTo(right, 0f, right, radius)
        back.set(rim)
        back.lineTo(right, h.toFloat())
        back.lineTo(0f, h.toFloat())
        back.close()
        rim.offset(0f, top)
        rimMeasure.setPath(rim, false)
        front.set(rim)
        front.lineTo(right, h.toFloat())
        front.lineTo(0f, h.toFloat())
        front.close()
        rearShade = LinearGradient(0f, 0f, 0f, top + radius,
            ColorUtils.blendARGB(rear, ink, 0.08f), base, Shader.TileMode.CLAMP)
        frontShade = LinearGradient(0f, top, 0f, h.toFloat(),
            base, ColorUtils.blendARGB(base, surface, 0.55f), Shader.TileMode.CLAMP)
    }

    fun setDownloadProgress(percent: Int, animate: Boolean = true) {
        val target = percent.coerceIn(-1, 100)
        if (target == progressTarget && animate) return
        progressTarget = target
        progressMotion?.cancel()
        val fraction = target.coerceAtLeast(0) / 100f
        if (!animate || target < 0 || !ValueAnimator.areAnimatorsEnabled()) {
            progress = fraction
            invalidate()
            return
        }
        progressMotion = ValueAnimator.ofFloat(progress, fraction).apply {
            duration = 340L
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun drawProgress(canvas: Canvas) {
        if (progress <= 0f) return
        progressPath.rewind()
        rimMeasure.getSegment(0f, rimMeasure.length * progress, progressPath, true)
        val opacity = 1f - expanded * 0.78f
        for (i in 3 downTo 0) {
            paint.strokeWidth = (1.8f + i * 2.4f) * density
            val alpha = if (i == 0) 255 else 30 / i
            paint.color = ColorUtils.setAlphaComponent(accent, (alpha * opacity).toInt())
            canvas.drawPath(progressPath, paint)
        }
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
        status.translationY = 0f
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
            status.translationY = 6f * density
            status.alpha = 0f
            status.animate().alpha(1f).translationY(0f).scaleX(1.07f).scaleY(1.07f)
                .setDuration(180L).withEndAction {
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
            status.alpha = (expanded * 2f - 1f).coerceIn(0f, 1f)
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
        setDownloadProgress(-1, false)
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
        paint.alpha = 255
        paint.shader = rearShade
        canvas.drawPath(back, paint)
        paint.shader = null
        paint.color = accent
        val half = min(14f * density, width * 0.035f)
        val mid = paddingTop / 2f
        canvas.drawRoundRect(width / 2f - half, mid - 1.5f * density,
            width / 2f + half, mid + 1.5f * density, density * 2f, density * 2f, paint)
        paint.shader = frontShade
        canvas.drawPath(front, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = ColorUtils.setAlphaComponent(ink, 42)
        canvas.drawPath(rim, paint)
        drawProgress(canvas)
        paint.style = Paint.Style.FILL
        canvas.save()
        canvas.clipPath(front)
        canvas.translate(cx, cy)
        val spread = min(3.2f, width / (120f * density))
        canvas.scale(1f + expanded * (spread - 1.45f + 0.45f * glow), 1f)
        paint.alpha = (255f - expanded * (130f - glow * 130f)).toInt()
        paint.shader = halo
        canvas.drawRect(-haloRadius, -haloRadius, haloRadius, haloRadius, paint)
        paint.shader = null
        canvas.restore()
        val fold = (expanded * 2f).coerceIn(0f, 1f)
        val iconOpacity = 1f - fold
        if (iconOpacity == 0f) return
        for (i in 0..2) {
            val active = weights[i]
            val bounce = if (i == current) lift else 0f
            canvas.save()
            val x = slot(i.toFloat())
            val foldedX = x + (width / 2f - x) * fold * 0.75f
            canvas.translate(foldedX, cy - (2f * active + 2f * bounce) * density)
            val scale = density * (26f / 24f) * (1f + 0.07f * active + 0.09f * bounce)
            val size = scale * (1f - 0.45f * fold)
            canvas.scale(size, size)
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
            val tint = ColorUtils.blendARGB(muted, accent, active)
            val opacity = (255 * iconOpacity).toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.8f
            if (i == 1) {
                paint.color = ColorUtils.setAlphaComponent(tint, opacity)
                canvas.drawPath(shape, paint)
            } else {
                val icon = settingsIcons[i / 2]
                icon.setTint(tint)
                icon.alpha = opacity
                canvas.save()
                canvas.scale(0.25f, 0.25f)
                icon.draw(canvas)
                canvas.restore()
                if (i == 2 && active > 0f) {
                    paint.color = ColorUtils.setAlphaComponent(base, (opacity * active).toInt())
                    canvas.drawLine(9f, 8f, 15f, 8f, paint)
                    canvas.drawLine(7f, 16f, 18f, 16f, paint)
                }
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
