package nox.kiwami.home

import android.animation.ValueAnimator
import android.view.View
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.flaviofaria.kenburnsview.KenBurnsView
import kotlin.math.abs
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

fun ViewPager2.syncBannerPlayback(position: Int, includeNeighbors: Boolean) {
    val enabled: Boolean = PrefManager.getVal(PrefName.BannerAnimations)
    val active = enabled && canPlayBanner()
    val recycler = getChildAt(0) as? RecyclerView ?: return
    val reach = if (includeNeighbors) 1 else 0
    for (i in 0 until recycler.childCount) {
        val child = recycler.getChildAt(i)
        val banner = child.findViewById<View>(R.id.itemCompactBanner) as? KenBurnsView ?: continue
        val childPosition = recycler.getChildAdapterPosition(child)
        if (active && childPosition != RecyclerView.NO_POSITION && abs(childPosition - position) <= reach) banner.resume() else banner.pause()
    }
}

internal fun ViewPager2.canPlayBanner() =
    isAttachedToWindow && ValueAnimator.areAnimatorsEnabled() &&
        findViewTreeLifecycleOwner()?.lifecycle?.currentState == Lifecycle.State.RESUMED

class TrendingPlaybackCallback(private val pager: ViewPager2) :
    ViewPager2.OnPageChangeCallback(), View.OnAttachStateChangeListener, DefaultLifecycleObserver {
    private var owner: LifecycleOwner? = null
    private val advance = Runnable {
        if (pager.canPlayBanner() && pager.isShown && !pager.isFakeDragging &&
            pager.scrollState == ViewPager2.SCROLL_STATE_IDLE
        ) pager.currentItem += 1
    }

    fun start() {
        pager.registerOnPageChangeCallback(this)
        pager.addOnAttachStateChangeListener(this)
        if (pager.isAttachedToWindow) onViewAttachedToWindow(pager)
    }

    fun release() {
        pager.unregisterOnPageChangeCallback(this)
        pager.removeOnAttachStateChangeListener(this)
        onViewDetachedFromWindow(pager)
    }

    override fun onViewAttachedToWindow(v: View) {
        owner = pager.findViewTreeLifecycleOwner()
        owner?.lifecycle?.addObserver(this)
        update()
    }

    override fun onViewDetachedFromWindow(v: View) {
        owner?.lifecycle?.removeObserver(this)
        owner = null
        stop()
    }

    override fun onPause(owner: LifecycleOwner) = stop()
    override fun onResume(owner: LifecycleOwner) = update()
    override fun onPageSelected(position: Int) = update()
    override fun onPageScrollStateChanged(state: Int) = update()

    private fun stop() {
        pager.removeCallbacks(advance)
        pager.syncBannerPlayback(RecyclerView.NO_POSITION, false)
    }

    private fun update() {
        pager.removeCallbacks(advance)
        val scrolling = pager.scrollState != ViewPager2.SCROLL_STATE_IDLE
        pager.syncBannerPlayback(pager.currentItem, scrolling)
        if (!scrolling && pager.canPlayBanner() && (pager.adapter?.itemCount ?: 0) > 1 &&
            PrefManager.getVal<Boolean>(PrefName.TrendingScroller)
        ) pager.postDelayed(advance, 4000L)
    }
}
