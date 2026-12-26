package nox.kiwami.media.anime

import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.addons.download.DownloaderGate
import nox.kiwami.media.TrackerList
import nox.kiwami.connections.TrackerProgressDialog
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import nox.kiwami.connections.updateProgress
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.Refresh
import androidx.activity.OnBackPressedCallback
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.core.math.MathUtils
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import nox.kiwami.R
import nox.kiwami.addons.download.DownloadAddonManager
import androidx.compose.ui.platform.ComposeView
import nox.kiwami.media.CatalogActions
import nox.kiwami.media.CatalogState
import nox.kiwami.media.CatalogTile
import nox.kiwami.media.catalogRoot
import nox.kiwami.media.mountCatalog
import nox.kiwami.media.LocalProgress
import nox.kiwami.media.anime.EpisodePlaceholders.isUnreleased
import nox.kiwami.media.anime.EpisodePlaceholders.isPlaceholder
import nox.kiwami.download.DownloadedType
import nox.kiwami.download.DownloadsManager
import nox.kiwami.download.DownloadsManager.Companion.compareName
import nox.kiwami.download.DownloadsManager.Companion.getSubDirectory
import nox.kiwami.download.anime.AnimeDownloader
import nox.kiwami.download.anime.AnimeDownloaderService
import nox.kiwami.download.findValidName
import nox.kiwami.dp
import nox.kiwami.media.Media
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.media.SourceSettingsSheet
import nox.kiwami.media.MediaDetailsViewModel
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.MediaType
import nox.kiwami.util.LanguageMapper
import nox.kiwami.parsers.AnimeParser
import nox.kiwami.parsers.AnimeSources
import nox.kiwami.parsers.HAnimeSources
import nox.kiwami.setNavigationTheme
import nox.kiwami.settings.extensionprefs.AnimeSourcePreferencesFragment
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.toast
import nox.kiwami.util.Logger
import nox.kiwami.util.StoragePermissions.Companion.accessAlertDialog
import nox.kiwami.util.StoragePermissions.Companion.hasDirAccess
import nox.kiwami.util.customAlertDialog
import nox.kiwami.connections.tracking.TrackerHub
import com.anggrayudi.storage.file.extension
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.util.lang.launchIO
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.ceil
import kotlin.math.max

class AnimeWatchFragment : Fragment() {
    private var screen = CatalogState()
    private val model: MediaDetailsViewModel by activityViewModels()

    private lateinit var media: Media

    private var start = 0
    private var end: Int? = null
    private var style: Int? = null
    private var reverse = false

    private lateinit var headerAdapter: AnimeWatchAdapter
    private lateinit var episodeAdapter: EpisodeAdapter

    val downloadManager = Injekt.get<DownloadsManager>()

    var screenWidth = 0f

    var continueEp: Boolean = false
    var loaded = false
    private var isReceiverRegistered = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        screen = CatalogState()
        return catalogRoot()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val intentFilter = IntentFilter().apply {
            addAction(ACTION_DOWNLOAD_STARTED)
            addAction(ACTION_DOWNLOAD_FINISHED)
            addAction(ACTION_DOWNLOAD_FAILED)
            addAction(ACTION_DOWNLOAD_PROGRESS)
        }

