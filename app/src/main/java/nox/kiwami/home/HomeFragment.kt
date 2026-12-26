package nox.kiwami.home

import kotlinx.coroutines.CoroutineScope
import nox.kiwami.connections.tracking.PrimaryTracker
import nox.kiwami.connections.local.LocalListUploader
import nox.kiwami.connections.links.LinkDatabase
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import nox.kiwami.calendar.CalendarRepository
import android.content.Intent
import androidx.compose.ui.platform.ViewCompositionStrategy
import nox.kiwami.ui.theme.KiwamiTheme
import android.os.Build
import android.os.SystemClock
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LayoutAnimationController
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import android.widget.ImageView
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.Refresh
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistGate
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.connections.anilist.getUserId
import nox.kiwami.connections.anilist.userStatusSignature
import nox.kiwami.currContext
import nox.kiwami.databinding.FragmentHomeBinding
import nox.kiwami.home.continuebar.HomeSlotController
import nox.kiwami.home.pill.InfoPillController
import nox.kiwami.home.streak.HomeHeaderController
import nox.kiwami.home.status.UserStatusAdapter
import nox.kiwami.loadImage
import nox.kiwami.media.user.ListActivity
import nox.kiwami.navBarHeight
import nox.kiwami.profile.ProfileActivity
import nox.kiwami.profile.User
import nox.kiwami.setSafeOnClickListener
import nox.kiwami.setSlideIn
import nox.kiwami.setSlideUp
import nox.kiwami.settings.SettingsDialogFragment
import nox.kiwami.settings.profile.LocalProfileImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefManager.asLiveBool
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.statusBarHeight
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.tryWithSuspend
import nox.kiwami.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min


