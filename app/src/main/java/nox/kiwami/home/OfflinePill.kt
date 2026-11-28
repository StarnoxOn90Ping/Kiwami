package nox.kiwami.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.res.ColorStateList
import android.net.ConnectivityManager
import android.net.Network
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.databinding.ItemNavbarBinding
import nox.kiwami.isOnline
import nox.kiwami.util.setPressBounce

class OfflinePill(
    private val activity: AppCompatActivity,
    private val nav: ItemNavbarBinding
) {
    private val density = activity.resources.displayMetrics.density
    private val offlineColor = ContextCompat.getColor(activity, R.color.offline_accent)
    private val onlineColor = ContextCompat.getColor(activity, R.color.online_accent)

    private var pulseAnimator: ObjectAnimator? = null
    private var breatheAnimator: ObjectAnimator? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var recovered = false
    private var released = false
    private var checking = false

    var verifyReachable: (suspend () -> Boolean)? = null

    fun show() {
        val pill = nav.offlinePill
        pill.visibility = View.VISIBLE
        pill.setPressBounce(0.94f)
        pill.setOnClickListener { onTap() }

        pill.alpha = 0f
        pill.scaleX = 0.6f
        pill.scaleY = 0.6f
        pill.translationY = 24f * density
        pill.animate()
            .alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setStartDelay(150L)
            .setDuration(480L)
            .setInterpolator(OvershootInterpolator(1.4f))
            .withEndAction { pill.animate().setStartDelay(0L) }
            .start()

        startAnimations()
        watchNetwork()
    }

    fun release() {
        released = true
        stopAnimations()
        nav.offlinePill.animate().cancel()
        callback?.let {
            runCatching {
                activity.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(it)
            }
        }
        callback = null
    }

    private fun markRecovered() {
        if (released || recovered) return
        recovered = true

        nav.offlinePill.setBackgroundResource(R.drawable.bg_online_pill)
        nav.offlinePulse.setBackgroundResource(R.drawable.bg_online_pulse)
        nav.offlineIcon.setImageResource(R.drawable.ic_wifi_on_24)
        ImageViewCompat.setImageTintList(nav.offlineIcon, ColorStateList.valueOf(onlineColor))
        nav.offlineTitle.setTextColor(onlineColor)
        swapTitle(R.string.offline_reconnect_title)
        startAnimations()

        nav.offlinePill.animate().setStartDelay(0L).scaleX(1.08f).scaleY(1.08f).setDuration(140L)
            .withEndAction {
                nav.offlinePill.animate().setStartDelay(0L).scaleX(1f).scaleY(1f).setDuration(320L)
                    .setInterpolator(OvershootInterpolator(3f)).start()
            }.start()
    }

    private fun markOffline() {
        if (released || !recovered) return
        recovered = false

        nav.offlinePill.setBackgroundResource(R.drawable.bg_offline_pill)
        nav.offlinePulse.setBackgroundResource(R.drawable.bg_offline_pulse)
        nav.offlineIcon.setImageResource(R.drawable.ic_wifi_off_24)
        ImageViewCompat.setImageTintList(nav.offlineIcon, ColorStateList.valueOf(offlineColor))
        nav.offlineTitle.setTextColor(offlineColor)
        swapTitle(R.string.offline_title)
        startAnimations()
    }

    private fun onTap() {
        if (recovered) {
            activity.recreate()
            return
        }
        if (!isOnline(activity) || checking) {
            reject()
            return
        }
        checking = true
        activity.lifecycleScope.launch {
            val reachable = checkReachable()
            checking = false
            if (released) return@launch
            if (reachable) activity.recreate() else reject()
        }
    }

    private fun reject() {
        nav.offlinePill.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        shake()
    }

    private suspend fun checkReachable(): Boolean = verifyReachable?.invoke() ?: true

    private fun startAnimations() {
        stopAnimations()
        // Expanding ring behind the icon. It starts and ends fully transparent and never grows
        // past the pill's own height (40dp * 1.3 = 52dp < 56dp), so it fades out instead of being cut off.
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            nav.offlinePulse,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.85f, 1.3f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.85f, 1.3f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.7f, 0f)
        ).apply {
            duration = 1800L
            repeatCount = ObjectAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            start()
        }
        breatheAnimator = ObjectAnimator.ofFloat(nav.offlineIcon, View.ALPHA, 1f, 0.6f).apply {
            duration = 1400L
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun stopAnimations() {
        pulseAnimator?.cancel()
        breatheAnimator?.cancel()
        pulseAnimator = null
        breatheAnimator = null
        nav.offlineIcon.alpha = 1f
        nav.offlinePulse.alpha = 0f
    }

    private fun shake() {
        val d = 8f * density
        ObjectAnimator.ofFloat(
            nav.offlinePill, View.TRANSLATION_X, 0f, -d, d, -d * 0.7f, d * 0.7f, -d * 0.35f, 0f
        ).apply {
            duration = 380L
            start()
        }
    }

    private fun swapTitle(resId: Int) {
        val view = nav.offlineTitle
        val text = activity.getString(resId)
        if (view.text.toString() == text) return
        view.animate().setListener(null).cancel()
        view.animate().alpha(0f).setDuration(110L).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                view.animate().setListener(null)
                view.text = text
                view.animate().alpha(1f).setDuration(160L).start()
            }
        }).start()
    }

    private fun watchNetwork() {
        val cm = activity.getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                nav.offlinePill.postDelayed({
                    if (released || !isOnline(activity)) return@postDelayed
                    activity.lifecycleScope.launch {
                        if (checkReachable() && !released) markRecovered()
                    }
                }, 500L)
            }

            override fun onLost(network: Network) {
                nav.offlinePill.post {
                    if (!released && !isOnline(activity)) markOffline()
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { callback = cb }
    }
}
