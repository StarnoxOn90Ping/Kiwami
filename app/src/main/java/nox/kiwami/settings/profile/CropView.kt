package nox.kiwami.settings.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

class CropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var bitmap: Bitmap? = null
    private val matrix = Matrix()
    private val inverse = Matrix()
    private val values = FloatArray(9)
    private val frame = RectF()
    private val scratch = RectF()
    private val dimPath = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private var aspect = 1f
    private var circle = false
    private var minScale = 1f
    private var lastX = 0f
    private var lastY = 0f
    private val density = resources.displayMetrics.density

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 0, 0, 0) }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 2f * density
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(90, 255, 255, 255)
        strokeWidth = density
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val current = currentScale()
                val target = (current * detector.scaleFactor).coerceIn(minScale, minScale * MAX_ZOOM)
                val factor = target / current
                matrix.postScale(factor, factor, detector.focusX, detector.focusY)
                clamp()
                invalidate()
                return true
            }
        }
    )

    fun setImage(source: Bitmap, aspect: Float, circle: Boolean) {
        bitmap = source
        this.aspect = aspect
        this.circle = circle
        if (width > 0 && height > 0) {
            layoutFrame()
            fit()
        }
    }

    fun crop(): Bitmap? {
        val source = bitmap ?: return null
        matrix.invert(inverse)
        scratch.set(frame)
        inverse.mapRect(scratch)
        val left = scratch.left.roundToInt().coerceIn(0, source.width - 1)
        val top = scratch.top.roundToInt().coerceIn(0, source.height - 1)
        val right = scratch.right.roundToInt().coerceIn(left + 1, source.width)
        val bottom = scratch.bottom.roundToInt().coerceIn(top + 1, source.height)
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (bitmap != null) {
            layoutFrame()
            fit()
        }
    }

    private fun layoutFrame() {
        val margin = 20f * density
        var frameWidth = width - margin * 2
        var frameHeight = frameWidth / aspect
        val maxHeight = height * 0.6f
        if (frameHeight > maxHeight) {
            frameHeight = maxHeight
            frameWidth = frameHeight * aspect
        }
        val left = (width - frameWidth) / 2f
        val top = (height - frameHeight) / 2f
        frame.set(left, top, left + frameWidth, top + frameHeight)
    }

    private fun fit() {
        val source = bitmap ?: return
        minScale = max(frame.width() / source.width, frame.height() / source.height)
        matrix.reset()
        matrix.postScale(minScale, minScale)
        matrix.postTranslate(
            frame.centerX() - source.width * minScale / 2f,
            frame.centerY() - source.height * minScale / 2f
        )
        invalidate()
    }

    private fun currentScale(): Float {
        matrix.getValues(values)
        return values[Matrix.MSCALE_X]
    }

    private fun clamp() {
        val source = bitmap ?: return
        val scale = currentScale()
        if (scale < minScale) {
            val factor = minScale / scale
            matrix.postScale(factor, factor, frame.centerX(), frame.centerY())
        }
        scratch.set(0f, 0f, source.width.toFloat(), source.height.toFloat())
        matrix.mapRect(scratch)
        var dx = 0f
        var dy = 0f
        if (scratch.left > frame.left) dx = frame.left - scratch.left
        else if (scratch.right < frame.right) dx = frame.right - scratch.right
        if (scratch.top > frame.top) dy = frame.top - scratch.top
        else if (scratch.bottom < frame.bottom) dy = frame.bottom - scratch.bottom
        matrix.postTranslate(dx, dy)
    }

    override fun onDraw(canvas: Canvas) {
        val source = bitmap ?: return
        canvas.drawBitmap(source, matrix, bitmapPaint)
        val radius = 18f * density
        dimPath.reset()
        dimPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        if (circle) dimPath.addOval(frame, Path.Direction.CW)
        else dimPath.addRoundRect(frame, radius, radius, Path.Direction.CW)
        canvas.drawPath(dimPath, dimPaint)
        if (circle) {
            canvas.drawOval(frame, linePaint)
        } else {
            canvas.drawRoundRect(frame, radius, radius, linePaint)
            for (i in 1..2) {
                val x = frame.left + frame.width() * i / 3f
                val y = frame.top + frame.height() * i / 3f
                canvas.drawLine(x, frame.top, x, frame.bottom, gridPaint)
                canvas.drawLine(frame.left, y, frame.right, y, gridPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        scaleDetector.onTouchEvent(event)
        val skip = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) event.actionIndex else -1
        var sumX = 0f
        var sumY = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == skip) continue
            sumX += event.getX(i)
            sumY += event.getY(i)
            count++
        }
        if (count == 0) return true
        val x = sumX / count
        val y = sumY / count
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX = x
                lastY = y
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                lastX = x
                lastY = y
            }
            MotionEvent.ACTION_MOVE -> {
                matrix.postTranslate(x - lastX, y - lastY)
                lastX = x
                lastY = y
                clamp()
                invalidate()
            }
        }
        return true
    }

    private companion object {
        const val MAX_ZOOM = 6f
    }
}
