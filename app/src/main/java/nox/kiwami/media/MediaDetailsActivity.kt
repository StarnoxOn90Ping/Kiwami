package nox.kiwami.media

import androidx.fragment.app.Fragment
import androidx.compose.runtime.Composable
import nox.kiwami.media.MediaDetailsActivity.Companion.mediaSingleton
import nox.kiwami.util.renderTrace
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.connections.tracking.TrackerAccounts
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import nox.kiwami.MainActivity
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.links.LinkActions
import nox.kiwami.connections.links.TrackerListFragment
import nox.kiwami.connections.links.LinkStateHolder
import nox.kiwami.connections.mal.MalConfig
import nox.kiwami.media.images.ImageSourceResolver
import nox.kiwami.util.Logger
import nox.kiwami.copyToClipboard
import nox.kiwami.initActivity
import nox.kiwami.media.anime.AnimeWatchFragment
import nox.kiwami.media.comments.CommentsFragment
import nox.kiwami.notifications.comment.MediaNameFetch
import nox.kiwami.media.manga.MangaReadFragment
import nox.kiwami.media.novel.NovelReadFragment
import nox.kiwami.openLinkInBrowser
import nox.kiwami.ui.ImageViewDialog
import nox.kiwami.util.getSerialized
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.LauncherWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import nox.kiwami.ui.theme.KiwamiTheme


internal const val DETAIL_SESSION = "kiwami.details"

internal fun Fragment.detailModel(): Lazy<MediaDetailsViewModel> = viewModels(ownerProducer = {
    requireActivity().supportFragmentManager.findFragmentByTag(DETAIL_SESSION) as? DetailSession
        ?: requireActivity()
})

class MediaDetailsActivity : AppCompatActivity() {
    private lateinit var session: DetailSession
    val media get() = session.media

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderTrace("Kiwami.details.theme") { ThemeManager(this).applyTheme(MediaSingleton.bitmap) }
        initActivity(this)
        val root = ComposeView(this)
        setContentView(root)
        session = supportFragmentManager.findFragmentByTag(DETAIL_SESSION) as? DetailSession
            ?: DetailSession().also {
                supportFragmentManager.beginTransaction().add(it, DETAIL_SESSION).commitNow()
            }
        root.setContent { KiwamiTheme { session.Render() } }
    }

    override fun onProvideAssistContent(outContent: android.app.assist.AssistContent?) {
        super.onProvideAssistContent(outContent)
        outContent?.intent = null
    }

    companion object {
        var mediaSingleton: Media? = null
    }
}

class DetailSession : Fragment() {
    private val host get() = requireActivity() as AppCompatActivity
    @Suppress("DEPRECATION")
    private val intent get() = arguments?.getParcelable<Intent>("destination") ?: host.intent
    private var content by mutableStateOf<@Composable () -> Unit>({})

