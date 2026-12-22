package nox.kiwami.home

import kotlinx.coroutines.CoroutineScope
import nox.kiwami.connections.tracking.PrimaryTracker
import nox.kiwami.connections.local.LocalListUploader
import nox.kiwami.connections.links.LinkDatabase
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import nox.kiwami.calendar.CalendarRepository
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.drawable.Animatable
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
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import nox.kiwami.R
import android.widget.ImageView
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.Refresh
import nox.kiwami.bottomBarOrNull
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistGate
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.connections.anilist.getUserId
import nox.kiwami.connections.anilist.mediaSignature
import nox.kiwami.connections.anilist.userStatusSignature
import nox.kiwami.currContext
import nox.kiwami.databinding.FragmentHomeBinding
import nox.kiwami.home.continuebar.HomeSlotController
import nox.kiwami.home.pill.InfoPillController
import nox.kiwami.home.streak.HomeHeaderController
import nox.kiwami.home.status.UserStatusAdapter
import nox.kiwami.loadImage
import nox.kiwami.media.Media
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.MediaListViewActivity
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
import nox.kiwami.toPx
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            _binding?.homeScroll?.setOnScrollChangeListener(null as View.OnScrollChangeListener?)
        }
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

        binding.homeContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = navBarHeight
        }
        binding.homeUserBg.updateLayoutParams { height += statusBarHeight }
        binding.homeUserBgNoKen.updateLayoutParams { height += statusBarHeight }
        binding.homeTopContainer.updatePadding(top = statusBarHeight)

        var reached = false
        val duration = ((PrefManager.getVal(PrefName.AnimationSpeed) as Float) * 200).toLong()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            binding.homeScroll.setOnScrollChangeListener { _, _, _, _, _ ->
                val bar = bottomBarOrNull ?: return@setOnScrollChangeListener
                if (!binding.homeScroll.canScrollVertically(1)) {
                    reached = true
                    bar.animate().translationZ(0f).setDuration(duration).start()
                    ObjectAnimator.ofFloat(bar, "elevation", 4f, 0f).setDuration(duration)
                        .start()
                } else {
                    if (reached) {
                        bar.animate().translationZ(12f).setDuration(duration).start()
                        ObjectAnimator.ofFloat(bar, "elevation", 0f, 4f).setDuration(duration)
                            .start()
                    }
                }
            }
        }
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

        fun getSkeletonMediaList(count: Int = 7): ArrayList<Media> {
            val list = ArrayList<Media>()
            for (i in 0 until count) {
                list.add(
                    Media(
                        anime = nox.kiwami.media.anime.Anime(),
                        manga = null,
                        id = -100 - i,
                        name = "•••",
                        nameRomaji = "•••",
                        userPreferredName = "••••••••••••",
                        cover = null,
                        isAdult = false,
                        meanScore = 0,
                        userProgress = 0
                    )
                )
            }
            return list
        }

        val cardPool = RecyclerView.RecycledViewPool().apply { setMaxRecycledViews(0, 16) }

        fun initRecyclerView(
            mode: LiveData<ArrayList<Media>>,
            container: View,
            recyclerView: RecyclerView,
            progress: View,
            empty: View,
            title: View,
            more: View,
            string: String
        ) {
            container.visibility = View.VISIBLE
            progress.visibility = View.GONE
            empty.visibility = View.GONE
            title.visibility = View.VISIBLE
            more.visibility = View.VISIBLE
            recyclerView.visibility = View.VISIBLE

            recyclerView.setRecycledViewPool(cardPool)
            recyclerView.adapter = MediaAdaptor(0, getSkeletonMediaList(), requireActivity())
            recyclerView.layoutManager = LinearLayoutManager(
                requireContext(),
                LinearLayoutManager.HORIZONTAL,
                false
            )

            var shownSigs: List<String> = emptyList()

            mode.observe(viewLifecycleOwner) {
                if (it != null) {
                    if (it.isNotEmpty()) {
                        empty.visibility = View.GONE
                        recyclerView.visibility = View.VISIBLE
                        val currentAdapter = recyclerView.adapter as? MediaAdaptor
                        val shown = currentAdapter?.mediaList
                        val freshSigs = it.map { m -> mediaSignature(m) }
                        if (currentAdapter != null && shown != null && recyclerView.tag == "loaded") {
                            // Real data is already on screen: change only what differs, so the
                            // row neither rebuilds nor replays its entrance animation.
                            val oldSigs = shownSigs
                            val oldIds = shown.map { m -> m.id }
                            val fresh = ArrayList(it)
                            val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                                override fun getOldListSize() = oldIds.size
                                override fun getNewListSize() = fresh.size
                                override fun areItemsTheSame(o: Int, n: Int) =
                                    oldIds[o] == fresh[n].id

                                override fun areContentsTheSame(o: Int, n: Int) =
                                    oldSigs.getOrNull(o) == freshSigs[n]
                            })
                            shown.clear()
                            shown.addAll(fresh)
                            diff.dispatchUpdatesTo(currentAdapter)
                        } else {
                            recyclerView.tag = "loaded"
                            recyclerView.adapter = MediaAdaptor(0, ArrayList(it), requireActivity())
                            recyclerView.layoutManager = LinearLayoutManager(
                                requireContext(),
                                LinearLayoutManager.HORIZONTAL,
                                false
                            )
                            recyclerView.layoutAnimation =
                                LayoutAnimationController(setSlideIn(), 0.25f)
                        }
                        shownSigs = freshSigs
                        more.setOnClickListener { i ->
                            MediaListViewActivity.passedMedia = it
                            val intent = Intent(i.context, MediaListViewActivity::class.java)
                                .putExtra("title", string)
                            if (string == getString(R.string.recommended)) {
                                intent.putExtra("type", "RECOMMENDED")
                                intent.putExtra("page", model.recommendationPage)
                            }
                            ContextCompat.startActivity(
                                i.context, intent,
                                null
                            )
                        }
                    } else {
                        recyclerView.visibility = View.GONE
                        empty.visibility = View.VISIBLE
                    }
                }
            }

        }

        initRecyclerView(
            model.getAnimeContinue(),
            binding.homeContinueWatchingContainer,
            binding.homeWatchingRecyclerView,
            binding.homeWatchingProgressBar,
            binding.homeWatchingEmpty,
            binding.homeContinueWatch,
            binding.homeContinueWatchMore,
            getString(R.string.continue_watching)
        )
        binding.homeWatchingBrowseButton.setOnClickListener {
            bottomBarOrNull?.selectTabAt(0)
        }

        initRecyclerView(
            model.getAnimeFav(),
            binding.homeFavAnimeContainer,
            binding.homeFavAnimeRecyclerView,
            binding.homeFavAnimeProgressBar,
            binding.homeFavAnimeEmpty,
            binding.homeFavAnime,
            binding.homeFavAnimeMore,
            getString(R.string.fav_anime)
        )

        initRecyclerView(
            model.getAnimePlanned(),
            binding.homePlannedAnimeContainer,
            binding.homePlannedAnimeRecyclerView,
            binding.homePlannedAnimeProgressBar,
            binding.homePlannedAnimeEmpty,
            binding.homePlannedAnime,
            binding.homePlannedAnimeMore,
            getString(R.string.planned_anime)
        )
        binding.homePlannedAnimeBrowseButton.setOnClickListener {
            bottomBarOrNull?.selectTabAt(0)
        }

        initRecyclerView(
            model.getMissingSequels(),
            binding.homeMissingSequelsContainer,
            binding.homeMissingSequelsRecyclerView,
            binding.homeMissingSequelsProgressBar,
            binding.homeMissingSequelsEmpty,
            binding.homeMissingSequels,
            binding.homeMissingSequelsMore,
            getString(R.string.missing_sequels)
        )

        initRecyclerView(
            model.getMangaContinue(),
            binding.homeContinueReadingContainer,
            binding.homeReadingRecyclerView,
            binding.homeReadingProgressBar,
            binding.homeReadingEmpty,
            binding.homeContinueRead,
            binding.homeContinueReadMore,
            getString(R.string.continue_reading)
        )
        binding.homeReadingBrowseButton.setOnClickListener {
            bottomBarOrNull?.selectTabAt(2)
        }

        initRecyclerView(
            model.getMangaFav(),
            binding.homeFavMangaContainer,
            binding.homeFavMangaRecyclerView,
            binding.homeFavMangaProgressBar,
            binding.homeFavMangaEmpty,
            binding.homeFavManga,
            binding.homeFavMangaMore,
            getString(R.string.fav_manga)
        )

        initRecyclerView(
            model.getMangaPlanned(),
            binding.homePlannedMangaContainer,
            binding.homePlannedMangaRecyclerView,
            binding.homePlannedMangaProgressBar,
            binding.homePlannedMangaEmpty,
            binding.homePlannedManga,
            binding.homePlannedMangaMore,
            getString(R.string.planned_manga)
        )
        binding.homePlannedMangaBrowseButton.setOnClickListener {
            bottomBarOrNull?.selectTabAt(2)
        }

        initRecyclerView(
            model.getRecommendation(),
            binding.homeRecommendedContainer,
            binding.homeRecommendedRecyclerView,
            binding.homeRecommendedProgressBar,
            binding.homeRecommendedEmpty,
            binding.homeRecommended,
            binding.homeRecommendedMore,
            getString(R.string.recommended)
        )
