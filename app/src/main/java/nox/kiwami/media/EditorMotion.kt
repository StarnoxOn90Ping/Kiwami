package nox.kiwami.media

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.EditText

object EditorMotion {

    @SuppressLint("ClickableViewAccessibility")
    fun bounce(view: View) {
        if (view is TrackerWheel || view is EditText) return
        if (view.hasOnClickListeners()) {
            view.setOnTouchListener { target, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> target.animate().scaleX(0.92f).scaleY(0.92f)
                        .setStartDelay(0).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> target.animate().scaleX(1f).scaleY(1f)
                        .setStartDelay(0).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
                }
                false
            }
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) bounce(view.getChildAt(i))
    }

    fun roll(view: View, direction: Int) {
        view.animate().cancel()
        view.translationY = direction * 14 * view.resources.displayMetrics.density
        view.alpha = 0f
        view.animate().translationY(0f).alpha(1f).setStartDelay(0).setDuration(180).start()
    }

    fun fade(group: ViewGroup, skip: View) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child === skip) continue
            child.animate().cancel()
            child.translationY = 0f
            child.alpha = 0.2f
            child.animate().alpha(1f).setStartDelay(0).setDuration(260).start()
        }
    }
}
