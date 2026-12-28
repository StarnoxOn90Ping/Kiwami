package nox.kiwami.home

import android.content.Intent
import androidx.compose.runtime.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.home.continuebar.LastPlayed
import nox.kiwami.home.continuebar.QuickLaunchActivity
import nox.kiwami.home.pill.InfoPillController
import nox.kiwami.home.status.StatusActivity
import nox.kiwami.home.status.sortUserStatusList
import nox.kiwami.home.streak.StreakLines
import nox.kiwami.home.streak.StreakManager
import nox.kiwami.media.Media
import nox.kiwami.media.LocalProgress
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.profile.ProfileActivity
import nox.kiwami.profile.User
import nox.kiwami.settings.SettingsDialogFragment
import nox.kiwami.settings.profile.LocalProfileImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefManager.asLiveBool
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.util.ActivityMarkdownCreator
import java.io.Serializable

internal data class ContinueItem(
    val media: Media,
    val cover: String?,
    val banner: String?,
    val number: Int?,
    val total: Int?,
    val position: LocalProgress.Position?
)

internal class HomeHeaderState(
    private val activity: FragmentActivity,
    private val owner: LifecycleOwner,
    private val model: AnilistHomeViewModel,
    val openList: (Boolean) -> Unit
) {
    val ownerActivity get() = activity
    val pill = InfoPillController(activity, owner, model)
    private val lines = StreakLines(activity)
    var streak by mutableStateOf(StreakManager.snapshot())
    var message by mutableStateOf(lines.pickLine(streak))
    var avatar by mutableStateOf<String?>(null)
    var banner by mutableStateOf<String?>(null)
    var avatarVersion by mutableLongStateOf(0L)
    var bannerVersion by mutableLongStateOf(0L)
    var unread by mutableIntStateOf(0)
    var trackingOnly by mutableStateOf(true)
    var showLists by mutableStateOf(false)
    var listImages by mutableStateOf<List<String?>>(emptyList())
    var recent by mutableStateOf<List<ContinueItem>>(emptyList())
    var counts by mutableStateOf(0 to 0)
    var username by mutableStateOf<String?>(null)
    var entry by mutableStateOf<LastPlayed.Entry?>(null)
    var stories by mutableStateOf<ArrayList<User>?>(null, neverEqualPolicy())
    var seen by mutableStateOf<Set<String>>(emptySet())
    var logos by mutableStateOf(true)
    var bannerMotion by mutableStateOf(true)
    var animationSpeed by mutableFloatStateOf(1f)
    var social by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var uploadCount by mutableIntStateOf(0)
    private var profileJob: Job? = null
    private var slotJob: Job? = null
    private var requestedMal = false
    private var returned = false
    var introPlayed = false

    init {
        pill.start()
        model.getListImages().observe(owner) { listImages = it.orEmpty().toList() }
        model.getUserStatus().observe(owner) { if (it != null) updateStories(it) }
        PrefManager.getLiveVal(PrefName.RefreshStatus, false).asLiveBool().observe(owner) {
            model.getUserStatus().value?.let(::updateStories)
        }
        model.getAnimeContinue().observe(owner) { updateSlot() }
        model.getMangaContinue().observe(owner) { updateSlot() }
        model.homeSettled.observe(owner) { updateSlot() }
    }

    private fun updateStories(users: List<User>) {
        seen = PrefManager.getCustomVal<Set<String>>("activities", emptySet()).toSet()
        stories = sortUserStatusList(users.distinctBy { it.id })
    }

    fun updateSlot() {
        val layout = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout)
        social = layout.getOrElse(7) { true } && TrackerAccounts.anilistConnected
        val anime = model.getAnimeContinue().value.orEmpty().toList()
        val manga = model.getMangaContinue().value.orEmpty().toList()
        counts = anime.size to manga.size
        slotJob?.cancel()
        if (!layout.getOrElse(9) { true }) {
            recent = emptyList()
            entry = null
            return
        }
        slotJob = owner.lifecycleScope.launch {
            val (last, rows) = withContext(Dispatchers.IO) {
                val last = LastPlayed.get() ?: LastPlayed.backfill(anime, manga)
                val all = (anime + manga).filter { it.id >= 0 }.sortedByDescending { it.userUpdatedAt ?: 0L }
                val first = last?.let { saved ->
                    all.firstOrNull { it.id == saved.mediaId && (it.anime != null) == saved.anime }
                        ?: saved.toMedia()
                }
                val items = (listOfNotNull(first) + all).distinctBy { it.id to (it.anime != null) }
                    .take(3).mapIndexed { index, media ->
                        val saved = last?.takeIf { index == 0 }
                        val total = (media.anime?.totalEpisodes ?: media.manga?.totalChapters ?: saved?.last)
                            ?.takeIf { it > 0 }
                        val number = saved?.shownNumber() ?: media.userProgress?.let {
                            (it + 1).coerceAtMost(total ?: Int.MAX_VALUE)
                        }
                        val key = saved?.takeIf { it.number?.toInt() == number }?.key ?: number?.toString()
                        val position = key?.let { LocalProgress.position(media.id, it) }
                            ?.takeIf { it.current in 1L..it.total && it.total != Long.MAX_VALUE }
                        val cover = CustomMediaImages.indexedPath(media.id, CustomMediaImages.Kind.COVER)
                            ?: media.cover?.takeIf { it.isNotBlank() } ?: saved?.cover
                        val banner = CustomMediaImages.indexedPath(media.id, CustomMediaImages.Kind.BANNER)
                            ?: media.banner?.takeIf { it.isNotBlank() } ?: saved?.banner
                        ContinueItem(media, cover, banner?.takeUnless { it == cover }, number, total, position)
                    }
                last to items
            }
            entry = last
            recent = rows
        }
    }

    fun refresh(returning: Boolean = false) {
        logos = PrefManager.getVal<Boolean>(PrefName.CarouselClearLogo)
        bannerMotion = PrefManager.getVal<Boolean>(PrefName.BannerAnimations)
        animationSpeed = PrefManager.getVal<Float>(PrefName.AnimationSpeed)
        val next = StreakManager.snapshot()
        if (next != streak || returning && returned) message = lines.pickLine(next)
        streak = next
        if (returning) returned = true
        username = if (TrackerAccounts.malConnected && !TrackerAccounts.anilistConnected) MalProfile.name else Anilist.username
        trackingOnly = nox.kiwami.media.TrackerList.isActive()
        showLists = TrackerAccounts.anilistConnected || TrackerAccounts.hasLibrary
        unread = if (TrackerAccounts.anilistConnected && PrefManager.getVal<Boolean>(PrefName.ShowNotificationRedDot))
            Anilist.unreadNotificationCount else 0
        if (TrackerAccounts.malConnected && !TrackerAccounts.anilistConnected && MalProfile.picture == null && !requestedMal) {
            requestedMal = true
            owner.lifecycleScope.launch { if (withContext(Dispatchers.IO) { MalProfile.refresh() }) refresh() }
        }
        profileJob?.cancel()
        profileJob = owner.lifecycleScope.launch {
            val (localAvatar, localBanner) = withContext(Dispatchers.IO) {
                fun image(kind: LocalProfileImages.Kind) = LocalProfileImages.get(activity, kind)?.let {
                    it.absolutePath to it.lastModified()
                }
                image(LocalProfileImages.Kind.AVATAR) to image(LocalProfileImages.Kind.BANNER)
            }
            avatar = localAvatar?.first ?: if (TrackerAccounts.malConnected && !TrackerAccounts.anilistConnected)
                MalProfile.picture else Anilist.avatar
            banner = localBanner?.first ?: Anilist.bg
            avatarVersion = localAvatar?.second ?: 0L
            bannerVersion = localBanner?.second ?: 0L
        }
        updateSlot()
        pill.onReturn()
    }

    fun openSettings() {
        val manager = activity.supportFragmentManager
        if (!manager.isStateSaved && manager.findFragmentByTag("dialog") == null) {
            SettingsDialogFragment.newInstance(SettingsDialogFragment.Companion.PageType.HOME).show(manager, "dialog")
        }
    }

    fun search() {
        val manager = activity.supportFragmentManager
        if (!manager.isStateSaved && manager.findFragmentByTag("search") == null)
            SearchBottomSheet.newInstance().show(manager, "search")
    }

    fun profile() {
        if (TrackerAccounts.anilistConnected)
            activity.startActivity(Intent(activity, ProfileActivity::class.java).putExtra("userId", Anilist.userid))
    }

    fun resumeMedia() {
        val last = entry ?: return
        val intent = if (last.novel) Intent(activity, MediaDetailsActivity::class.java)
            .putExtra("media", last.toMedia() as Serializable).putExtra("forceContinue", true)
        else Intent(activity, QuickLaunchActivity::class.java)
        if (last.novel) openHomeLayer(activity, intent) else activity.startActivity(intent)
    }

    fun story(index: Int, longPress: Boolean) {
        val users = stories ?: return
        val user = users.getOrNull(index) ?: return
        if (longPress) {
            val intent = if (user.id == Anilist.userid)
                Intent(activity, ActivityMarkdownCreator::class.java).putExtra("type", "activity")
            else Intent(activity, ProfileActivity::class.java).putExtra("userId", user.id)
            activity.startActivity(intent)
        } else if (user.activity.isEmpty()) {
            snackString("No activity")
        } else {
            StatusActivity.user = users
            activity.startActivity(Intent(activity, StatusActivity::class.java).putExtra("position", index))
        }
    }
}
