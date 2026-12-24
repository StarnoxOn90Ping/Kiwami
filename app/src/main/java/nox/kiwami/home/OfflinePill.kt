package nox.kiwami.home

import android.net.ConnectivityManager
import android.net.Network
import android.view.HapticFeedbackConstants
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.databinding.ItemNavbarBinding
import nox.kiwami.isOnline

internal class OfflinePill(
    private val activity: AppCompatActivity,
    private val nav: ItemNavbarBinding,
    private var offline: Boolean,
    private val onChange: (Boolean) -> Unit
) {
    private enum class Event { NETWORK, SERVICE_DOWN, RETRY }

    fun attach() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) { monitor() }
        }
    }

    private fun update(disconnected: Boolean) {
        offline = disconnected
        nav.navbar.setConnection(disconnected)
        onChange(disconnected)
    }

    private suspend fun monitor() {
        val events = Channel<Event>(Channel.BUFFERED)
        val manager = activity.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                events.trySend(Event.NETWORK)
            }

            override fun onLost(network: Network) {
                events.trySend(Event.NETWORK)
            }
        }
        val down: () -> Unit = { events.trySend(Event.SERVICE_DOWN) }
        val registered = manager != null && runCatching { manager.registerDefaultNetworkCallback(callback) }.isSuccess
        nav.offlinePill.setOnClickListener { events.trySend(Event.RETRY) }
        Anilist.onDown = if (offline) null else down
        if (offline) {
            nav.navbar.setConnection(true, false)
        } else if (Anilist.anilistDisabledSignal) {
            events.trySend(Event.SERVICE_DOWN)
        }
        if (!registered || !isOnline(activity)) events.trySend(Event.NETWORK)
        try {
            while (true) {
                val event = if (offline && isOnline(activity)) {
                    withTimeoutOrNull(30000L) { events.receive() } ?: Event.NETWORK
                } else events.receive()
                if (event == Event.NETWORK) delay(500L)
                if (!offline) {
                    if (event == Event.SERVICE_DOWN || !isOnline(activity)) {
                        Anilist.onDown = null
                        update(true)
                    }
                    continue
                }
                if (event == Event.SERVICE_DOWN) continue
                val reachable = if (isOnline(activity)) {
                    nav.offlinePill.isEnabled = false
                    val result = withContext(Dispatchers.IO) { Anilist.isReachable() }
                    nav.offlinePill.isEnabled = true
                    result
                } else false
                if (!reachable || !isOnline(activity)) {
                    if (event == Event.RETRY) {
                        nav.offlinePill.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    continue
                }
                nav.navbar.showRecovery()
                delay(1000L)
                if (isOnline(activity)) {
                    Anilist.onDown = down
                    update(false)
                } else nav.navbar.setConnection(true, false)
            }
        } finally {
            if (Anilist.onDown === down) Anilist.onDown = null
            nav.offlinePill.setOnClickListener(null)
            if (registered) runCatching { manager?.unregisterNetworkCallback(callback) }
            events.close()
        }
    }
}
