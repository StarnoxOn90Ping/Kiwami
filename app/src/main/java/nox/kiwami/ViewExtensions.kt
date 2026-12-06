package nox.kiwami

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources.getSystem
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.annotation.AttrRes
import kotlinx.coroutines.delay
import nl.joery.animatedbottombar.AnimatedBottomBar
import androidx.core.view.isVisible

val Int.dp: Float get() = (this / getSystem().displayMetrics.density)
val Float.px: Int get() = (this * getSystem().displayMetrics.density).toInt()
val Int.px: Int get() = (this * getSystem().displayMetrics.density).toInt()
val Double.px: Int get() = (this * getSystem().displayMetrics.density).toInt()

val Int.toPx
    get() = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, this.toFloat(), getSystem().displayMetrics
    ).toInt()

fun ViewGroup.setBaseline(view: View, includeSystemNavBar: Boolean = true) {
    fun updateLayout() {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        // In landscape, sidebars are vertical. We shouldn't use their height as bottom padding.
        val isVerticalSidebar = view.height > view.width && isLandscape
        val baselineHeight = if (view.isVisible && !isVerticalSidebar) view.measuredHeight else 0

        clipToPadding = false

        setPadding(
            paddingLeft,
            paddingTop,
            paddingRight,
            (if (includeSystemNavBar) navBarHeight else 0) + baselineHeight
        )
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.bottomMargin = 0
            layoutParams = it
        }
    }

    post { updateLayout() }
    view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { updateLayout() } }
    rootView.viewTreeObserver.addOnGlobalLayoutListener { post { updateLayout() } }
}

fun ViewGroup.setBaseline(navBar: AnimatedBottomBar) {
    setBaseline(navBar as View)
}

fun ViewGroup.setBaseline(navBar: AnimatedBottomBar, extraPaddingBottom: Int) {
    fun updateLayout() {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val isVerticalSidebar = navBar.height > navBar.width && isLandscape
        val barHeight = if (navBar.isVisible && !isVerticalSidebar) navBar.measuredHeight else 0

        clipToPadding = false

        setPadding(
            paddingLeft,
            paddingTop,
            paddingRight,
            (if (isLandscape) navBarHeight else navBarHeight + barHeight) + extraPaddingBottom
        )
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.bottomMargin = 0
            layoutParams = it
        }
    }

    post { updateLayout() }
    navBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { updateLayout() } }
    rootView.viewTreeObserver.addOnGlobalLayoutListener { post { updateLayout() } }
}

fun ViewGroup.setBaseline(navBar: AnimatedBottomBar, overlayView: View) {
    fun updateLayout() {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val isVerticalSidebar = navBar.height > navBar.width && isLandscape
        val barHeight = if (navBar.isVisible && !isVerticalSidebar) navBar.measuredHeight else 0
        val overlayHeight = if (overlayView.isVisible) overlayView.measuredHeight else 0

        clipToPadding = false

        setPadding(
            paddingLeft,
            paddingTop,
            paddingRight,
            (if (isLandscape) navBarHeight else navBarHeight + barHeight) + overlayHeight
        )
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.bottomMargin = 0
            layoutParams = it
        }
    }

    post { updateLayout() }
    navBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { updateLayout() } }
    overlayView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { updateLayout() } }
    val layoutListener = ViewTreeObserver.OnGlobalLayoutListener { post { updateLayout() } }
    rootView.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {}
        override fun onViewDetachedFromWindow(v: View) {
            if (rootView.viewTreeObserver.isAlive) {
                rootView.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
            }
            removeOnAttachStateChangeListener(this)
        }
    })
}

class SafeClickListener(
    private var defaultInterval: Int = 1000,
    private val onSafeCLick: (View) -> Unit
) : View.OnClickListener {

    private var lastTimeClicked: Long = 0

    override fun onClick(v: View) {
        if (SystemClock.elapsedRealtime() - lastTimeClicked < defaultInterval) {
            return
        }
        lastTimeClicked = SystemClock.elapsedRealtime()
        onSafeCLick(v)
    }
}

fun View.setSafeOnClickListener(onSafeClick: (View) -> Unit) {
    val safeClickListener = SafeClickListener {
        onSafeClick(it)
    }
    setOnClickListener(safeClickListener)
}

abstract class GesturesListener : GestureDetector.SimpleOnGestureListener() {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null
    private val delay: Long = 200

    override fun onSingleTapUp(e: MotionEvent): Boolean {
        processSingleClickEvent(e)
        return super.onSingleTapUp(e)
    }

    override fun onLongPress(e: MotionEvent) {
        processLongClickEvent(e)
        super.onLongPress(e)
    }

    override fun onDoubleTap(e: MotionEvent): Boolean {
        processDoubleClickEvent(e)
        return super.onDoubleTap(e)
    }

    override fun onScroll(
        e1: MotionEvent?,
        e2: MotionEvent,
        distanceX: Float,
        distanceY: Float
    ): Boolean {
        onScrollYClick(distanceY)
        onScrollXClick(distanceX)
        return super.onScroll(e1, e2, distanceX, distanceY)
    }

    private fun processSingleClickEvent(e: MotionEvent) {
        pendingRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable {
            onSingleClick(e)
        }
        pendingRunnable = runnable
        handler.postDelayed(runnable, delay)
    }

    private fun processDoubleClickEvent(e: MotionEvent) {
        pendingRunnable?.let {
            handler.removeCallbacks(it)
            pendingRunnable = null
        }
        onDoubleClick(e)
    }

    private fun processLongClickEvent(e: MotionEvent) {
        pendingRunnable?.let {
            handler.removeCallbacks(it)
            pendingRunnable = null
        }
        onLongClick(e)
    }

    open fun onSingleClick(event: MotionEvent) {}
    open fun onDoubleClick(event: MotionEvent) {}
    open fun onScrollYClick(y: Float) {}
    open fun onScrollXClick(y: Float) {}
    open fun onLongClick(event: MotionEvent) {}
}

fun Context.getThemeColor(@AttrRes attribute: Int): Int {
    val typedValue = TypedValue()
    theme.resolveAttribute(attribute, typedValue, true)
    return typedValue.data
}
