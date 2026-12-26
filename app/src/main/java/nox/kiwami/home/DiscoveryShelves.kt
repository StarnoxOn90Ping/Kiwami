package nox.kiwami.home

import nox.kiwami.util.renderTrace
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import kotlinx.coroutines.Job
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch
import nox.kiwami.media.Media
import nox.kiwami.media.MediaAdaptor

internal class DiscoveryShelves(
    private val owner: LifecycleOwner,
    private val activity: FragmentActivity
) {
    private val pending = linkedMapOf<LiveData<MutableList<Media>>, () -> Unit>()
    private var drain: Job? = null

    fun observe(
        source: LiveData<MutableList<Media>>,
        bind: (MediaAdaptor, MutableList<Media>) -> Unit
    ) {
        val rows = mutableListOf<Media>()
        val adapter = MediaAdaptor(0, rows, activity)
        source.observe(owner) { items ->
            if (items == null) {
                pending.remove(source)
            } else {
                pending[source] = {
                    rows.clear()
                    rows.addAll(items)
                    renderTrace("Kiwami.discovery.shelf") { bind(adapter, rows) }
                }
                schedule()
            }
        }
    }

    private fun schedule() {
        if (drain?.isActive == true) return
        drain = owner.lifecycleScope.launch {
            while (pending.isNotEmpty()) {
                awaitFrame()
                owner.lifecycle.withResumed {
                    pending.keys.firstOrNull()?.let { pending.remove(it)?.invoke() }
                }
            }
        }
    }
}
