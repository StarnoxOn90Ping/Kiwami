package nox.kiwami.home

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.calendar.CalendarRepository
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistGate
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.connections.anilist.getUserId
import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.local.LocalListUploader
import nox.kiwami.connections.tracking.PrimaryTracker
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.media.user.ListActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.tryWithSuspend
import nox.kiwami.ui.components.KiwamiConfirmDialog
import nox.kiwami.ui.theme.KiwamiTheme

class HomeFragment : Fragment() {
    private var header: HomeHeaderState? = null
    private var lastStatsFetch = 0L

    // The header totals are fetched on every refresh and again in onResume, which fires right
    // after the first refresh at launch. Skip the second one if it follows closely.
    private suspend fun fetchStats(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastStatsFetch < STATS_MIN_GAP_MS) return
        val wall = System.currentTimeMillis()
        if (!force && wall - PrefManager.getCustomVal(STATS_FETCHED_KEY, 0L) < STATS_PERSIST_GAP_MS) return
        lastStatsFetch = now
        PrefManager.setCustomVal(STATS_FETCHED_KEY, wall)
        tryWithSuspend { AnilistGate.background { Anilist.query.refreshUserStats() } }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            id = R.id.homeScroll
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
    }

    override fun onDestroyView() {
        header?.pill?.release()
        header = null
        super.onDestroyView()
        Refresh.activity.remove(this.hashCode())
    }

    val model: AnilistHomeViewModel by activityViewModels()

    private fun openList(anime: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            if (TrackerAccounts.anilistConnected && Anilist.userid == null) {
                withContext(Dispatchers.IO) {
                    Anilist.userid = PrefManager.getNullableVal<String>(PrefName.AnilistUserId, null)
                        ?.toIntOrNull()
                    getUserId(context) {}
                }
            }
            val host = activity ?: return@launch
            ContextCompat.startActivity(
                host, Intent(host, ListActivity::class.java)
                    .putExtra("anime", anime)
                    .putExtra("userId", Anilist.userid ?: 0)
                    .putExtra("username", Anilist.username), null
            )
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val scope = viewLifecycleOwner.lifecycleScope
        val host = requireActivity()
        val state = HomeHeaderState(host, viewLifecycleOwner, model, ::openList)
        header = state
        val feed = HomeFeedState(model, viewLifecycleOwner, host)
        val live = Refresh.activity.getOrPut(1) { MutableLiveData(true) }
        (view as ComposeView).setContent {
            KiwamiTheme {
                HomeFeed(state, feed, navBarHeight) {
                    state.refreshing = true
                    live.value = true
                }
                val count = state.uploadCount
                if (count > 0) {
                    KiwamiConfirmDialog(
                        getString(R.string.local_upload_title),
                        getString(R.string.local_upload_message, count),
                        getString(R.string.local_upload_confirm),
                        getString(R.string.local_upload_keep),
                        onConfirm = {
                            state.uploadCount = 0
                            snackString(getString(R.string.local_upload_started, count))
                            CoroutineScope(Dispatchers.IO).launch {
                                val uploaded = LocalListUploader.upload()
                                if (uploaded != null) PrefManager.setVal(PrefName.LocalUploadHandled, count)
                                withContext(Dispatchers.Main) {
                                    snackString(if (uploaded != null) host.getString(R.string.local_upload_done, uploaded)
                                        else host.getString(R.string.local_upload_failed))
                                }
                            }
                        },
                        onCancel = { state.uploadCount = 0 },
                        onDismiss = {
                            state.uploadCount = 0
                            PrefManager.setVal(PrefName.LocalUploadHandled, count)
                        }
                    )
                }
            }
        }
        scope.launch {
            if (TrackerAccounts.primary == PrimaryTracker.Local) return@launch
            val count = withContext(Dispatchers.IO) { LinkDatabase.get().localList().count() }
            if (count > 0 && count != PrefManager.getVal<Int>(PrefName.LocalUploadHandled)) state.uploadCount = count
        }
        model.getAnimeContinue().observe(viewLifecycleOwner) { CalendarRepository.warm() }
        var running = false

        live.observe(viewLifecycleOwner) { shouldRefresh ->
            if (!running && shouldRefresh) {
                running = true
                scope.launch {
                    try {
                        val pulled = state.refreshing
                        if (!pulled) withContext(Dispatchers.IO) { model.showCachedHome() }
                        scope.launch(Dispatchers.IO) {
                            if (Anilist.initialized) fetchStats(force = pulled)
                        }
                        withContext(Dispatchers.IO) {
                            Anilist.userid =
                                PrefManager.getNullableVal<String>(PrefName.AnilistUserId, null)
                                    ?.toIntOrNull()
                            if (Anilist.userid == null) {
                                withContext(Dispatchers.Main) {
                                    getUserId(context) {
                                        scope.launch { state.refresh() }
                                    }
                                }
                            } else {
                                launch(Dispatchers.Main) {
                                    getUserId(context) {
                                        scope.launch { state.refresh() }
                                    }
                                }
                            }
                            model.loaded = true
                        }

                        feed.refreshLayout()
                        state.updateSlot()

                        val isPullToRefresh = state.refreshing
                        val initHomePage = async(Dispatchers.IO) { model.initHomePage(forceRefresh = isPullToRefresh) }
                        async(Dispatchers.IO) { model.setListImages() }
                        async(Dispatchers.IO) { model.initUserStatus(forceRefresh = isPullToRefresh) }
                        initHomePage.await()
                        model.homeSettled.postValue(true)
                        nox.kiwami.connections.anilist.MainPageCache.warmUpInBackground()

                        withContext(Dispatchers.Main) {
                            model.empty.postValue(feed.empty)
                            feed.showHidden = false
                        }

                    } finally {
                        live.value = false
                        state.refreshing = false
                        running = false
                    }
                }
            }
        }
    }

    override fun onResume() {
        if (!model.loaded) Refresh.activity[1]!!.postValue(true)
        if (model.loaded) {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { model.refreshIfDirty() }
        }
        header?.refresh(returning = true)
        if (Anilist.initialized) {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { fetchStats(force = false) }
        }
        super.onResume()
    }

    private companion object {
        const val STATS_MIN_GAP_MS = 8000L
        const val STATS_PERSIST_GAP_MS = 30 * 60 * 1000L
        const val STATS_FETCHED_KEY = "homeStatsFetchedAt"
    }
}