        if (!isReceiverRegistered) {
            ContextCompat.registerReceiver(
                requireContext(),
                downloadStatusReceiver,
                intentFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
        }


        screenWidth = resources.displayMetrics.widthPixels.dp
        val columns = {
            when (style ?: PrefManager.getVal<Int>(PrefName.AnimeDefaultView)) {
                1 -> maxOf(2, resources.configuration.screenWidthDp / 200)
                2 -> maxOf(4, resources.configuration.screenWidthDp / 100)
                else -> 1
            }
        }
        mountCatalog(view as ComposeView, screen, R.string.details_episodes,
            CatalogActions({ episodeAdapter.clearSelection() }, { episodeAdapter.selectAll() },
                ::showSelectedEpisodeInfo, ::downloadSelectedEpisodes, ::deleteSelectedDownloads,
                ::markSelectedWatched, ::markSelectedUnwatched),
            ::refreshCatalog, { headerAdapter }, columns, { episodeAdapter.arr.size },
            { episodeAdapter.arr[it].number }) { i, cards, _ ->
            val ep = episodeAdapter.arr[i]
            val id = ep.number
            val active = nox.kiwami.download.anime.AnimeDownloader.isDownloading(media.id, id)
            val downloaded = episodeAdapter.isDownloaded(id)
            val watched = (MediaNameAdapter.findEpisodeNumber(id) ?: Float.MAX_VALUE) <= (media.userProgress ?: -1)
            val placeholder = ep.isPlaceholder()
            CatalogTile(cards, columns(), id + if (ep.filler) " " + getString(R.string.filler_tag) else "",
                ep.title, ep.desc, ep.thumb?.url ?: media.banner ?: media.cover, LocalProgress.fraction(media.id, id),
                id in episodeAdapter.selectedEpisodes, watched, downloaded, active, ep.downloadProgress,
                open = {
                    when {
                        ep.isUnreleased() -> onPlaceholderClick(ep)
                        episodeAdapter.isSelecting() -> episodeAdapter.toggleSelection(id)
                        placeholder -> onPlaceholderClick(ep)
                        else -> onEpisodeClick(id)
                    }
                }, select = { if (!ep.isUnreleased()) episodeAdapter.toggleSelection(id) },
                download = if (placeholder || media.format == "LOCAL") null else ({
                    when {
                        active -> onAnimeEpisodeStopDownloadClick(id)
                        downloaded -> onAnimeEpisodeRemoveDownloadClick(id)
                        else -> onAnimeEpisodesDownload(arrayListOf(id))
                    }
                }), repair = if (downloaded) ({ fixDownload(id) }) else null)
        }
        model.scrolledToTop.observe(viewLifecycleOwner) { if (it == true) screen.top++ }

        continueEp = model.continueMedia ?: false
        model.getMedia().observe(viewLifecycleOwner) {
            if (it != null) {
                if (this::media.isInitialized) {
                    if (it.anime != null && it.anime?.episodes == null) {
                        it.anime?.episodes = media.anime?.episodes
                    }
                }
                media = it
                if (loaded) headerAdapter.media = it
                media.selected = model.loadSelected(media)
                if (media.format == "LOCAL") {
                    val localSourceIndex = AnimeSources.list.indexOfFirst { parser -> parser.name == "Local" }
                        .takeIf { parserIndex -> parserIndex >= 0 } ?: 0
                    media.selected!!.sourceIndex = localSourceIndex
                }

                style = media.selected!!.recyclerStyle
                reverse = media.selected!!.recyclerReversed

                screen.revision++

                if (!loaded) {
                    model.watchSources = if (media.isAdult) HAnimeSources else AnimeSources

                    val offlineMode =
                        model.watchSources!!.isDownloadedSource(media.selected!!.sourceIndex)

                    headerAdapter = AnimeWatchAdapter(it, this, model.watchSources!!)
                    episodeAdapter =
                        EpisodeAdapter(
                            style ?: PrefManager.getVal(PrefName.AnimeDefaultView),
                            media,
                            this,
                            offlineMode = offlineMode
                        )

                    setupSelectionUi()

                    viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                        val isLocal = model.watchSources!!.list.getOrNull(media.selected!!.sourceIndex)?.name == "Local"
                        if (!isLocal) {
                            launch { model.loadKitsuEpisodes(media) }
                            launch { model.loadAnifyEpisodes(media) }
                            launch { model.loadFillerEpisodes(media) }
                        }
                        model.loadEpisodes(media, media.selected!!.sourceIndex)
                    }
                    loaded = true
                } else {
                    reload()
                }
            }
        }
        model.getEpisodes().observe(viewLifecycleOwner) { loadedEpisodes ->
            if (loadedEpisodes != null) {
                val episodes = loadedEpisodes[media.selected!!.sourceIndex]
                if (episodes != null) {
                    val metadataPriority = PrefManager.getVal<Int>(PrefName.EpisodeMetadataSource)
                    episodes.forEach { (i, episode) ->
                        val epNum = episode.number
                        if (media.anime?.fillerEpisodes != null) {
                            val fillerEp = media.anime!!.fillerEpisodes!![epNum]
                                ?: media.anime!!.fillerEpisodes!!.getEpisode(epNum)
                            if (fillerEp != null) {
                                episode.filler = fillerEp.filler
                                episode.date = fillerEp.date ?: episode.date
                            }
                        }

                        val applyKitsu = {
                            if (media.anime?.kitsuEpisodes != null) {
                                val kitsuEp = media.anime!!.kitsuEpisodes!![epNum]
                                    ?: media.anime!!.kitsuEpisodes!!.getEpisode(epNum)
                                if (kitsuEp != null) {
                                    episode.desc = kitsuEp.desc ?: episode.desc
                                    episode.thumb = kitsuEp.thumb ?: episode.thumb
                                }
                            }
                        }

                        val applyAniZip = {
                            if (media.anime?.anifyEpisodes != null) {
                                val anifyEp = media.anime!!.anifyEpisodes!![epNum]
                                    ?: media.anime!!.anifyEpisodes!!.getEpisode(epNum)
                                if (anifyEp != null) {
                                    episode.desc = anifyEp.desc ?: episode.desc
                                    episode.thumb = anifyEp.thumb ?: episode.thumb
                                    episode.rating = anifyEp.extra?.get("rating") ?: episode.rating
                                    val airDate = anifyEp.extra?.get("airDate")
                                    if (!airDate.isNullOrBlank()) {
                                        episode.date = airDate.substringBefore("T")
                                    }
                                }
                            }
                        }

                        if (metadataPriority == 0) {
                            applyAniZip()
                            applyKitsu()
                        } else {
                            applyKitsu()
                            applyAniZip()
                        }

                        val anifyTitle = cleanTitle((media.anime?.anifyEpisodes?.get(epNum) ?: media.anime?.anifyEpisodes?.getEpisode(epNum))?.title)
                        val kitsuTitle = cleanTitle((media.anime?.kitsuEpisodes?.get(epNum) ?: media.anime?.kitsuEpisodes?.getEpisode(epNum))?.title)
                        val jikanTitle = cleanTitle((media.anime?.fillerEpisodes?.get(epNum) ?: media.anime?.fillerEpisodes?.getEpisode(epNum))?.title)
                        episode.title = anifyTitle ?: kitsuTitle ?: jikanTitle ?: buildFallbackEpisodeTitle(i, episode)
                    }
                    media.anime?.episodes = episodes
                    nox.kiwami.download.DownloadMediaStore.syncEpisodes(media)
                    headerAdapter.options = getScanlators(episodes)
                    if (headerAdapter.options.size > 1) {
                        if (media.selected!!.scanlators != null) {
                            headerAdapter.hiddenScanlators = media.selected!!.scanlators!!.toMutableList()
                        }
                    } else {
                        headerAdapter.hiddenScanlators.clear()
                    }
                    updateEpisodes()
                }
            }
        }

