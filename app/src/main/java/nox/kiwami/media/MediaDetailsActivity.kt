package nox.kiwami.media

import nox.kiwami.util.renderTrace
import coil3.load
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.connections.tracking.TrackerAccounts
import android.annotation.SuppressLint
import android.widget.FrameLayout
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updateMargins
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import nox.kiwami.MainActivity
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.comments.CommentsAPI
import nox.kiwami.connections.links.LinkActions
import nox.kiwami.connections.links.TrackerListFragment
import nox.kiwami.connections.links.LinkStateHolder
import nox.kiwami.connections.mal.MalConfig
import nox.kiwami.media.images.ImageSourceResolver
import nox.kiwami.util.Logger
import nox.kiwami.copyToClipboard
import nox.kiwami.databinding.ActivityMediaBinding
import nox.kiwami.getThemeColor
import nox.kiwami.initActivity
import nox.kiwami.media.anime.AnimeWatchFragment
import nox.kiwami.media.comments.CommentsFragment
import nox.kiwami.notifications.comment.MediaNameFetch
import nox.kiwami.media.manga.MangaReadFragment
import nox.kiwami.media.novel.NovelReadFragment
import nox.kiwami.navBarHeight
import nox.kiwami.openLinkInBrowser
import nox.kiwami.util.AndroidBug5497Workaround
import nox.kiwami.ui.ImageViewDialog
import nox.kiwami.util.getSerialized
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.LauncherWrapper
import nox.kiwami.util.TabPageTransformer
import nox.kiwami.util.switchTabSmoothly
import com.google.android.material.appbar.AppBarLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import nox.kiwami.ui.theme.KiwamiTheme
import kotlin.math.abs


class MediaDetailsActivity : AppCompatActivity(), AppBarLayout.OnOffsetChangedListener {
    lateinit var launcher: LauncherWrapper
    lateinit var binding: ActivityMediaBinding

    val bindingReady get() = ::binding.isInitialized
    val safeBinding get() = if (::binding.isInitialized) binding else null
    private val scope = lifecycleScope
    private val model: MediaDetailsViewModel by viewModels()
    var selected by mutableStateOf(0)
    private var showComments by mutableStateOf(false)
    private lateinit var navBar: ComposeView
    var anime = true
    private var adult = false
    lateinit var media: Media