class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private var headerController: HomeHeaderController? = null
    private var pillController: InfoPillController? = null
    private var slotController: HomeSlotController? = null
    private var lastStatsFetch = 0L
    private var reloadProfile: (() -> Unit)? = null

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
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        headerController?.release()
        headerController = null
        pillController?.release()
        pillController = null
        slotController = null
        reloadProfile = null
        _binding?.homeRefresh?.setOnChildScrollUpCallback(null)
        super.onDestroyView()
        Refresh.activity.remove(this.hashCode())
        _binding = null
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
        viewLifecycleOwner.lifecycleScope.launch {
            if (TrackerAccounts.primary == PrimaryTracker.Local) return@launch
            val count = withContext(Dispatchers.IO) { LinkDatabase.get().localList().count() }
            if (count == 0 || count == PrefManager.getVal<Int>(PrefName.LocalUploadHandled)) return@launch
            val activity = activity ?: return@launch
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.local_upload_title)
                .setMessage(getString(R.string.local_upload_message, count))
                .setPositiveButton(R.string.local_upload_confirm) { _, _ ->
                    snackString(getString(R.string.local_upload_started, count))
                    CoroutineScope(Dispatchers.IO).launch {
                        val uploaded = LocalListUploader.upload()
                        if (uploaded != null) {
                            PrefManager.setVal(PrefName.LocalUploadHandled, count)
                        }
                        withContext(Dispatchers.Main) {
                            snackString(
                                if (uploaded != null) {
                                    activity.getString(R.string.local_upload_done, uploaded)
                                } else {
                                    activity.getString(R.string.local_upload_failed)
                                }
                            )
                        }
                    }
                }
                .setNegativeButton(R.string.local_upload_keep) { _, _ ->
                    PrefManager.setVal(PrefName.LocalUploadHandled, count)
                }
                .show()
        }
        Logger.log("HomeFragment")
        headerController = HomeHeaderController(binding).also { it.start() }
        pillController = InfoPillController(binding, viewLifecycleOwner, model).also { it.start() }
        slotController = HomeSlotController(binding, model).also { it.start(viewLifecycleOwner) }
        model.getAnimeContinue().observe(viewLifecycleOwner) { CalendarRepository.warm() }
        // load() runs more than once at launch (directly, then after the user data is ready).
        // Only the first run plays the intro animations; later runs just refresh what changed.
        var introPlayed = false
        var shownAvatar: String? = null
        var malProfileRequested = false
        var shownBanner: String? = null
        fun load() {
            Logger.log("Loading HomeFragment")
            if (activity != null && _binding != null) viewLifecycleOwner.lifecycleScope.launch(Dispatchers.Main) {
                val currentBinding = _binding ?: return@launch
                val avatarUrl = LocalProfileImages.get(
                    currentBinding.root.context, LocalProfileImages.Kind.AVATAR
                )?.absolutePath ?: when {
                    TrackerAccounts.anilistConnected -> Anilist.avatar
                    TrackerAccounts.malConnected -> MalProfile.picture
                    else -> Anilist.avatar
                }
                if (avatarUrl != null && avatarUrl != shownAvatar) {
                    shownAvatar = avatarUrl
                    currentBinding.homeUserAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
                    currentBinding.homeUserAvatar.loadImage(avatarUrl)
                } else if (avatarUrl == null && shownAvatar != null) {
                    shownAvatar = null
                    currentBinding.homeUserAvatar.scaleType = ImageView.ScaleType.CENTER
                    currentBinding.homeUserAvatar.setImageResource(R.drawable.ic_round_settings_24)
                }
                if (TrackerAccounts.malConnected && !TrackerAccounts.anilistConnected
                    && MalProfile.picture == null && !malProfileRequested
                ) {
                    malProfileRequested = true
                    viewLifecycleOwner.lifecycleScope.launch {
                        val loaded = withContext(Dispatchers.IO) { MalProfile.refresh() }
                        if (loaded && _binding != null) load()
                    }
                }

                currentBinding.homeNotificationCount.isVisible = TrackerAccounts.anilistConnected
                        && Anilist.unreadNotificationCount > 0
                        && PrefManager.getVal<Boolean>(PrefName.ShowNotificationRedDot) == true
                currentBinding.homeNotificationCount.text = Anilist.unreadNotificationCount.toString()

                currentBinding.homeUserBg.visibility = View.GONE
                currentBinding.homeUserBgNoKen.visibility = View.VISIBLE
                val bannerSource = LocalProfileImages.get(
                    currentBinding.root.context, LocalProfileImages.Kind.BANNER
                )?.absolutePath ?: Anilist.bg
                if (shownBanner == null || shownBanner != bannerSource) {
                    shownBanner = bannerSource
                    loadClearBanner(currentBinding.homeUserBgNoKen, bannerSource)
                }
                currentBinding.homeUserDataProgressBar.visibility = View.GONE

                currentBinding.homeAnimeList.setOnClickListener { openList(true) }
                currentBinding.homeMangaList.setOnClickListener { openList(false) }

                binding.homeUserDataContainer.visibility = View.VISIBLE
                binding.homeAnimeList.visibility = View.VISIBLE
                binding.homeMangaList.visibility = View.VISIBLE
                binding.homeListContainer.visibility =
                    if (TrackerAccounts.anilistConnected || TrackerAccounts.hasLibrary) View.VISIBLE
                    else View.GONE
                if (!introPlayed) {
                    introPlayed = true
                    binding.homeUserAvatarContainer.startAnimation(setSlideUp())
                    binding.homeUserDataContainer.layoutAnimation =
                        LayoutAnimationController(setSlideUp(), 0.25f)
                    binding.homeListContainer.layoutAnimation =
                        LayoutAnimationController(setSlideIn(), 0.25f)
                }
            }
            else {
                snackString(currContext()?.getString(R.string.please_reload))
            }
        }
        binding.homeUserAvatarContainer.setSafeOnClickListener {
            val dialogFragment =
                SettingsDialogFragment.newInstance(SettingsDialogFragment.Companion.PageType.HOME)
            dialogFragment.show(
                (it.context as androidx.appcompat.app.AppCompatActivity).supportFragmentManager,
                "dialog"
            )
        }
        binding.searchImageContainer.setSafeOnClickListener {
            SearchBottomSheet.newInstance().show(
                (it.context as androidx.appcompat.app.AppCompatActivity).supportFragmentManager,
                "search"
            )
        }
        binding.homeUserAvatarContainer.setOnLongClickListener {
            if (!TrackerAccounts.anilistConnected) return@setOnLongClickListener false
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            ContextCompat.startActivity(
                requireContext(), Intent(requireContext(), ProfileActivity::class.java)
                    .putExtra("userId", Anilist.userid), null
            )
            false
        }

        binding.homeUserBg.updateLayoutParams { height += statusBarHeight }
        binding.homeUserBgNoKen.updateLayoutParams { height += statusBarHeight }
        binding.homeTopContainer.updatePadding(top = statusBarHeight)

        var height = statusBarHeight
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val displayCutout = activity?.window?.decorView?.rootWindowInsets?.displayCutout
            if (displayCutout != null) {
                if (displayCutout.boundingRects.size > 0) {
                    height =
                        max(
                            statusBarHeight,
                            min(
                                displayCutout.boundingRects[0].width(),
                                displayCutout.boundingRects[0].height()
                            )
                        )
                }
            }
        }
        binding.homeRefresh.setSlingshotDistance(height + 128)
        binding.homeRefresh.setProgressViewEndTarget(false, height + 128)
        binding.homeRefresh.setOnRefreshListener {
            Refresh.activity[1]!!.postValue(true)
        }

        reloadProfile = { load() }
        load()
        model.getListImages().observe(viewLifecycleOwner) {
            if (it.isNotEmpty()) {
                binding.homeAnimeListImage.loadImage(it[0] ?: "https://bit.ly/31bsIHq")
                binding.homeMangaListImage.loadImage(it[1] ?: "https://bit.ly/2ZGfcuG")
            }
        }

        val views = binding
        views.homeHost.removeView(views.homeContainer)
        val feed = HomeFeedState(model, viewLifecycleOwner, requireActivity())
        views.homeScroll.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        views.homeScroll.setContent {
            KiwamiTheme {
                HomeFeed(views, feed, navBarHeight) { headerController?.setHeaderVisible(it) }
            }
        }

        val storiesEnabled = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout)
            .getOrElse(7) { true }
        binding.homeUserStatusContainer.visibility =
            if (storiesEnabled) View.VISIBLE else View.GONE
        binding.homeUserStatusSkeleton.visibility =
            if (storiesEnabled) View.VISIBLE else View.GONE
        binding.homeUserStatusRecyclerView.visibility = View.GONE
        binding.homeUserStatusRecyclerView.layoutManager = LinearLayoutManager(
            requireContext(),
            LinearLayoutManager.HORIZONTAL,
            false
        )
        var latestStatusUsers: ArrayList<User> = arrayListOf()
        var shownStatusSig: String? = null
        model.getUserStatus().observe(viewLifecycleOwner) { users ->
            when {
                users == null -> {
                    val show = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout)
                        .getOrElse(7) { true }
                    if (show && latestStatusUsers.isEmpty()) {
                        binding.homeUserStatusContainer.visibility = View.VISIBLE
                        binding.homeUserStatusSkeleton.visibility = View.VISIBLE
                        binding.homeUserStatusRecyclerView.visibility = View.GONE
                    }
                }
                users.isNotEmpty() -> {
                    latestStatusUsers = users
                    binding.homeUserStatusSkeleton.visibility = View.GONE
                    binding.homeUserStatusContainer.visibility = View.VISIBLE
                    val sig = userStatusSignature(users)
                    if (sig != shownStatusSig || binding.homeUserStatusRecyclerView.adapter == null) {
                        val first = shownStatusSig == null
                        shownStatusSig = sig
                        binding.homeUserStatusRecyclerView.adapter = UserStatusAdapter(users)
                        if (first) {
                            binding.homeUserStatusRecyclerView.layoutAnimation =
                                LayoutAnimationController(setSlideIn(), 0.25f)
                        }
                    }
                    binding.homeUserStatusRecyclerView.visibility = View.VISIBLE
                }
                else -> {
                    latestStatusUsers = arrayListOf()
                    shownStatusSig = null
                    binding.homeUserStatusSkeleton.visibility = View.GONE
                    binding.homeUserStatusRecyclerView.visibility = View.GONE
                    binding.homeUserStatusContainer.visibility = View.GONE
                }
            }
            slotController?.refresh()
        }
        PrefManager.getLiveVal(PrefName.RefreshStatus, false).asLiveBool()
            .observe(viewLifecycleOwner) {
                if (latestStatusUsers.isNotEmpty()) {
                    binding.homeUserStatusRecyclerView.adapter =
                        UserStatusAdapter(latestStatusUsers)
                }
            }
        var running = false
        val live = Refresh.activity.getOrPut(1) { MutableLiveData(true) }

        live.observe(viewLifecycleOwner) { shouldRefresh ->
            if (!running && shouldRefresh) {
                running = true
                scope.launch {
                    val pulled = _binding?.homeRefresh?.isRefreshing == true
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
                                    load()
                                }
                            }
                        } else {
                            launch(Dispatchers.Main) {
                                getUserId(context) {
                                    load()
                                }
                            }
                        }
                        model.loaded = true
                    }

                    feed.refreshLayout()
                    slotController?.refresh()

                    val isPullToRefresh = _binding?.homeRefresh?.isRefreshing == true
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

                    live.postValue(false)
                    _binding?.homeRefresh?.isRefreshing = false
                    running = false
                }
            }
        }
    }

    override fun onResume() {
        if (!model.loaded) Refresh.activity[1]!!.postValue(true)
        if (model.loaded) {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { model.refreshIfDirty() }
        }
        if (_binding != null) {
            reloadProfile?.invoke()
            binding.homeNotificationCount.isVisible = Anilist.unreadNotificationCount > 0
                    && PrefManager.getVal<Boolean>(PrefName.ShowNotificationRedDot) == true
            binding.homeNotificationCount.text = Anilist.unreadNotificationCount.toString()
            headerController?.onReturn()
            pillController?.onReturn()
            slotController?.refresh()
            if (Anilist.initialized) {
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    fetchStats(force = false)
                }
            }
        }
        super.onResume()
    }

    private companion object {
        const val STATS_MIN_GAP_MS = 8000L
        const val STATS_PERSIST_GAP_MS = 30 * 60 * 1000L
        const val STATS_FETCHED_KEY = "homeStatsFetchedAt"
    }
}
