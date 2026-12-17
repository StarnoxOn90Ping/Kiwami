package nox.kiwami.media

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import androidx.core.animation.doOnEnd
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.EditText

object EditorMotion {

    @SuppressLint("ClickableViewAccessibility")
    fun bounce(view: View) {
        if (view is TrackerWheel || view is EditText) return
        if (view.hasOnClickListeners()) {
            view.setOnTouchListener { target, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> target.animate().scaleX(0.94f).scaleY(0.94f)
                        .setStartDelay(0).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> target.animate().scaleX(1f).scaleY(1f)
                        .setStartDelay(0).setDuration(320).setInterpolator(spring).start()
                }
                false
            }
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) bounce(view.getChildAt(i))
    }

    private val spring = PathInterpolator(0.2f, 1.25f, 0.35f, 1f)
    private val smooth = PathInterpolator(0.16f, 1f, 0.3f, 1f)

    fun roll(view: View, direction: Int, change: () -> Unit) {
        val parent = view.parent as? ViewGroup
        val distance = 26 * view.resources.displayMetrics.density
        if (parent != null && view.width > 0 && view.height > 0) {
            val snapshot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(snapshot))
            val ghost = BitmapDrawable(view.resources, snapshot)
            val left = view.left
            val top = view.top
            ghost.setBounds(left, top, left + view.width, top + view.height)
            parent.overlay.add(ghost)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 260
                interpolator = smooth
                addUpdateListener {
                    val progress = it.animatedValue as Float
                    val shift = (-direction * distance * progress).toInt()
                    ghost.setBounds(left, top + shift, left + snapshot.width, top + shift + snapshot.height)
                    ghost.alpha = (255 * (1f - progress)).toInt().coerceIn(0, 255)
                    parent.invalidate()
                }
                doOnEnd { parent.overlay.remove(ghost) }
                start()
            }
        }
        change()
        view.animate().cancel()
        view.translationY = direction * distance
        view.alpha = 0f
        view.scaleX = 0.6f
        view.scaleY = 0.6f
        view.animate().translationY(0f).alpha(1f).scaleX(1f).scaleY(1f)
            .setStartDelay(0).setDuration(380).setInterpolator(spring).start()
    }

    fun enter(group: ViewGroup) {
        val density = group.resources.displayMetrics.density
        var order = 0
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            child.animate().cancel()
            child.alpha = 0f
            child.translationY = 44 * density
            child.scaleX = 0.92f
            child.scaleY = 0.92f
            child.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(60L + order++ * 55L).setDuration(560).setInterpolator(smooth).start()
        }
    }

    fun slide(group: ViewGroup, skip: View, direction: Int) {
        val distance = 48 * group.resources.displayMetrics.density
        var order = 0
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child === skip || child.visibility != View.VISIBLE) continue
            child.animate().cancel()
            child.alpha = 0f
            child.translationY = 0f
            child.scaleX = 1f
            child.scaleY = 1f
            child.translationX = direction * distance
            child.animate().alpha(1f).translationX(0f)
                .setStartDelay(order++ * 28L).setDuration(420).setInterpolator(smooth).start()
        }
    }
}