binding.homeRecommendedRecyclerView.addOnScrollListener(object :
            RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (!recyclerView.canScrollHorizontally(1)) {
                    if (model.recommendationHasNextPage && !model.recommendationLoading) {
                        scope.launch(Dispatchers.IO) {
                            model.loadMoreRecommendations()
                        }
                    }
                }
                super.onScrolled(recyclerView, dx, dy)
            }
        })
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
        binding.homeHiddenItemsContainer.visibility = View.GONE
        model.getHidden().observe(viewLifecycleOwner) {
            if (it != null) {
                if (it.isNotEmpty()) {
                    binding.homeHiddenItemsRecyclerView.adapter =
                        MediaAdaptor(0, it, requireActivity())
                    binding.homeHiddenItemsRecyclerView.layoutManager = LinearLayoutManager(
                        requireContext(),
                        LinearLayoutManager.HORIZONTAL,
                        false
                    )
                    binding.homeContinueWatch.setOnLongClickListener {
                        binding.homeHiddenItemsContainer.visibility = View.VISIBLE
                        binding.homeHiddenItemsRecyclerView.layoutAnimation =
                            LayoutAnimationController(setSlideIn(), 0.25f)
                        true
                    }
                    binding.homeHiddenItemsMore.setSafeOnClickListener { _ ->
                        MediaListViewActivity.passedMedia = it
                        ContextCompat.startActivity(
                            requireActivity(),
                            Intent(requireActivity(), MediaListViewActivity::class.java)
                                .putExtra("title", getString(R.string.hidden)),
                            null
                        )
                    }
                    binding.homeHiddenItemsTitle.setOnLongClickListener {
                        binding.homeHiddenItemsContainer.visibility = View.GONE
                        true
                    }
                } else {
                    binding.homeContinueWatch.setOnLongClickListener {
                        snackString(getString(R.string.no_hidden_items))
                        true
                    }
                }
            } else {
                binding.homeContinueWatch.setOnLongClickListener {
                    snackString(getString(R.string.no_hidden_items))
                    true
                }
            }
        }

        binding.homeKiwamiIcon.setSafeOnClickListener {
            (binding.homeKiwamiIcon.drawable as? Animatable)?.start()
        }
        model.empty.observe(viewLifecycleOwner)
        {
            val show = it == true
            if (binding.homeKiwamiContainer.isVisible != show) {
                binding.homeKiwamiContainer.visibility = if (show) View.VISIBLE else View.GONE
                if (show) {
                    (binding.homeKiwamiIcon.drawable as? Animatable)?.start()
                    binding.homeKiwamiContainer.startAnimation(setSlideUp())
                }
            }
        }


        val array = arrayOf(
            "AnimeContinue",
            "AnimeFav",
            "AnimePlanned",
            "MangaContinue",
            "MangaFav",
            "MangaPlanned",
            "Recommendation",
            "UserStatus",
            "MissingSequels",
        )

        val containers = arrayOf(
            binding.homeContinueWatchingContainer,
            binding.homeFavAnimeContainer,
            binding.homePlannedAnimeContainer,
            binding.homeContinueReadingContainer,
            binding.homeFavMangaContainer,
            binding.homePlannedMangaContainer,
            binding.homeRecommendedContainer,
            binding.homeUserStatusContainer,
            binding.homeMissingSequelsContainer,
        )

        var running = false
        var appliedLayoutKey: String? = null
        val live = Refresh.activity.getOrPut(1) { MutableLiveData(true) }

        run {
            val alOnlySections = listOf(
                binding.homeFavAnimeContainer,
                binding.homeFavMangaContainer,
                binding.homeUserStatusContainer,
                binding.homeMissingSequelsContainer,
            )
            val homeLayoutShow: List<Boolean> = PrefManager.getVal(PrefName.HomeLayout)
            val alOnlyIndices = listOf(1, 4, 7, 8)
            alOnlySections.forEachIndexed { idx, view ->
                if (TrackerAccounts.anilistConnected && homeLayoutShow.getOrElse(alOnlyIndices[idx]) { true }) {
                    view.visibility = View.VISIBLE
                } else {
                    view.visibility = View.GONE
                }
            }
        }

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

                    var empty = true
                    val homeLayoutShow: List<Boolean> = PrefManager.getVal(PrefName.HomeLayout)
                    var homeLayoutOrder: List<Int> = PrefManager.getVal(PrefName.HomeLayoutOrder)
                    if (homeLayoutOrder.isEmpty()) {
                        homeLayoutOrder = (0..7).toList()
                    }

                    withContext(Dispatchers.Main) {
                        containers.indices.forEach { i ->
                            if (homeLayoutShow.getOrElse(i) { true }) {
                                empty = false
                            } else {
                                containers[i].visibility = View.GONE
                            }
                        }
                        if (homeLayoutShow.getOrElse(9) { true }) empty = false
                        slotController?.refresh()

                        // re-ordering removes and re-adds every section (a full relayout), so only
                        // do it when the order really changed since the last time
                        val layoutKey = homeLayoutOrder.joinToString(",")
                        if (layoutKey != appliedLayoutKey) {
                            appliedLayoutKey = layoutKey
                            var insertIndex = binding.homeContainer.indexOfChild(binding.homeHiddenItemsContainer) + 1

                            homeLayoutOrder.forEach { i ->
                                val container = containers.getOrNull(i)?.takeIf { i != 7 }
                                if (container != null) {
                                    binding.homeContainer.removeView(container)
                                    binding.homeContainer.addView(container, insertIndex)
                                    insertIndex++
                                }
                            }
                        }
                    }

                    val isPullToRefresh = _binding?.homeRefresh?.isRefreshing == true
                    val initHomePage = async(Dispatchers.IO) { model.initHomePage(forceRefresh = isPullToRefresh) }
                    async(Dispatchers.IO) { model.setListImages() }
                    async(Dispatchers.IO) { model.initUserStatus(forceRefresh = isPullToRefresh) }
                    initHomePage.await()
                    model.homeSettled.postValue(true)
                    nox.kiwami.connections.anilist.MainPageCache.warmUpInBackground()

                    withContext(Dispatchers.Main) {
                        model.empty.postValue(empty)
                        binding.homeHiddenItemsContainer.visibility = View.GONE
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
