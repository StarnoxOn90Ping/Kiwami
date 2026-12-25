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
import android.view.animation.LinearInterpolator
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

class NavDownloadIcon(context: Context, attrs: AttributeSet?) : AppCompatImageView(context, attrs) {
    private val accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
    private val ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
    private val highlight = LinearGradient(0f, 0f, 0f, 10f,
        intArrayOf(accent, ColorUtils.blendARGB(accent, ink, 0.85f), accent),
        null, Shader.TileMode.CLAMP)
    private val shift = Matrix()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = accent
    }
    private val arrow = Path().apply {
        moveTo(12f, 4f)
        lineTo(12f, 20f)
        moveTo(5f, 13f)
        lineTo(12f, 20f)
        lineTo(19f, 13f)
    }
    private val sweep = ValueAnimator.ofFloat(-10f, 24f).apply {
        duration = 1100L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            shift.setTranslate(0f, it.animatedValue as Float)
            highlight.setLocalMatrix(shift)
            invalidate()
        }
    }

    var downloading = false
        set(value) {
            if (field == value) return
            field = value
            if (value && ValueAnimator.areAnimatorsEnabled()) sweep.start() else sweep.cancel()
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        if (!downloading) {
            super.onDraw(canvas)
            return
        }
        canvas.save()
        canvas.scale(width / 24f, height / 24f)
        stroke.shader = if (sweep.isRunning) highlight else null
        canvas.drawPath(arrow, stroke)
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        downloading = false
        super.onDetachedFromWindow()
    }
}