    private val header = DetailHeaderState()
    private var titleVisible by mutableStateOf(false)
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) snackString(getString(R.string.notifications_permission_denied))
        }

    private var pendingImageKind: CustomMediaImages.Kind? = null
    private var pendingImageDialog: ImageViewDialog? = null
    private var imageLookup: kotlinx.coroutines.Job? = null
    private var applyMediaImages: (() -> Unit)? = null
    private val pickCustomImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val kind = pendingImageKind
            val dialog = pendingImageDialog
            pendingImageKind = null
            pendingImageDialog = null
            if (uri == null || kind == null || !::media.isInitialized) return@registerForActivityResult
            scope.launch {
                val ok = CustomMediaImages.save(
                    this@MediaDetailsActivity, media.id, kind, uri
                )
                if (ok) {
                    applyMediaImages?.invoke()
                    runCatching { dialog?.dismissAllowingStateLoss() }
                    snackString("Image updated")
                } else {
                    snackString("Couldn't use that image")
                }
            }
        }

    private var coverHandoffPending = false

    private fun loadCoverAfterTransition(url: String?) {
        var loaded = false
        val load = {
            if (!loaded) {
                loaded = true
                coverHandoffPending = false
                header.cover = url
            }
        }
        val transition = window.sharedElementEnterTransition
        if (transition == null) {
            load()
            return
        }
        transition.addListener(object : android.transition.Transition.TransitionListener {
            override fun onTransitionStart(t: android.transition.Transition) {}
            override fun onTransitionEnd(t: android.transition.Transition) {
                t.removeListener(this)
                load()
            }
            override fun onTransitionCancel(t: android.transition.Transition) {
                t.removeListener(this)
                load()
            }
            override fun onTransitionPause(t: android.transition.Transition) {}
            override fun onTransitionResume(t: android.transition.Transition) {}
        })
        binding.root.postDelayed({ load() }, 900)
    }

    private fun showImageViewer(kind: CustomMediaImages.Kind) {
        val isCover = kind == CustomMediaImages.Kind.COVER
        val title = getString(if (isCover) R.string.cover else R.string.banner, media.userPreferredName)
        val custom = CustomMediaImages.path(this, media.id, kind)
        val current = custom ?: if (isCover) media.cover else (media.banner ?: media.cover)
        val canCustomize = CustomMediaImages.canCustomize(media.id, media.cover, media.banner)
        ImageViewDialog.newInstance(
            this,
            title,
            current,
            if (canCustomize) { dialog ->
                pendingImageKind = kind
                pendingImageDialog = dialog
                pickCustomImage.launch("image/*")
            } else null,
            if (canCustomize && custom != null) { dialog ->
                CustomMediaImages.remove(this, media.id, kind)
                applyMediaImages?.invoke()
                dialog.dismissAllowingStateLoss()
                snackString("Original image restored")
            } else null
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::media.isInitialized && media.name != "No media found") {
            outState.putInt("saved_media_id", media.id)
            mediaCache.put(media.id, media)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launcher = LauncherWrapper(this, ActivityResultContracts.OpenDocumentTree())
        val savedId = savedInstanceState?.getInt("saved_media_id", -1)?.takeIf { it != -1 }
        val media: Media = intent.getSerialized("media")
            ?: savedId?.let { mediaCache.get(it) }
            ?: savedInstanceState?.getSerialized("saved_media")
            ?: mediaSingleton
            ?: emptyMedia()
        val id = intent.getIntExtra("mediaId", -1).takeIf { it != -1 }
            ?: savedId
            ?: -1
        if (id != -1 && media.name == "No media found") {
            lifecycleScope.launch {
                val fetched = withContext(Dispatchers.IO) { Anilist.query.getMedia(id) }
                setUpDetails(fetched ?: emptyMedia(), savedInstanceState)
            }
            return
        }
        setUpDetails(media, savedInstanceState)
    }

    private fun setUpLinkLight(media: Media) {
        if (!MalConfig.isConfigured || media.id <= 0 || media.format?.startsWith("LOCAL") == true) return
        if (PrefManager.getVal<Boolean>(PrefName.MalShowLight)) {
            val holder = LinkStateHolder(media.id)
            val isAnime = media.anime != null
            val title = media.userPreferredName
            val cover = media.cover.orEmpty()
            header.onLink = {
                TrackerListFragment.newInstance(media.id, isAnime, title, cover)
                    .show(supportFragmentManager, "tracker_list")
            }
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    holder.refresh()
                    holder.state.collect { header.link = it }
                }
            }
        }
    }

    private fun runMediaBackgroundChecks(media: Media) {
        if (media.id <= 0 || media.format?.startsWith("LOCAL") == true) return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                if (MalConfig.isConfigured) {
                    LinkActions.ensureChecked(media.id, media.userPreferredName)
                }
                ImageSourceResolver.ensureResolved(
                    media.id,
                    media.anime != null,
                    media.format,
                    media.cover,
                    media.banner,
                    media.idMAL
                )
            } catch (e: Exception) {
                Logger.log(e)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpDetails(initialMedia: Media, savedInstanceState: Bundle?) {
        var media = initialMedia
        this.media = media
        if (media.name == "No media found") {
            snackString(media.name)
            finish()
            return
        }
        intent.putExtra("media", media as java.io.Serializable)
        intent.putExtra("mediaId", media.id)
        mediaSingleton = null
        val coverHandoff = if (intent.getBooleanExtra("download", false)) MediaSingleton.bitmap else null
        renderTrace("Kiwami.details.theme") { ThemeManager(this).applyTheme(MediaSingleton.bitmap) }
        initActivity(this)
        MediaSingleton.bitmap = null

        binding = renderTrace("Kiwami.details.inflate") { ActivityMediaBinding.inflate(layoutInflater) }
        setContentView(binding.root)
        coverHandoffPending = coverHandoff != null
        val cards = MediaAdaptor(0, null, this)
        header.title = media.userPreferredName
        header.status = media.status.orEmpty()
        val incognito = PrefManager.getVal<Boolean>(PrefName.Incognito)
        val animate = PrefManager.getVal<Boolean>(PrefName.BannerAnimations)
        val speed = PrefManager.getVal<Float>(PrefName.AnimationSpeed)
        binding.mediaCover.setContent {
            KiwamiTheme { DetailCover(header, cards, coverHandoff) { showImageViewer(CustomMediaImages.Kind.COVER) } }
        }
        binding.mediaBannerHolder.setContent {
            KiwamiTheme {
                DetailBanner(header, cards, animate && !isCollapsed, speed) { showImageViewer(CustomMediaImages.Kind.BANNER) }
            }
        }
        binding.mediaCollapseContainer.setContent {
            KiwamiTheme { DetailHeader(header) { copyToClipboard(media.userPreferredName) } }
        }
        binding.mediaTitle.setContent {
            KiwamiTheme { DetailTitle(header.title, incognito, titleVisible) { copyToClipboard(media.userPreferredName) } }
        }
        binding.incognito.isVisible = incognito
        binding.incognito.setContent { KiwamiTheme { DetailTopAction(R.drawable.ic_incognito_24, null) } }
        screenWidth = resources.displayMetrics.widthPixels.toFloat()
        navBar = binding.mediaBottomBar

        supportFragmentManager.addOnBackStackChangedListener {
            syncExtensionPrefsUi()
        }


        binding.mediaBottomBarContainer?.setPadding(0, 0, 0, navBarHeight)

        AndroidBug5497Workaround.assistActivity(this) { keyboardVisible ->
            navBar.visibility = if (keyboardVisible) View.GONE else View.VISIBLE
        }
        val density = resources.displayMetrics.density
        val coverTop = ((statusBarHeight + 58 * density) * 1.5f).toInt()
        binding.mediaCollapseContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = coverTop }
        binding.mediaBannerHolder.updateLayoutParams { height = coverTop + (72 * density).toInt() }
        binding.mediaAppBar.apply {
            background = android.graphics.drawable.ColorDrawable(getThemeColor(android.R.attr.colorBackground))
            setLiftOnScroll(false)
            stateListAnimator = null
            elevation = 0f
            translationZ = 0f
        }
        binding.mediaAppBar.setStatusBarForeground(null)
        binding.mediaAppBar.backgroundTintList = null
        run {
            val bg = getThemeColor(android.R.attr.colorBackground)
            binding.mediaBarBackdrop.setBackgroundColor(bg)
            (binding.mediaBarBackdrop.layoutParams as FrameLayout.LayoutParams).topMargin = -statusBarHeight
            (binding.mediaBarBackdrop.parent as ViewGroup).clipChildren = false
            (binding.mediaBarBackdrop.parent.parent as ViewGroup).clipChildren = false
        }
        binding.mediaCollapsing.contentScrim = null
        binding.mediaCollapsing.statusBarScrim = null
        binding.mediaClose.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin += statusBarHeight }
        binding.mediaHome.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin += statusBarHeight }
        binding.incognito.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin += statusBarHeight }
        binding.mediaCollapsing.minimumHeight = statusBarHeight + (64 * density).toInt()


        mMaxScrollSize = binding.mediaAppBar.totalScrollRange
        binding.mediaAppBar.addOnOffsetChangedListener(this)

        binding.mediaHome.setContent {
            KiwamiTheme {
                DetailTopAction(R.drawable.ic_round_home_24, getString(R.string.home)) {
                    startActivity(Intent(this@MediaDetailsActivity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra("goToHome", true)
                    })
                    finish()
                }
            }
        }
        binding.mediaClose.setContent {
            KiwamiTheme {
                DetailTopAction(R.drawable.ic_round_close_24, getString(R.string.close)) {
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        val viewPager = binding.mediaViewPager
        if (media.cameFromContinue || intent.getBooleanExtra("download", false) ||
            intent.getBooleanExtra("forceContinue", false) ||
            intent.hasExtra("FRAGMENT_TO_LOAD") || savedInstanceState != null
        ) {
            viewPager.offscreenPageLimit = 2
        }
        viewPager.isUserInputEnabled = false
        viewPager.setPageTransformer(TabPageTransformer())


        val isDownload = intent.getBooleanExtra("download", false)
        if (isDownload) {
            MediaDetailsViewModel.startDownloadSession(media.id)
        } else {
            MediaDetailsViewModel.endDownloadSession(media.id)
        }
        media.selected = renderTrace("Kiwami.details.selection") { model.loadSelected(media, isDownload) }

        applyMediaImages = {
            imageLookup?.cancel()
            val id = media.id
            imageLookup = lifecycleScope.launch {
                val (customCover, customBanner) = withContext(Dispatchers.IO) {
                    val context = applicationContext
                    CustomMediaImages.path(context, id, CustomMediaImages.Kind.COVER) to
                        CustomMediaImages.path(context, id, CustomMediaImages.Kind.BANNER)
                }
                if (isFinishing || media.id != id) return@launch
                val coverUrl = customCover ?: media.cover
                if (coverHandoffPending) {
                    loadCoverAfterTransition(coverUrl)
                } else {
                    header.cover = coverUrl
                }
                header.banner = customBanner ?: media.banner
                header.version++
            }
        }
        applyMediaImages?.invoke()
        MediaNameFetch.cacheMedia(
            media.id,
            media.userPreferredName,
            media.cover ?: "",
            "#222222"
        )
        setUpLinkLight(media)
        runMediaBackgroundChecks(media)

        var isFavSyncRunning = false
        var savingFavorite = false
        var savingSubscription = false
        fun syncMediaFavStateIfNeeded() {
            if (Anilist.userid == null || media.isFav || isFavSyncRunning || savingFavorite) return
            val target = media
            isFavSyncRunning = true
            scope.launch {
                try {
                    val favType = if (media.anime != null) {
                        nox.kiwami.connections.anilist.AnilistMutations.FavType.ANIME
                    } else {
                        nox.kiwami.connections.anilist.AnilistMutations.FavType.MANGA
                    }
                    val isUserFav = withContext(Dispatchers.IO) {
                        Anilist.query.isUserFav(favType, media.id)
                    }
                    if (isUserFav && media === target && !savingFavorite) {
                        media.isFav = true
                        header.favorite = true
                    }
                } finally {
                    isFavSyncRunning = false
                }
            }
        }

        fun statusLabel(userStatus: String): CharSequence {
            val showCount = when (media.userStatus) {
                "CURRENT", "REPEATING", "PAUSED", "DROPPED" -> true
                else -> false
            }
            if (!showCount) return userStatus
            val total = (if (media.anime != null) media.anime!!.totalEpisodes
            else media.manga?.totalChapters)?.toString() ?: "~"
            return "$userStatus  \u2022  ${media.userProgress ?: 0} | $total"
        }

        fun progress() {
            val statuses: Array<String> = resources.getStringArray(R.array.status)
            val statusStrings =
                if (media.manga == null) resources.getStringArray(R.array.status_anime) else resources.getStringArray(
                    R.array.status_manga
                )
            val userStatus =
                if (media.userStatus != null) statusStrings[statuses.indexOf(media.userStatus).coerceAtLeast(0)] else statusStrings[0]

            if (media.userStatus != null) {
                header.list = statusLabel(userStatus).toString()
            } else {
                header.list = getString(R.string.add_list)
            }
            header.onList = {
                if (TrackerAccounts.canSaveProgress) {
                    if (supportFragmentManager.findFragmentByTag("dialog") == null)
                        MediaListDialogFragment().show(supportFragmentManager, "dialog")
                } else snackString(getString(TrackerAccounts.notConnectedMessage))
            }
            header.onReset = {
                PrefManager.setCustomVal(
                    "${media.id}_progressDialog",
                    true,
                )
                snackString(getString(R.string.auto_update_reset))
            }
        }
        progress()

        model.getDetailsOutdated().observe(this) { outdated ->
            if (outdated == true) {
                model.clearDetailsOutdated()
                com.google.android.material.snackbar.Snackbar.make(
                    binding.root,
                    "Info on this page is outdated",
                    com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE
                ).setAction("Refresh") {
                    Refresh.activity[this.hashCode()]?.postValue(true)
                }.show()
            }
        }

        model.getMedia().observe(this) {
            if (it != null) {
                val oldId = media.id
                media = it

                if (media.format?.startsWith("LOCAL") == true) {
                    header.onMap = {
                        val isAnime = media.anime != null
                        val isNovel = media.format == "LOCAL_NOVEL"
                        val folderName = media.folderName ?: media.name ?: media.nameRomaji
                        val dialog = LocalMappingSearchDialog.newInstance(
                            folderName = folderName,
                            isAnime = isAnime,
                            isNovel = isNovel
                        ) { _ ->
                            val updatedMedia = media.copy(id = 0)
                            model.loading = false
                            model.loadMedia(updatedMedia)
                        }
                        dialog.show(supportFragmentManager, "localMapping")
                    }
                }

                this.media = media
                header.mapping = media.format?.startsWith("LOCAL") == true
                header.title = media.userPreferredName
                header.status = media.status.orEmpty()
                header.favorite = if (Anilist.userid != null) media.isFav else null
                header.subscribed = nox.kiwami.notifications.subscription.SubscriptionHelper
                    .getSubscriptions().containsKey(media.id)
                header.onFavorite = {
                    if (!savingFavorite && Anilist.userid != null) {
                        savingFavorite = true
                        val target = media
                        target.isFav = !target.isFav
                        header.favorite = target.isFav
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    Anilist.mutation.toggleFav(target.anime != null, target.id)
                                    Refresh.all()
                                }
                            } finally {
                                savingFavorite = false
                            }
                        }
                    }
                }
                header.onNotify = {
                    if (!savingSubscription) {
                        savingSubscription = true
                        val target = media
                        val enabled = header.subscribed != true
                        header.subscribed = enabled
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    nox.kiwami.notifications.subscription.SubscriptionHelper.saveSubscription(target, enabled)
                                }
                                onNotifyToggled(target, enabled)
                            } finally {
                                savingSubscription = false
                            }
                        }
                    }
                }
                syncMediaFavStateIfNeeded()
                header.onCover = { openLinkInBrowser(media.shareLink) }

                if (oldId == 0 && media.id != 0) {
                    if (media.format?.startsWith("LOCAL") == true) {
                        applyMediaImages?.invoke()
                    }
                }
                progress()
            }
        }
        adult = media.isAdult
        if (media.anime != null) {
            viewPager.adapter =
                ViewPagerAdapter(
                    supportFragmentManager,
                    lifecycle,
                    SupportedMedia.ANIME,
                    media,
                    intent.getIntExtra("commentId", -1)
                )
        } else if (media.manga != null) {
            viewPager.adapter = ViewPagerAdapter(
                supportFragmentManager,
                lifecycle,
                if (media.format == "NOVEL" || media.format == "LOCAL_NOVEL" || media.format == "LIGHT_NOVEL") SupportedMedia.NOVEL else SupportedMedia.MANGA,
                media,
                intent.getIntExtra("commentId", -1)
            )
            anime = false
        }
        selected = 0
        applyCollapseProgress(0f)

        showComments = PrefManager.getVal<Int>(PrefName.CommentsEnabled) != 2
        if (model.continueMedia == null && media.cameFromContinue) {
            model.continueMedia = !TrackerList.isActive() &&
                (intent.getBooleanExtra("forceContinue", false) ||
                    PrefManager.getVal(PrefName.ContinueMedia))
        }
        if (intent.getStringExtra("FRAGMENT_TO_LOAD") != null && PrefManager.getVal<Int>(PrefName.CommentsEnabled) == 1) selected = 2
        if (viewPager.currentItem != selected) viewPager.post {
            viewPager.setCurrentItem(selected, false)
        }
        binding.commentInputLayout.isVisible = selected == 2 && CommentsAPI.commentsEnabled

        if (selected == 2 && (PrefManager.getVal<Int>(PrefName.CommentsEnabled) != 1)) {
            selected = 1
        }
        navBar.setContent {
            KiwamiTheme {
                DetailsTabs(anime, media.format, showComments, selected) { newIndex ->
                    if (selected == newIndex) return@DetailsTabs
                    if (newIndex != 0 && viewPager.offscreenPageLimit < 1) {
                        viewPager.offscreenPageLimit = 1
                    }
                    selected = newIndex
                    binding.commentInputLayout.isVisible = selected == 2 && CommentsAPI.commentsEnabled
                    viewPager.switchTabSmoothly(selected)
                    val sel = model.loadSelected(media, isDownload)
                    sel.window = selected
                    model.saveSelected(media.id, sel)
                }
            }
        }

        var initialLoadDone = false
        val live = Refresh.activity.getOrPut(this.hashCode()) { MutableLiveData(true) }
        live.observe(this) {
            if (it) {
                val isRefresh = initialLoadDone
                initialLoadDone = true
                scope.launch(Dispatchers.IO) {
                    model.loadMedia(media, bypassMemory = isRefresh, downloaded = isDownload)
                    live.postValue(false)
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::navBar.isInitialized) return
        val rightMargin = if (resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        ) navBarHeight else 0
        val bottomMargin = if (resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        ) 0 else navBarHeight
        val params: ViewGroup.MarginLayoutParams =
            navBar.layoutParams as ViewGroup.MarginLayoutParams
        params.updateMargins(right = rightMargin, bottom = bottomMargin)
    }

    private fun onNotifyToggled(media: Media, enabled: Boolean) {
        if (!enabled) {
            snackString(getString(R.string.unsubscribed_notification))
            return
        }
        if (!nox.kiwami.hasNotificationPermission(this) &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!nox.kiwami.notifications.airing.AiringAlarmScheduler.canScheduleExact(this) &&
            !PrefManager.getCustomVal("exact_alarm_prompted", false)
        ) {
            PrefManager.setCustomVal("exact_alarm_prompted", true)
            try {
                startActivity(
                    Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(android.net.Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {}
        }
        val airingAt = media.anime?.nextAiringEpisodeTime
        val next = media.anime?.nextAiringEpisode
        snackString(
            when {
                media.anime == null -> getString(R.string.chapter_alert_enabled)
                airingAt != null && next != null ->
                    getString(R.string.episode_alert_enabled, next + 1)

                else -> getString(R.string.episode_alert_enabled_unscheduled)
            }
        )
    }

    override fun onResume() {
        super.onResume()
        if (!::binding.isInitialized) return
        if (::media.isInitialized) {
            if (header.subscribed != null) header.subscribed =
                nox.kiwami.notifications.subscription.SubscriptionHelper.getSubscriptions().containsKey(media.id)
        }
        syncExtensionPrefsUi()
        binding.root.requestLayout()
    }

    private fun syncExtensionPrefsUi() {
        if (!::binding.isInitialized) return
        val hasExtFragment =
            supportFragmentManager.findFragmentById(R.id.fragmentExtensionsContainer) != null

        binding.fragmentExtensionsContainer.isVisible = hasExtFragment
        binding.mediaAppBar.isVisible = !hasExtFragment
        binding.mediaViewPager.isVisible = !hasExtFragment
        binding.mediaCover.isVisible = !hasExtFragment
        binding.mediaClose.isVisible = !hasExtFragment
        binding.commentInputLayout.isVisible = !hasExtFragment && selected == 2 && CommentsAPI.commentsEnabled
        if (::navBar.isInitialized) {
            navBar.isVisible = !hasExtFragment
        }
    }

    fun leaveCommentsTab() {
        if (!::navBar.isInitialized) return
        selected = 1
        binding.commentInputLayout.isVisible = false
        binding.mediaViewPager.switchTabSmoothly(1)
    }

    fun removeCommentsTab() {
        leaveCommentsTab()
        showComments = false
    }

    private enum class SupportedMedia {
        ANIME, MANGA, NOVEL
    }

    private class ViewPagerAdapter(
        fragmentManager: FragmentManager,
        lifecycle: Lifecycle,
        private val mediaType: SupportedMedia,
        private val media: Media,
        private val commentId: Int
    ) :
        FragmentStateAdapter(fragmentManager, lifecycle) {

        override fun getItemCount(): Int = if (PrefManager.getVal<Int>(PrefName.CommentsEnabled) != 2) 3 else 2

        override fun createFragment(position: Int): Fragment = when (position) {
            0 -> MediaInfoFragment()
            1 -> when (mediaType) {
                SupportedMedia.ANIME -> AnimeWatchFragment()
                SupportedMedia.MANGA -> MangaReadFragment()
                SupportedMedia.NOVEL -> if (TrackerList.isActive()) MangaReadFragment() else NovelReadFragment()
            }

            2 -> {
                if (PrefManager.getVal<Int>(PrefName.CommentsEnabled) != 2) {
                    val fragment = CommentsFragment()
                    val bundle = Bundle()
                    bundle.putInt("mediaId", media.id)
                    bundle.putString("mediaName", media.mainName())
                    bundle.putString("mediaFormat", media.format)
                    if (commentId != -1) bundle.putInt("commentId", commentId)
                    fragment.arguments = bundle
                    fragment
                } else {
                    MediaInfoFragment()
                }
            }

            else -> MediaInfoFragment()
        }
    }

    private var isCollapsed by mutableStateOf(false)
    private var mMaxScrollSize = 0

    private var screenWidth: Float = 0f

    override fun onOffsetChanged(appBar: AppBarLayout, i: Int) {
        if (!::binding.isInitialized) return
        val range = appBar.totalScrollRange
        if (range <= 0) return
        val t = (abs(i).toFloat() / range).coerceIn(0f, 1f)

        binding.mediaCover.visibility =
            if (binding.mediaCover.scaleX == 0f) View.GONE else View.VISIBLE
        applyCollapseProgress(t)

        val percentage = abs(i) * 100 / range
        if (percentage >= 1 && model.scrolledToTop.value != false) model.scrolledToTop.postValue(false)
        if (percentage == 0 && model.scrolledToTop.value != true) model.scrolledToTop.postValue(true)
    }

    private fun applyCollapseProgress(t: Float) {
        val slideP = (t * 1.6f).coerceIn(0f, 1f)
        val labelP = ((t - 0.5f) * 2f).coerceIn(0f, 1f)
        val slideX = -screenWidth * slideP
        val slideAlpha = 1f - slideP

        binding.mediaCollapseContainer.translationX = slideX
        binding.mediaCollapseContainer.alpha = slideAlpha
        binding.mediaCover.translationX = slideX
        binding.mediaCover.alpha = slideAlpha
        binding.mediaBannerHolder.alpha = 1f - slideP
        binding.mediaBarBackdrop.alpha = labelP

        val title = binding.mediaTitle
        title.alpha = labelP
        title.translationX = 48f * resources.displayMetrics.density * (1f - labelP)
        titleVisible = labelP > 0f
        isCollapsed = slideP >= 1f
    }

    override fun onProvideAssistContent(outContent: android.app.assist.AssistContent?) {
        super.onProvideAssistContent(outContent)
        outContent?.intent = null
    }

    override fun onDestroy() {
        super.onDestroy()
        Refresh.activity.remove(this.hashCode())
        if (isFinishing && ::media.isInitialized) {
            MediaDetailsViewModel.endDownloadSession(media.id)
        }
        mediaSingleton = null
        MediaSingleton.bitmap = null
        MediaSingleton.media = null
        if (::binding.isInitialized) {
            binding.mediaViewPager.adapter = null
        }
    }

    companion object {
        var mediaSingleton: Media? = null
        private val mediaCache = android.util.LruCache<Int, Media>(10)
    }
}