    @Composable
    internal fun Render() {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.lifecycle.compose.LocalLifecycleOwner provides this
        ) { content() }
    }

    lateinit var launcher: LauncherWrapper
    private val pages = androidx.compose.runtime.mutableStateMapOf<Int, DetailPage>()
    private val scope get() = lifecycleScope
    private val model: MediaDetailsViewModel by viewModels()
    var selected by mutableStateOf(0)
    private var showComments by mutableStateOf(false)
    var anime = true
    private var adult = false
    lateinit var media: Media

    private val header = DetailHeaderState()
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) snackString(getString(R.string.notifications_permission_denied))
        }

    private var pendingImageKind: CustomMediaImages.Kind? = null
    private var pendingImageDialog: ImageViewDialog? = null
    private var imageLookup: kotlinx.coroutines.Job? = null
    private var applyMediaImages: ((Boolean) -> Unit)? = null
    private val pickCustomImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val kind = pendingImageKind
            val dialog = pendingImageDialog
            pendingImageKind = null
            pendingImageDialog = null
            if (uri == null || kind == null || !::media.isInitialized) return@registerForActivityResult
            scope.launch {
                val ok = CustomMediaImages.save(
                    host, media.id, kind, uri
                )
                if (ok) {
                    applyMediaImages?.invoke(true)
                    runCatching { dialog?.dismissAllowingStateLoss() }
                    snackString("Image updated")
                } else {
                    snackString("Couldn't use that image")
                }
            }
        }

    private fun showImageViewer(kind: CustomMediaImages.Kind) {
        val isCover = kind == CustomMediaImages.Kind.COVER
        val title = getString(if (isCover) R.string.cover else R.string.banner, media.userPreferredName)
        val custom = CustomMediaImages.path(host, media.id, kind)
        val current = custom ?: if (isCover) media.cover else (media.banner ?: media.cover)
        val canCustomize = CustomMediaImages.canCustomize(media.id, media.cover, media.banner)
        ImageViewDialog.newInstance(
            host,
            title,
            current,
            if (canCustomize) { dialog ->
                pendingImageKind = kind
                pendingImageDialog = dialog
                pickCustomImage.launch("image/*")
            } else null,
            if (canCustomize && custom != null) { dialog ->
                CustomMediaImages.remove(host, media.id, kind)
                applyMediaImages?.invoke(true)
                dialog.dismissAllowingStateLoss()
                snackString("Original image restored")
            } else null
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::media.isInitialized && media.name != "No media found") {
            outState.putInt("saved_media_id", media.id)
            outState.putInt("details_page", selected)
            mediaCache.put(media.id, media)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launcher = LauncherWrapper(host, ActivityResultContracts.OpenDocumentTree(), this)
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
                    .show(childFragmentManager, "tracker_list")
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
            host.onBackPressedDispatcher.onBackPressed()
            return
        }
        if (host is MediaDetailsActivity) intent.putExtra("media", media as java.io.Serializable)
        intent.putExtra("mediaId", media.id)
        mediaSingleton = null
        val main = host as? MainActivity
        val entrance = main?.let { nox.kiwami.bottomBarOrNull?.layer }
        val coverHandoff = if (intent.getBooleanExtra("download", false)) MediaSingleton.bitmap else entrance?.preview
        MediaSingleton.bitmap = null
        val cards = MediaCardActions(host, 0)
        header.cover = media.cover
        header.banner = media.banner
        header.title = media.userPreferredName
        header.status = media.status.orEmpty()
        val incognito = PrefManager.getVal<Boolean>(PrefName.Incognito)
        val animate = PrefManager.getVal<Boolean>(PrefName.BannerAnimations)
        val speed = PrefManager.getVal<Float>(PrefName.AnimationSpeed)
        val isDownload = intent.getBooleanExtra("download", false)
        if (isDownload) {
            MediaDetailsViewModel.startDownloadSession(media.id)
        } else {
            MediaDetailsViewModel.endDownloadSession(media.id)
        }
        media.selected = renderTrace("Kiwami.details.selection") { model.loadSelected(media, isDownload) }

        applyMediaImages = { forceReload ->
            imageLookup?.cancel()
            val id = media.id
            imageLookup = lifecycleScope.launch {
                val (customCover, customBanner) = withContext(Dispatchers.IO) {
                    CustomMediaImages.indexedPath(id, CustomMediaImages.Kind.COVER) to
                        CustomMediaImages.indexedPath(id, CustomMediaImages.Kind.BANNER)
                }
                if (!isAdded || host.isFinishing || media.id != id) return@launch
                val coverUrl = customCover ?: media.cover
                header.cover = coverUrl
                header.banner = customBanner ?: media.banner
                if (forceReload) header.version++
            }
        }
        applyMediaImages?.invoke(false)
        lifecycleScope.launch(Dispatchers.IO) {
            MediaNameFetch.cacheMedia(initialMedia.id, initialMedia.userPreferredName, initialMedia.cover.orEmpty())
        }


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
                    if (childFragmentManager.findFragmentByTag("dialog") == null)
                        MediaListDialogFragment().show(childFragmentManager, "dialog")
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
                    host.findViewById<android.view.View>(android.R.id.content),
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
                        dialog.show(childFragmentManager, "localMapping")
                    }
                }

                this.media = media
                header.mapping = media.format?.startsWith("LOCAL") == true
                header.title = media.userPreferredName
                header.status = media.status.orEmpty()
                header.favorite = if (Anilist.userid != null) media.isFav else null
                val targetId = media.id
                scope.launch {
                    val subscribed = withContext(Dispatchers.IO) {
                        nox.kiwami.notifications.subscription.SubscriptionHelper.getSubscriptions().containsKey(targetId)
                    }
                    if (media.id == targetId && !savingSubscription) header.subscribed = subscribed
                }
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
                        applyMediaImages?.invoke(true)
                    }
                }
                progress()
            }
        }
        adult = media.isAdult
        anime = media.anime != null
        showComments = PrefManager.getVal<Int>(PrefName.CommentsEnabled) != 2
        if (model.continueMedia == null && media.cameFromContinue) {
            model.continueMedia = !TrackerList.isActive() &&
                (intent.getBooleanExtra("forceContinue", false) ||
                    PrefManager.getVal(PrefName.ContinueMedia))
        }
        val requested = savedInstanceState?.getInt("details_page")
            ?: if (intent.hasExtra("FRAGMENT_TO_LOAD") && PrefManager.getVal<Int>(PrefName.CommentsEnabled) == 1) 2 else 0
        selected = requested.coerceIn(0, if (showComments) 2 else 1)
        val preload = media.cameFromContinue || isDownload || intent.getBooleanExtra("forceContinue", false)
        if (entrance == null || entrance.progress == 1f) {
            activatePage(selected, preload)
            setUpLinkLight(media)
            runMediaBackgroundChecks(media)
        } else {
            lifecycleScope.launch {
                entrance.awaitOpen()
                awaitFrame()
                if (pages.isEmpty()) activatePage(selected, preload)
                awaitFrame()
                setUpLinkLight(media)
                awaitFrame()
                runMediaBackgroundChecks(media)
            }
        }
        val themedHost = entrance?.preview?.let { main?.panelThemes?.detailContext(it) }
        content = {
            KiwamiTheme(themedHost ?: host) {
                DetailScreen(header, cards, coverHandoff, anime, media.format, selected, showComments,
                    pages, incognito, animate, speed,
                    onHome = {
                        if (host is MainActivity) host.onBackPressedDispatcher.onBackPressed() else {
                            startActivity(Intent(host, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra("goToHome", true)
                            })
                            host.finish()
                        }
                    },
                    onClose = { host.onBackPressedDispatcher.onBackPressed() },
                    copy = { copyToClipboard(media.userPreferredName) },
                    cover = { showImageViewer(CustomMediaImages.Kind.COVER) },
                    banner = { showImageViewer(CustomMediaImages.Kind.BANNER) },
                    select = { index ->
                        if (index != selected && !childFragmentManager.isStateSaved) {
                            activatePage(index)
                            val sel = model.loadSelected(media, isDownload)
                            sel.window = selected
                            model.saveSelected(media.id, sel)
                        }
                    },
                    onTop = { top -> if (model.scrolledToTop.value != top) model.scrolledToTop.value = top })
            }
        }

        var initialLoadDone = false
        val live = Refresh.activity.getOrPut(this.hashCode()) { MutableLiveData(true) }
        live.observe(this) {
            if (it) {
                val isRefresh = initialLoadDone
                initialLoadDone = true
                val request = media
                scope.launch(Dispatchers.IO) {
                    if (!isRefresh) entrance?.awaitReveal()
                    model.loadMedia(request, bypassMemory = isRefresh, downloaded = isDownload)
                    live.postValue(false)
                }
            }
        }
    }

    private fun onNotifyToggled(media: Media, enabled: Boolean) {
        if (!enabled) {
            snackString(getString(R.string.unsubscribed_notification))
            return
        }
        if (!nox.kiwami.hasNotificationPermission(host) &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!nox.kiwami.notifications.airing.AiringAlarmScheduler.canScheduleExact(host) &&
            !PrefManager.getCustomVal("exact_alarm_prompted", false)
        ) {
            PrefManager.setCustomVal("exact_alarm_prompted", true)
            try {
                startActivity(
                    Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(android.net.Uri.parse("package:${host.packageName}"))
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
        if (::media.isInitialized) {
            if (header.subscribed != null) header.subscribed =
                nox.kiwami.notifications.subscription.SubscriptionHelper.getSubscriptions().containsKey(media.id)
        }
    }

    private fun activatePage(index: Int, preload: Boolean = false) {
        val manager = childFragmentManager
        if (manager.isStateSaved || manager.isDestroyed) return
        val transaction = manager.beginTransaction()
        for (position in 0..2) {
            val tag = "detail_page_$position"
            val existing = manager.findFragmentByTag(tag) as? DetailPage
            if (existing == null && position != 0 && position != index && !(position == 1 && (preload || index == 2))) continue
            val page = existing ?: when (position) {
                0 -> MediaInfoFragment()
                1 -> when {
                    anime -> AnimeWatchFragment()
                    media.format in listOf("NOVEL", "LOCAL_NOVEL", "LIGHT_NOVEL") && !TrackerList.isActive() -> NovelReadFragment()
                    else -> MangaReadFragment()
                }
                else -> CommentsFragment().apply {
                    arguments = Bundle().apply {
                        putInt("mediaId", media.id)
                        putString("mediaName", media.mainName())
                        putString("mediaFormat", media.format)
                        putInt("commentId", intent.getIntExtra("commentId", -1))
                    }
                }
            }
            if (existing == null) transaction.add(page, tag)
            transaction.setMaxLifecycle(page, if (position == index) Lifecycle.State.RESUMED else Lifecycle.State.STARTED)
            pages[position] = page
        }
        selected = index
        renderTrace("Kiwami.details.page") { transaction.commitNow() }
    }

    fun leaveCommentsTab() {
        activatePage(1)
    }

    fun removeCommentsTab() {
        leaveCommentsTab()
        showComments = false
    }

    override fun onDestroy() {
        super.onDestroy()
        Refresh.activity.remove(this.hashCode())
        if ((isRemoving || activity?.isFinishing == true) && ::media.isInitialized) {
            MediaDetailsViewModel.endDownloadSession(media.id)
        }
        mediaSingleton = null
        MediaSingleton.bitmap = null
        MediaSingleton.media = null
    }

    companion object {
        private val mediaCache = android.util.LruCache<Int, Media>(10)
    }
}