        model.getKitsuEpisodes().observe(viewLifecycleOwner) { i ->
            if (i != null) {
                media.anime?.kitsuEpisodes = i
                if (loaded) {
                    loadEpisodes(media.selected!!.sourceIndex, false)
                }
            }
        }

        model.getFillerEpisodes().observe(viewLifecycleOwner) { i ->
            if (i != null) {
                media.anime?.fillerEpisodes = i
                if (loaded) {
                    loadEpisodes(media.selected!!.sourceIndex, false)
                }
            }
        }
        model.getAnifyEpisodes().observe(viewLifecycleOwner) { i ->
            if (i != null) {
                media.anime?.anifyEpisodes = i
                if (loaded) {
                    loadEpisodes(media.selected!!.sourceIndex, false)
                }
            }
        }
    }

    fun onPlaceholderClick(episode: Episode) {
        val context = requireContext()
        val missing = episode.extra?.get(EpisodePlaceholders.KEY) == EpisodePlaceholders.MISSING
        context.customAlertDialog().apply {
            setTitle(context.getString(R.string.tracker_episode_title, episode.number))
            if (missing) {
                setMessage(R.string.episode_missing_message)
                setPosButton(R.string.episode_missing_update) {
                    TrackerProgressDialog.show(context, media, episode.number) {
                        if (view != null && ::episodeAdapter.isInitialized) {
                            episodeAdapter.refreshWatchState()
                        }
                    }
                }
                findSavedCopy(episode)?.let { saved ->
                    setNeutralButton(R.string.episode_view_downloaded) { playSavedCopy(episode, saved) }
                }
                setNegButton(R.string.cancel)
            } else {
                setMessage(
                    context.getString(R.string.episode_unreleased_message, episode.desc.orEmpty())
                )
                setPosButton(R.string.ok)
            }
            show()
        }
    }

    private fun findSavedCopy(episode: Episode): DownloadedType? {
        val m = media
        val wanted = MediaNameAdapter.findEpisodeNumber(episode.number)
        return Injekt.get<DownloadsManager>().animeDownloadedTypes.filter {
            with(DownloadsManager.Companion) { m.compareName(it.titleName) }
        }.firstOrNull { d ->
            d.chapterName.equals(episode.number, ignoreCase = true) ||
                    (wanted != null && MediaNameAdapter.findEpisodeNumber(d.chapterName) == wanted)
        }
    }

    private fun playSavedCopy(episode: Episode, saved: DownloadedType) {
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val server = nox.kiwami.parsers.VideoServer(
                AnimeDownloaderService.AnimeDownloadTask.getTaskName(saved.titleName, saved.chapterName),
                true,
                mapOf("title" to saved.titleName, "episode" to saved.chapterName)
            )
            val extractor = nox.kiwami.parsers.OfflineVideoExtractor(server)
            extractor.load()
            withContext(Dispatchers.Main) {
                if (view == null || !isAdded) return@withContext
                val playable = Episode(
                    number = episode.number,
                    title = episode.title,
                    thumb = episode.thumb,
                    extractors = mutableListOf(extractor),
                    allStreams = true,
                    selectedExtractor = server.name,
                    selectedVideo = 0
                )
                val anime = media.anime ?: return@withContext
                val map = anime.episodes ?: linkedMapOf<String, Episode>().also { anime.episodes = it }
                map[playable.number] = playable
                anime.selectedEpisode = playable.number
                ExoplayerView.media = media
                ExoplayerView.initialized = true
                startActivity(Intent(ctx, ExoplayerView::class.java))
            }
        }
    }

    private fun cleanTitle(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
    private fun buildFallbackEpisodeTitle(index: String, currentEpisode: Episode): String {
        val parsedNumber = (MediaNameAdapter.findEpisodeNumber(currentEpisode.number)
            ?: MediaNameAdapter.findEpisodeNumber(index))
            ?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
            ?: currentEpisode.number
        return "Episode $parsedNumber"
    }

    fun onScanlatorsSelected() {
        updateEpisodes()
    }

    fun onScanlatorChange(list: List<String>) {
        val selected = model.loadSelected(media)
        selected.scanlators = list
        model.saveSelected(media.id, selected)
        media.selected = selected
    }

    private fun getScanlators(epMap: Map<String, Episode>?): List<String> {
        if (epMap == null) return emptyList()
        val nonSeasonRegex = Regex("^(sub|dub|raw|unknown|default|subbed|dubbed|s-sub|softsub)$", RegexOption.IGNORE_CASE)
        val scanlators = mutableListOf<String>()
        for (episode in epMap.values) {
            val scan = episode.sEpisode?.scanlator?.trim()
            if (!scan.isNullOrBlank() && !nonSeasonRegex.matches(scan)) {
                scanlators.add(scan)
            }
        }
        return scanlators.distinct()
    }

    private fun updateEpisodes() {
        val loadedEpisodes = model.getEpisodes().value
        if (loadedEpisodes != null) {
            val episodes = loadedEpisodes[media.selected!!.sourceIndex]
            if (episodes != null) {
                val filteredEpisodes = if (headerAdapter.options.size > 1 && headerAdapter.hiddenScanlators.isNotEmpty()) {
                    episodes.filterNot { (_, episode) ->
                        (episode.sEpisode?.scanlator ?: "Unknown") in headerAdapter.hiddenScanlators
                    }
                } else {
                    episodes
                }
                media.anime?.episodes = filteredEpisodes.toMutableMap()

                val total = filteredEpisodes.size
                val divisions = total.toDouble() / 10
                start = 0
                end = null
                val limit = when {
                    (divisions < 25) -> 25
                    (divisions < 50) -> 50
                    else -> 100
                }
                headerAdapter.clearChips()
                if (total > limit) {
                    val arr = filteredEpisodes.keys.toTypedArray()
                    val stored = ceil((total).toDouble() / limit).toInt()

                    val anilistEp = (media.userProgress ?: 0).plus(1)
                    val appEp = PrefManager.getCustomVal<String?>(
                        "${media.id}_current_ep", ""
                    )?.let { MediaNameAdapter.findEpisodeNumber(it)?.toInt() ?: it.toIntOrNull() } ?: 1
                    val appEpKey = arr.find { key ->
                        val epObj = filteredEpisodes[key]
                        MediaNameAdapter.findEpisodeNumber(key)?.toInt() == appEp ||
                        (epObj?.number != null && MediaNameAdapter.findEpisodeNumber(epObj.number)?.toInt() == appEp)
                    } ?: arr.getOrNull(appEp - 1)
                    val appEpHasActiveProgress = appEpKey != null && run {
                        val cleanNum = MediaNameAdapter.findEpisodeNumber(appEpKey)?.let {
                            if (it % 1 == 0f) it.toInt().toString() else it.toString()
                        }
                        val curr = PrefManager.getNullableCustomVal("${media.id}_${appEpKey}", null, Long::class.java)
                            ?: cleanNum?.let { PrefManager.getNullableCustomVal("${media.id}_${it}", null, Long::class.java) }
                        val max = PrefManager.getNullableCustomVal("${media.id}_${appEpKey}_max", null, Long::class.java)
                            ?: cleanNum?.let { PrefManager.getNullableCustomVal("${media.id}_${it}_max", null, Long::class.java) }
                        if (curr != null && max != null && max > 0L) {
                            (curr.toFloat() / max.toFloat()) < PrefManager.getVal<Float>(PrefName.WatchPercentage)
                        } else false
                    }
                    val targetEpNum = if (anilistEp > appEp && !appEpHasActiveProgress) anilistEp.toFloat() else appEp.toFloat()

                    var targetIndex = arr.indexOfFirst { key ->
                        val epObj = filteredEpisodes[key]
                        MediaNameAdapter.findEpisodeNumber(key) == targetEpNum ||
                        (epObj?.number != null && MediaNameAdapter.findEpisodeNumber(epObj.number) == targetEpNum)
                    }
                    if (targetIndex == -1) {
                        val targetIdx = targetEpNum.toInt() - 1
                        if (targetIdx in arr.indices) {
                            targetIndex = targetIdx
                        }
                    }

                    val targetChip = if (targetIndex >= 0) (targetIndex / limit).coerceIn(0, stored - 1) else 0
                    val position = if (media.selected!!.chip == 0 && targetChip > 0) {
                        media.selected!!.chip = targetChip
                        targetChip
                    } else {
                        MathUtils.clamp(media.selected!!.chip, 0, stored - 1)
                    }
                    val last = if (position + 1 == stored) total else (limit * (position + 1))
                    start = limit * (position)
                    end = last - 1
                    headerAdapter.updateChips(
                        limit,
                        arr,
                        (1..stored).toList().toTypedArray(),
                        position
                    )
                }
                reload()
            }
        }
    }

    fun multiDownload(episodeNumber: String? = null, n: Int) {
        if (!DownloaderGate.require()) return
        val selected = media.userProgress
        val episodes = media.anime?.episodes?.values?.toList()

        val progressEpisodeIndex =
            if(episodeNumber == null){
                (episodes?.indexOfFirst {
                    MediaNameAdapter.findEpisodeNumber(it.number)?.toInt() == selected
                } ?: 0) + 1
            }
            else{
                (episodes?.indexOfFirst {
                    it.number == episodeNumber
                } ?: 0)
            }

        if (progressEpisodeIndex < 0 || n < 1 || episodes == null) return

        val endIndex = minOf(progressEpisodeIndex + n, episodes.size)

        val listOfEpisodesToDownload = episodes.subList(progressEpisodeIndex, endIndex)

        val episodesToDownload: ArrayList<String> = arrayListOf()
        listOfEpisodesToDownload.forEach {
            episodesToDownload.add(it.number)
        }

        onAnimeEpisodesDownload(episodesToDownload)
    }

    fun multiDelete(episodeNumber: String? = null, n: Int){
        val episodes = media.anime?.episodes?.values?.toList()
        val progressEpisodeIndex = episodes?.indexOfFirst { it.number == episodeNumber } ?: 0

        if (progressEpisodeIndex < 0 || n < 1 || episodes == null) return

        val endIndex = minOf(progressEpisodeIndex + n, episodes.size)

        val episodesToDelete = episodes.subList(progressEpisodeIndex, endIndex)

        for (episode in episodesToDelete) {
            onAnimeEpisodeRemoveDownloadClick(episode.number)
        }
    }

    private val selectionBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (::episodeAdapter.isInitialized) episodeAdapter.clearSelection()
        }
    }

    private fun setupSelectionUi() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, selectionBackCallback)
        episodeAdapter.registerAdapterDataObserver(screen.observer)
        episodeAdapter.onSelectionChanged = { count ->
            screen.selected = count
            selectionBackCallback.isEnabled = count > 0
        }
        screen.ready = true
    }

    private fun refreshCatalog() {
        if (!::media.isInitialized || screen.refreshing) return
        screen.refreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val isLocal = model.watchSources?.list?.getOrNull(media.selected!!.sourceIndex)?.name == "Local"
                    if (!isLocal) {
                        launch { model.loadKitsuEpisodes(media, force = true) }
                        launch { model.loadAnifyEpisodes(media, force = true) }
                        launch { model.loadFillerEpisodes(media, force = true) }
                    }
                    model.loadEpisodes(media, media.selected!!.sourceIndex, invalidate = true)
                }
            } finally {
                screen.refreshing = false
            }
        }
    }

    private fun selectedEpisodesInOrder(): List<Episode> =
        episodeAdapter.arr.filter { episodeAdapter.selectedEpisodes.contains(it.number) }

    private fun episodeNumberValue(ep: Episode): Float? =
        MediaNameAdapter.findEpisodeNumber(ep.number) ?: ep.number.toFloatOrNull()

    private fun showSelectedEpisodeInfo() {
        val eps = selectedEpisodesInOrder()
        if (eps.isEmpty()) return
        val text = StringBuilder()
        eps.forEach { ep ->
            text.append("Episode ").append(ep.number)
            val title = ep.title
            if (!title.isNullOrBlank() && title != ep.number) text.append(" - ").append(title)
            text.append("\n")
            text.append(ep.desc?.takeIf { it.isNotBlank() } ?: "No description available.")
            text.append("\n\n")
        }
        requireContext().customAlertDialog().apply {
            setTitle(if (eps.size == 1) "Episode info" else "${eps.size} episodes")
            setMessage(text.toString().trim())
            setPosButton(R.string.ok)
            show()
        }
    }

    private fun markSelectedWatched() {
        val target = selectedEpisodesInOrder()
            .maxByOrNull { episodeNumberValue(it) ?: -1f } ?: return
        val value = episodeNumberValue(target)?.toInt() ?: return
        if (value <= (media.userProgress ?: -1)) {
            toast("Already marked as watched")
            return
        }
        updateProgress(media, target.number)
        episodeAdapter.clearSelection()
        view?.postDelayed({
            if (view != null && ::episodeAdapter.isInitialized) {
                episodeAdapter.refreshWatchState()
            }
        }, 1500)
    }

    private fun markSelectedUnwatched() {
        val lowest = selectedEpisodesInOrder()
            .minByOrNull { episodeNumberValue(it) ?: Float.MAX_VALUE } ?: return
        val lowestNum = episodeNumberValue(lowest)?.toInt() ?: return
        val current = media.userProgress ?: 0
        if (lowestNum > current) {
            toast("Selected episodes are already unwatched")
            return
        }
        val newProgress = (lowestNum - 1).coerceAtLeast(0)
        if (PrefManager.getVal<Boolean>(PrefName.Incognito)) {
            toast("Not available in incognito mode")
            return
        }
        if (!TrackerAccounts.canSaveProgress) {
            toast("Can't change progress right now")
            return
        }
        requireContext().customAlertDialog().apply {
            setTitle("Mark as unwatched")
            setMessage("Trackers save a single progress number, so this sets your progress back to episode $newProgress. Continue?")
            setPosButton(R.string.yes) {
                val status = if (media.userStatus == "REPEATING") "REPEATING" else "CURRENT"
                episodeAdapter.clearSelection()
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Anilist.applyLocalProgressChange(media.anime != null, newProgress - (media.userProgress ?: 0))
                        TrackerHub.saveEntry(media.id, newProgress, status = status, isAnime = media.anime != null)
                        media.userProgress = newProgress
                        Anilist.query.invalidateUserStatusCache()
                        Refresh.all()
                        withContext(Dispatchers.Main) {
                            if (view != null && ::episodeAdapter.isInitialized) {
                                episodeAdapter.refreshWatchState()
                            }
                            toast("Progress set to episode $newProgress")
                        }
                    } catch (e: Exception) {
                        Logger.log(e)
                        toast("Couldn't update progress")
                    }
                }
            }
            setNegButton(R.string.no)
            show()
        }
    }

    private fun downloadSelectedEpisodes() {
        if (!DownloaderGate.require()) return
        val toDownload = selectedEpisodesInOrder()
            .filterNot { it.extra?.get(EpisodePlaceholders.KEY) != null }
            .map { it.number }
            .filter { !episodeAdapter.isDownloaded(it) }
        if (toDownload.isEmpty()) {
            toast("Selected episodes are already downloaded")
            return
        }
        episodeAdapter.clearSelection()
        onAnimeEpisodesDownload(ArrayList<String>(toDownload))
    }

    private fun deleteSelectedDownloads() {
        val downloaded = selectedEpisodesInOrder()
            .map { it.number }
            .filter { episodeAdapter.isDownloaded(it) }
        if (downloaded.isEmpty()) {
            toast("None of the selected episodes are downloaded")
            return
        }
        requireContext().customAlertDialog().apply {
            setTitle("Delete downloads")
            setMessage("Delete ${downloaded.size} downloaded episode(s)?")
            setPosButton(R.string.yes) {
                episodeAdapter.clearSelection()
                downloaded.forEach { onAnimeEpisodeRemoveDownloadClick(it) }
            }
            setNegButton(R.string.no)
            show()
        }
    }

    fun onSourceChange(i: Int, userChosen: Boolean = false): AnimeParser {
        media.anime?.episodes = null
        reload()
        val selected = model.loadSelected(media)
        model.watchSources?.get(selected.sourceIndex)?.showUserTextListener = null
        selected.sourceIndex = i
        if (userChosen) selected.sourceChosen = true
        selected.server = null
        selected.scanlators = null
        model.saveSelected(media.id, selected)
        media.selected = selected
        return model.watchSources?.get(i)!!
    }

    fun onLangChange(i: Int) {
        val selected = model.loadSelected(media)
        selected.langIndex = i
        model.saveSelected(media.id, selected)
        media.selected = selected
    }

    fun onDubClicked(checked: Boolean) {
        val selected = model.loadSelected(media)
        model.watchSources?.get(selected.sourceIndex)?.selectDub = checked
        selected.preferDub = checked
        model.saveSelected(media.id, selected)
        media.selected = selected
        lifecycleScope.launch(Dispatchers.IO) {
            model.forceLoadEpisode(
                media,
                selected.sourceIndex
            )
        }
    }

    fun loadEpisodes(i: Int, invalidate: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) { model.loadEpisodes(media, i, invalidate) }
    }

    fun loadKitsuEpisodesAsync() {
        lifecycleScope.launch(Dispatchers.IO) { model.loadKitsuEpisodes(media) }
    }

    fun onIconPressed(viewType: Int, rev: Boolean) {
        style = viewType
        reverse = rev
        media.selected!!.recyclerStyle = style
        media.selected!!.recyclerReversed = reverse
        model.saveSelected(media.id, media.selected!!)
        reload()
    }

    fun onChipClicked(i: Int, s: Int, e: Int) {
        media.selected!!.chip = i
        start = s
        end = e
        model.saveSelected(media.id, media.selected!!)
        reload()
    }

    fun openSettings(pkg: AnimeExtension.Installed) {
        val allSettings = pkg.sources.filterIsInstance<ConfigurableAnimeSource>()
        if (allSettings.isEmpty()) {
            Toast.makeText(requireContext(), "Source is not configurable", Toast.LENGTH_SHORT)
                .show()
            return
        }
        fun openSheet(setting: ConfigurableAnimeSource) {
            SourceSettingsSheet.show(
                requireActivity().supportFragmentManager,
                "Extension settings",
                pkg.name
            ) {
                AnimeSourcePreferencesFragment().getInstance(setting.id) {
                    loadEpisodes(media.selected!!.sourceIndex, true)
                }
            }
        }
        if (allSettings.size > 1) {
            val names = allSettings.map { LanguageMapper.getLanguageName(it.lang) }.toTypedArray()
            requireContext()
                .customAlertDialog()
                .apply {
                    setTitle("Select a Source")
                    singleChoiceItems(names) { which ->
                        requireActivity().runOnUiThread { openSheet(allSettings[which]) }
                    }
                    show()
                }
        } else {
            openSheet(allSettings[0])
        }
    }

    fun onEpisodeClick(i: String) {
        model.continueMedia = false
        if (TrackerList.isActive()) {
            TrackerProgressDialog.show(requireContext(), media, i) {
                if (view != null && ::episodeAdapter.isInitialized) {
                    episodeAdapter.refreshWatchState()
                }
            }
            return
        }
        model.saveSelected(media.id, media.selected!!)
        model.onEpisodeClick(media, i, requireActivity().supportFragmentManager)
    }

    fun onAnimeEpisodesDownload(episodesToDownload: ArrayList<String>) {
        if (!DownloaderGate.require()) return
        if (PrefManager.getVal<Boolean>(PrefName.DownloadWifiOnly) && !nox.kiwami.isWifiConnected(requireContext())) {
            snackString(getString(R.string.download_wifi_only_warning))
            return
        }
        activity?.let {
            if (!hasDirAccess(it)) {
                (it as MediaDetailsActivity).accessAlertDialog(it.launcher) { success ->
                    if (success) {
                        model.onEpisodeClick(
                            media =  media,
                            manager =  requireActivity().supportFragmentManager,
                            isDownload = true,
                            episodes = episodesToDownload
                        )
                    } else {
                        snackString(getString(R.string.download_permission_required))
                    }
                }
            } else {
                model.onEpisodeClick(
                    media =  media,
                    manager =  requireActivity().supportFragmentManager,
                    isDownload = true,
                    episodes = episodesToDownload
                )
            }
        }
    }

    fun onAnimeEpisodeStopDownloadClick(i: String) {
        AnimeDownloader.stopDownload(media.id, i)
        episodeAdapter.clearDownloadState(i)

        val cancelIntent = Intent().apply {
            action = AnimeDownloaderService.ACTION_CANCEL_DOWNLOAD
            putExtra(
                AnimeDownloaderService.EXTRA_TASK_NAME,
                AnimeDownloaderService.AnimeDownloadTask.getTaskName(media.mainName(), i)
            )
        }
        requireContext().sendBroadcast(cancelIntent)

        downloadManager.removeDownload(
            DownloadedType(
                media.mainName(),
                i,
                MediaType.ANIME
            )
        ) {}
    }

    @OptIn(UnstableApi::class)
    fun onAnimeEpisodeRemoveDownloadClick(i: String) {
        downloadManager.removeDownload(
            DownloadedType(
                media.mainName(),
                i,
                MediaType.ANIME
            )
        ) {
            val taskName = AnimeDownloaderService.AnimeDownloadTask.getTaskName(media.mainName(), i)
            PrefManager.getAnimeDownloadPreferences().edit().remove(taskName).apply()
            episodeAdapter.deleteDownload(i)
            val isDownloaded = model.watchSources?.isDownloadedSource(media.selected?.sourceIndex ?: 0) == true
            if (isDownloaded) {
                model.invalidateSource(media.selected?.sourceIndex ?: 0)
                loadEpisodes(media.selected?.sourceIndex ?: 0, true)
            }
        }
    }

    @kotlin.OptIn(DelicateCoroutinesApi::class)
    fun fixDownload(i: String) {
        toast(R.string.running_fixes)
        launchIO {
            try {
                val context = context ?: throw Exception("Context is null")
                val directory =
                    getSubDirectory(context, MediaType.ANIME, false, media.mainName(), i)
                        ?: throw Exception("Directory is null")
                val files = directory.listFiles()
                val videoFiles = files.filter { it.extension == "mp4" || it.extension == "mkv" }
                if (videoFiles.size != 1) {
                    val biggest =
                        videoFiles.filter { it.length() > 1000 }.maxByOrNull { it.length() }
                            ?: throw Exception("No video files found")
                    val newName =
                        AnimeDownloaderService.AnimeDownloadTask.getTaskName(media.mainName(), i)
                            .findValidName() + "." + biggest.extension
                    videoFiles.forEach {
                        if (it != biggest) {
                            it.delete()
                        }
                    }
                    if (newName != biggest.name) {
                        biggest.renameTo(newName)
                    }
                    toast(context.getString(R.string.success) + " (1)")
                } else {
                    val ffExtension = Injekt.get<DownloadAddonManager>().extension?.extension!!
                    val extension = ffExtension.getFileExtension()
                    val tempFile =
                        directory.createFile(extension.second, "temp.${extension.first}")
                            ?: throw Exception("Temp file is null")
                    val tempPath = ffExtension.setDownloadPath(
                        context,
                        tempFile.uri
                    )
                    val videoPath = ffExtension.getReadPath(
                        context,
                        videoFiles[0].uri
                    )

                    val id = ffExtension.customFFMpeg(
                        "1", listOf(videoPath, tempPath)
                    ) { log ->
                        Logger.log(log)
                    }
                    val timeOut = System.currentTimeMillis() + 1000 * 60 * 10
                    while (ffExtension.getState(id) != "COMPLETED") {
                        if (ffExtension.getState(id) == "FAILED") {
                            Logger.log("Failed to fix download")
                            ffExtension.getStackTrace(id)?.let {
                                Logger.log(it)
                            }
                            toast(R.string.failed_to_fix)
                            return@launchIO
                        }
                        if (System.currentTimeMillis() > timeOut) {
                            Logger.log("Failed to fix download: Timeout")
                            toast(R.string.failed_to_fix)
                            return@launchIO
                        }
                    }
                    if (ffExtension.hadError(id)) {
                        Logger.log("Failed to fix download: ${ffExtension.getStackTrace(id)}")
                        toast(R.string.failed_to_fix)
                        return@launchIO
                    }
                    val name = videoFiles[0].name
                    if (videoFiles[0].delete().not()) {
                        toast(R.string.delete_fail)
                        return@launchIO
                    }
                    tempFile.renameTo(name!!)
                    toast(context.getString(R.string.success) + " (2)")
                }
            } catch (e: Exception) {
                toast(getString(R.string.error_msg, e.message))
                Logger.log(e)
            }
        }
    }

    private val downloadStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!this@AnimeWatchFragment::episodeAdapter.isInitialized) return
            when (intent.action) {
                ACTION_DOWNLOAD_STARTED -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_EPISODE_NUMBER)
                    val mediaId = intent.getIntExtra("mediaId", -1)
                    if (mediaId != media.id) return
                    chapterNumber?.let { episodeAdapter.startDownload(it) }
                }

                ACTION_DOWNLOAD_FINISHED -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_EPISODE_NUMBER)
                    val mediaId = intent.getIntExtra("mediaId", -1)
                    val size = intent.getDoubleExtra("size", 0.0)
                    if (mediaId != media.id) return
                    chapterNumber?.let { episodeAdapter.addToDownloadedEpisodes(it, size) }
                }

                ACTION_DOWNLOAD_FAILED -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_EPISODE_NUMBER)
                    val mediaId = intent.getIntExtra("mediaId", -1)
                    if (mediaId != media.id) return
                    chapterNumber?.let {
                        episodeAdapter.purgeDownload(it)
                    }
                }

                ACTION_DOWNLOAD_PROGRESS -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_EPISODE_NUMBER)
                    val progress = intent.getIntExtra("progress", 0)
                    val mediaId = intent.getIntExtra("mediaId", -1)
                    val downloadedBytes = intent.getLongExtra(EXTRA_DOWNLOADED_BYTES, -1L)
                    val estimatedTotalBytes = intent.getLongExtra(EXTRA_ESTIMATED_TOTAL_BYTES, -1L)
                    if (mediaId != media.id) return
                    chapterNumber?.let {
                        episodeAdapter.updateDownloadProgress(
                            it,
                            progress,
                            downloadedBytes,
                            estimatedTotalBytes
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun showSkeleton(show: Boolean) {
        if (::headerAdapter.isInitialized) headerAdapter.busy = show
    }

    private fun reload() {
        screen.revision++
        val selected = model.loadSelected(media)

        selected.latest =
            media.anime?.episodes?.values?.maxOfOrNull { it.number.toFloatOrNull() ?: 0f } ?: 0f
        selected.latest =
            media.userProgress?.toFloat()?.takeIf { selected.latest < it } ?: selected.latest

        model.saveSelected(media.id, selected)
        headerAdapter.handleEpisodes()
        val isDownloaded = model.watchSources!!.isDownloadedSource(media.selected!!.sourceIndex)
        var arr: ArrayList<Episode> = arrayListOf()
        if (media.anime!!.episodes != null) {
            val end = if (end != null && end!! < media.anime!!.episodes!!.size) end else null
            arr.addAll(
                media.anime!!.episodes!!.values.toList()
                    .slice(start..(end ?: (media.anime!!.episodes!!.size - 1)))
            )
            val isLocalSource =
                model.watchSources!!.list.getOrNull(media.selected!!.sourceIndex)?.name == "Local"
            if (!isDownloaded && !isLocalSource) {
                val sourceEpisodes = model.getEpisodes().value?.get(media.selected!!.sourceIndex)?.values
                    ?: media.anime!!.episodes!!.values
                arr = ArrayList(
                    EpisodePlaceholders.merge(
                        requireContext(), media, sourceEpisodes, arr,
                        firstPage = start == 0, lastPage = end == null
                    )
                )
            }
            if (reverse)
                arr = (arr.reversed() as? ArrayList<Episode>) ?: arr
        }
        val newType = style ?: PrefManager.getVal(PrefName.AnimeDefaultView)
        val downloaded = linkedMapOf<String, Double>()
        for (download in downloadManager.animeDownloadedTypes) {
            if (media.compareName(download.titleName)) {
                downloaded[download.chapterName] = downloadManager.getSize(download)
            }
        }

        val old = episodeAdapter.arr
        val sameList = old.isNotEmpty() &&
            old.size == arr.size &&
            episodeAdapter.offlineMode == isDownloaded &&
            episodeAdapter.currentType == newType &&
            old.indices.all { old[it].number == arr[it].number }
        if (sameList) {
            episodeAdapter.softUpdate(arr)
            episodeAdapter.syncDownloaded(downloaded)
            return
        }

        episodeAdapter.offlineMode = isDownloaded
        episodeAdapter.clearSelection()
        episodeAdapter.arr = arr
        episodeAdapter.updateType(newType)
        episodeAdapter.notifyDataSetChanged()
        episodeAdapter.clearAllDownloaded()
        downloaded.forEach { (name, size) -> episodeAdapter.addToDownloadedEpisodes(name, size) }
    }

    override fun onDestroyView() {
        if (isReceiverRegistered) {
            try {
                context?.unregisterReceiver(downloadStatusReceiver)
            } catch (_: Exception) {}
            isReceiverRegistered = false
        }
        if (::headerAdapter.isInitialized) {
            headerAdapter.clearBinding()
        }
        if (screen.ready) episodeAdapter.unregisterAdapterDataObserver(screen.observer)
        selectionBackCallback.isEnabled = false
        loaded = false
        super.onDestroyView()
    }

    override fun onDestroy() {
        model.watchSources?.flushText()
        if (isReceiverRegistered) {
            try {
                context?.unregisterReceiver(downloadStatusReceiver)
            } catch (_: Exception) {}
            isReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()

        requireActivity().setNavigationTheme()
    }



    companion object {
        const val ACTION_DOWNLOAD_STARTED = "nox.kiwami.ACTION_DOWNLOAD_STARTED"
        const val ACTION_DOWNLOAD_FINISHED = "nox.kiwami.ACTION_DOWNLOAD_FINISHED"
        const val ACTION_DOWNLOAD_FAILED = "nox.kiwami.ACTION_DOWNLOAD_FAILED"
        const val ACTION_DOWNLOAD_PROGRESS = "nox.kiwami.ACTION_DOWNLOAD_PROGRESS"
        const val EXTRA_EPISODE_NUMBER = "extra_episode_number"
        const val EXTRA_DOWNLOADED_BYTES = "extra_downloaded_bytes"
        const val EXTRA_ESTIMATED_TOTAL_BYTES = "extra_estimated_total_bytes"
    }

}
