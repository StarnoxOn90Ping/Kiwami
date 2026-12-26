package nox.kiwami.media.manga

import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.addons.download.DownloaderGate
import nox.kiwami.media.TrackerList
import nox.kiwami.connections.TrackerProgressDialog
import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import nox.kiwami.util.Logger
import nox.kiwami.toast
import nox.kiwami.connections.updateProgress
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.Refresh
import androidx.activity.OnBackPressedCallback
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.math.MathUtils.clamp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import nox.kiwami.R
import androidx.compose.ui.platform.ComposeView
import nox.kiwami.media.CatalogActions
import nox.kiwami.media.CatalogState
import nox.kiwami.media.CatalogTile
import nox.kiwami.media.catalogRoot
import nox.kiwami.media.mountCatalog
import nox.kiwami.media.LocalProgress
import nox.kiwami.download.DownloadedType
import nox.kiwami.download.DownloadsManager
import nox.kiwami.download.DownloadsManager.Companion.compareName
import nox.kiwami.download.manga.MangaDownloaderService
import nox.kiwami.download.manga.MangaServiceDataSingleton
import nox.kiwami.dp
import nox.kiwami.home.continuebar.ContinueTracker
import nox.kiwami.media.Media
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.media.SourceSettingsSheet
import nox.kiwami.media.MediaDetailsViewModel
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.MediaType
import nox.kiwami.media.manga.mangareader.ChapterLoaderDialog
import nox.kiwami.util.LanguageMapper
import nox.kiwami.parsers.DynamicMangaParser
import nox.kiwami.parsers.HMangaSources
import nox.kiwami.parsers.MangaParser
import nox.kiwami.parsers.MangaSources
import nox.kiwami.parsers.OfflineMangaParser
import nox.kiwami.setNavigationTheme
import nox.kiwami.settings.extensionprefs.MangaSourcePreferencesFragment
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.util.StoragePermissions.Companion.accessAlertDialog
import nox.kiwami.util.StoragePermissions.Companion.hasDirAccess
import nox.kiwami.util.customAlertDialog
import nox.kiwami.connections.tracking.TrackerHub
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.source.ConfigurableSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.ceil

open class MangaReadFragment : Fragment() {
    private var screen = CatalogState()
    private val model: MediaDetailsViewModel by activityViewModels()

    private lateinit var media: Media

    private var start = 0
    private var end: Int? = null
    private var style: Int? = null
    private var reverse = false

    private lateinit var headerAdapter: MangaReadAdapter
    private lateinit var chapterAdapter: MangaChapterAdapter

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
            if ((style ?: PrefManager.getVal<Int>(PrefName.MangaDefaultView)) == 1)
                maxOf(4, resources.configuration.screenWidthDp / 100) else 1
        }
        mountCatalog(view as ComposeView, screen, R.string.details_chapters,
            CatalogActions({ chapterAdapter.clearSelection() }, { chapterAdapter.selectAll() },
                ::showSelectedChapterInfo, ::downloadSelectedChapters, ::deleteSelectedChapters,
                ::markSelectedRead, ::markSelectedUnread),
            ::refreshCatalog, { headerAdapter }, columns, { chapterAdapter.arr.size },
            { chapterAdapter.arr[it].uniqueNumber() }) { i, cards, _ ->
            val chapter = chapterAdapter.arr[i]
            val id = chapter.uniqueNumber()
            val active = isChapterDownloading(chapter)
            val downloaded = chapterAdapter.isDownloaded(chapter)
            val watched = (MediaNameAdapter.findChapterNumber(chapter.number) ?: Float.MAX_VALUE) <= (media.userProgress ?: -1)
            CatalogTile(cards, columns(), chapter.number, chapter.title,
                listOfNotNull(chapter.scanlator, chapterAdapter.formatDate(chapter.date)).joinToString("  "),
                null, LocalProgress.fraction(media.id, chapter.number), id in chapterAdapter.selectedChapters,
                watched, downloaded, active, chapter.progress,
                open = { if (chapterAdapter.isSelecting()) chapterAdapter.toggleSelection(chapter) else onMangaChapterClick(chapter) },
                select = { chapterAdapter.toggleSelection(chapter) },
                download = if (media.format == "LOCAL") null else ({
                    when {
                        active -> onMangaChapterStopDownloadClick(chapter)
                        downloaded -> onMangaChapterRemoveDownloadClick(chapter)
                        else -> onMangaChapterDownloadClick(chapter)
                    }
                }))
        }
        model.scrolledToTop.observe(viewLifecycleOwner) { if (it == true) screen.top++ }

        continueEp = model.continueMedia ?: false
        model.getMedia().observe(viewLifecycleOwner) {
            if (it != null) {
                if (this::media.isInitialized) {
                    if (it.manga != null && it.manga?.chapters == null) {
                        it.manga?.chapters = media.manga?.chapters
                    }
                }
                media = it
                if (loaded) headerAdapter.media = it
                screen.revision++

                if (media.format in setOf("MANGA", "ONE SHOT", "MANHWA", "MANHUA", "ONE_SHOT", "DOUJINSHI") || (media.format == "LOCAL" && media.manga != null) || (TrackerList.isActive() && media.format in setOf("NOVEL", "LIGHT_NOVEL"))) {
                    if (media.format != "LOCAL" || media.selected == null) {
                        media.selected = model.loadSelected(media)
                    }

                    style = media.selected!!.recyclerStyle
                    reverse = media.selected!!.recyclerReversed

                    if (!loaded) {
                        model.mangaReadSources = if (media.isAdult) HMangaSources else MangaSources

                        headerAdapter = MangaReadAdapter(it, this, model.mangaReadSources!!)
                        chapterAdapter =
                            MangaChapterAdapter(
                                style ?: PrefManager.getVal(PrefName.MangaDefaultView), media, this
                            )

                        for (download in downloadManager.mangaDownloadedTypes) {
                            if (media.compareName(download.titleName)) {
                                chapterAdapter.stopDownload(download.uniqueName)
                            }
                        }

                        setupSelectionUi()

                        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                            model.loadMangaChapters(media, media.selected!!.sourceIndex)
                        }
                        loaded = true
                    } else {
                        reload()
                    }
                } else {
                    screen.error =
                        getString(R.string.not_supported, media.format ?: "")
                }
            }
        }

        model.getMangaChapters().observe(viewLifecycleOwner) { _ ->
            updateChapters()
        }
    }

    fun onScanlatorsSelected() {
        updateChapters()
    }

    private val selectionBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (::chapterAdapter.isInitialized) chapterAdapter.clearSelection()
        }
    }

    private fun setupSelectionUi() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, selectionBackCallback)
        chapterAdapter.registerAdapterDataObserver(screen.observer)
        chapterAdapter.onSelectionChanged = { count ->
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
                    model.loadMangaChapters(media, media.selected!!.sourceIndex, invalidate = true)
                }
            } finally {
                screen.refreshing = false
            }
        }
    }

    private fun selectedChaptersInOrder(): List<MangaChapter> =
        chapterAdapter.arr.filter { chapterAdapter.selectedChapters.contains(it.uniqueNumber()) }

    private fun chapterNumberValue(chapter: MangaChapter): Float? =
        MediaNameAdapter.findChapterNumber(chapter.number)

    private fun isChapterDownloading(chapter: MangaChapter): Boolean =
        chapterAdapter.isDownloading(chapter.uniqueNumber()) || chapterAdapter.isDownloading(chapter.number)

    private fun showSelectedChapterInfo() {
        val chapters = selectedChaptersInOrder()
        if (chapters.isEmpty()) return
        val text = StringBuilder()
        chapters.forEach { ch ->
            text.append("Chapter ").append(ch.number)
            val title = ch.title
            if (!title.isNullOrBlank() && title != ch.number) text.append(" - ").append(title)
            text.append("\n")
            ch.scanlator?.takeIf { it.isNotBlank() }?.let {
                text.append("Scanlator: ").append(it).append("\n")
            }
            val date = chapterAdapter.formatDate(ch.date)
            if (date.isNotEmpty()) text.append("Uploaded: ").append(date).append("\n")
            when {
                isChapterDownloading(ch) -> text.append("Status: downloading\n")
                chapterAdapter.isDownloaded(ch) -> text.append("Status: downloaded\n")
            }
            ch.description?.takeIf { it.isNotBlank() }?.let { text.append(it).append("\n") }
            text.append("\n")
        }
        requireContext().customAlertDialog().apply {
            setTitle(if (chapters.size == 1) "Chapter info" else "${chapters.size} chapters")
            setMessage(text.toString().trim())
            setPosButton(R.string.ok)
            show()
        }
    }

    private fun markSelectedRead() {
        val target = selectedChaptersInOrder()
            .maxByOrNull { chapterNumberValue(it) ?: -1f } ?: return
        val value = chapterNumberValue(target) ?: run {
            toast("Couldn't read this chapter's number")
            return
        }
        if (value.toInt() <= (media.userProgress ?: -1)) {
            toast("Already marked as read")
            return
        }
        updateProgress(media, value.toString())
        chapterAdapter.clearSelection()
        view?.postDelayed({
            if (view != null && ::chapterAdapter.isInitialized) {
                chapterAdapter.refreshReadState()
            }
        }, 1500)
    }

    private fun markSelectedUnread() {
        val lowest = selectedChaptersInOrder()
            .mapNotNull { chapterNumberValue(it) }
            .minOrNull() ?: run {
            toast("Couldn't read the chapter number")
            return
        }
        val current = media.userProgress ?: 0
        if (lowest > current.toFloat()) {
            toast("Selected chapters are already unread")
            return
        }
        // Chapters up to the progress number count as read, so step back to just before the lowest one
        val newProgress = (kotlin.math.ceil(lowest).toInt() - 1).coerceAtLeast(0)
        if (PrefManager.getVal<Boolean>(PrefName.Incognito)) {
            toast("Not available in incognito mode")
            return
        }
        if (!TrackerAccounts.canSaveProgress) {
            toast("Can't change progress right now")
            return
        }
        requireContext().customAlertDialog().apply {
            setTitle("Mark as unread")
            setMessage("Trackers save a single progress number, so this sets your progress back to chapter $newProgress. Continue?")
            setPosButton(R.string.yes) {
                val status = if (media.userStatus == "REPEATING") "REPEATING" else "CURRENT"
                chapterAdapter.clearSelection()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Anilist.applyLocalProgressChange(media.anime != null, newProgress - (media.userProgress ?: 0))
                        TrackerHub.saveEntry(media.id, newProgress, status = status, isAnime = media.anime != null)
                        media.userProgress = newProgress
                        Anilist.query.invalidateUserStatusCache()
                        Refresh.all()
                        withContext(Dispatchers.Main) {
                            if (view != null && ::chapterAdapter.isInitialized) {
                                chapterAdapter.refreshReadState()
                            }
                            toast("Progress set to chapter $newProgress")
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

    private fun downloadSelectedChapters() {
        if (!DownloaderGate.require()) return
        val toDownload = selectedChaptersInOrder().filter {
            !isChapterDownloading(it) && !chapterAdapter.isDownloaded(it)
        }
        if (toDownload.isEmpty()) {
            toast("Selected chapters are already downloaded")
            return
        }
        chapterAdapter.clearSelection()
        toDownload.forEach { onMangaChapterDownloadClick(it) }
    }

    private fun deleteSelectedChapters() {
        val affected = selectedChaptersInOrder().filter {
            isChapterDownloading(it) || chapterAdapter.isDownloaded(it)
        }
        if (affected.isEmpty()) {
            toast("None of the selected chapters are downloaded")
            return
        }
        requireContext().customAlertDialog().apply {
            setTitle("Delete downloads")
            setMessage("Delete or cancel the downloads of ${affected.size} chapter(s)?")
            setPosButton(R.string.yes) {
                chapterAdapter.clearSelection()
                affected.forEach {
                    if (isChapterDownloading(it)) onMangaChapterStopDownloadClick(it)
                    else onMangaChapterRemoveDownloadClick(it)
                }
            }
            setNegButton(R.string.no)
            show()
        }
    }

    fun multiDownload(n: Int) {
        if (!DownloaderGate.require()) return
        lifecycleScope.launch {
            val selected = media.userProgress ?: 0
            val chapters = media.manga?.chapters?.values?.toList()
            if (chapters.isNullOrEmpty() || n < 1) return@launch
            val progressChapterIndex = (chapters.indexOfFirst {
                MediaNameAdapter.findChapterNumber(it.number)?.toInt() == selected
            } + 1).coerceAtLeast(0)
            val endIndex = (progressChapterIndex + n).coerceAtMost(chapters.size)
            val chaptersToDownload = chapters.subList(progressChapterIndex, endIndex)
            for (chapter in chaptersToDownload) {
                try {
                    downloadChapterSequentially(chapter)
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), "Failed to download chapter: ${chapter.title}", Toast.LENGTH_SHORT).show()
                }
            }
            Toast.makeText(requireContext(), "All downloads completed!", Toast.LENGTH_SHORT).show()
        }
    }
    private suspend fun downloadChapterSequentially(chapter: MangaChapter) {
        withContext(Dispatchers.IO) {
            onMangaChapterDownloadClick(chapter)
            delay(2000)
        }
    }


    private fun updateChapters() {
        val loadedChapters = model.getMangaChapters().value
        if (loadedChapters != null) {
            val chapters = loadedChapters[media.selected!!.sourceIndex]
            if (chapters != null) {
                headerAdapter.updateManualProgress(
                    TrackerList.isActive() && !model.trackerChapterCountKnown
                )
                headerAdapter.options = getScanlators(chapters)
                val filteredChapters =
                    if (model.mangaReadSources?.get(media.selected!!.sourceIndex) is OfflineMangaParser) {
                        chapters
                    } else {
                        chapters.filterNot { (_, chapter) ->
                            chapter.scanlator in headerAdapter.hiddenScanlators
                        }
                    }

                media.manga?.chapters = filteredChapters.toMutableMap()

                val total = filteredChapters.size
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
                    val arr = filteredChapters.keys.toTypedArray()
                    val stored = ceil((total).toDouble() / limit).toInt()

                    val targetChpNum = headerAdapter.continueTargetNumber(filteredChapters.values)

                    var targetIndex = arr.indexOfFirst { key ->
                        val chObj = filteredChapters[key]
                        val num = MediaNameAdapter.findChapterNumber(chObj?.number ?: key)
                        num != null && (num == targetChpNum || num.toInt() == targetChpNum.toInt())
                    }
                    if (targetIndex == -1) {
                        val targetIdx = targetChpNum.toInt() - 1
                        if (targetIdx in arr.indices) {
                            targetIndex = targetIdx
                        }
                    }

                    val targetChip = if (targetIndex >= 0) (targetIndex / limit).coerceIn(0, stored - 1) else 0
                    val position = if (media.selected!!.chip == 0 && targetChip > 0) {
                        media.selected!!.chip = targetChip
                        targetChip
                    } else {
                        clamp(media.selected!!.chip, 0, stored - 1)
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

    private fun getScanlators(chap: MutableMap<String, MangaChapter>?): List<String> {
        val scanlators = mutableListOf<String>()
        if (chap != null) {
            val chapters = chap.values
            for (chapter in chapters) {
                scanlators.add(chapter.scanlator ?: "Unknown")
            }
        }
        return scanlators.distinct()
    }

    fun onSourceChange(i: Int, userChosen: Boolean = false): MangaParser {
        media.manga?.chapters = null
        reload()
        val selected = model.loadSelected(media)
        model.mangaReadSources?.get(selected.sourceIndex)?.showUserTextListener = null
        selected.sourceIndex = i
        if (userChosen) selected.sourceChosen = true
        selected.server = null
        model.saveSelected(media.id, selected)
        media.selected = selected
        return model.mangaReadSources?.get(i)!!
    }

    fun onLangChange(i: Int, saveName: String) {
        val selected = model.loadSelected(media)
        selected.langIndex = i
        model.saveSelected(media.id, selected)
        media.selected = selected
        PrefManager.removeCustomVal("${saveName}_${media.id}")
    }

    fun onScanlatorChange(list: List<String>) {
        val selected = model.loadSelected(media)
        selected.scanlators = list
        model.saveSelected(media.id, selected)
        media.selected = selected
    }

    fun loadChapters(i: Int, invalidate: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) { model.loadMangaChapters(media, i, invalidate) }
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

    fun openSettings(pkg: MangaExtension.Installed) {
        val allSettings = pkg.sources.filterIsInstance<ConfigurableSource>()
        if (allSettings.isEmpty()) {
            Toast.makeText(requireContext(), "Source is not configurable", Toast.LENGTH_SHORT)
                .show()
            return
        }
        fun openSheet(setting: ConfigurableSource) {
            SourceSettingsSheet.show(
                requireActivity().supportFragmentManager,
                "Extension settings",
                pkg.name
            ) {
                MangaSourcePreferencesFragment().getInstance(setting.id) {
                    loadChapters(media.selected!!.sourceIndex, true)
                }
            }
        }
        if (allSettings.size > 1) {
            val names = allSettings.map { LanguageMapper.getLanguageName(it.lang) }.toTypedArray()
            requireContext().customAlertDialog().apply {
                setTitle("Select a Source")
                singleChoiceItems(names) { which -> openSheet(allSettings[which]) }
                show()
            }
        } else {
            openSheet(allSettings[0])
        }
    }

    fun showManualProgress() {
        val context = requireContext()
        val input = android.widget.EditText(context).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = context.getString(R.string.manual_progress_hint)
            gravity = android.view.Gravity.CENTER
            val side = (24 * context.resources.displayMetrics.density).toInt()
            setPadding(side, paddingTop, side, paddingBottom)
        }
        context.customAlertDialog().apply {
            setTitle(R.string.manual_progress_title)
            setMessage(R.string.manual_progress_message)
            setCustomView(input)
            setPosButton(R.string.ok) {
                val number = input.text?.toString()?.trim()?.toIntOrNull()
                if (number != null && number > 0) {
                    TrackerProgressDialog.show(context, media, number.toString()) {
                        if (view != null && ::chapterAdapter.isInitialized) {
                            chapterAdapter.refreshReadState()
                        }
                    }
                }
            }
            setNegButton(R.string.cancel)
            show()
        }
    }

    fun onMangaChapterClick(i: MangaChapter) {
        model.continueMedia = false
        if (TrackerList.isActive()) {
            TrackerProgressDialog.show(requireContext(), media, i.number) {
                if (view != null && ::chapterAdapter.isInitialized) {
                    chapterAdapter.refreshReadState()
                }
            }
            return
        }
        media.manga?.chapters?.get(i.uniqueNumber())?.let {
            media.manga?.selectedChapter = i
            model.saveSelected(media.id, media.selected!!)
            ContinueTracker.stampManga(media, MediaNameAdapter.findChapterNumber(i.number), i.number)
            ChapterLoaderDialog.newInstance(it, true)
                .show(requireActivity().supportFragmentManager, "dialog")
        }
    }

    fun onMangaChapterDownloadClick(i: MangaChapter) {
        if (!DownloaderGate.require()) return
        activity?.let {
            if (!isNotificationPermissionGranted()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ActivityCompat.requestPermissions(
                        it,
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        1
                    )
                }
            }
            fun continueDownload() {
                if (PrefManager.getVal<Boolean>(PrefName.DownloadWifiOnly) && !nox.kiwami.isWifiConnected(requireContext())) {
                    snackString(getString(R.string.download_wifi_only_warning))
                    return
                }
                val uniqueNum = i.uniqueNumber()
                if (chapterAdapter.isDownloading(uniqueNum) || chapterAdapter.isDownloaded(uniqueNum)) {
                    return
                }
                chapterAdapter.startDownload(uniqueNum)
                model.continueMedia = false
                media.manga?.chapters?.get(uniqueNum)?.let { chapter ->
                    val parser =
                        model.mangaReadSources?.get(media.selected!!.sourceIndex) as? DynamicMangaParser
                    parser?.let {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val images = parser.imageList(chapter.sChapter)

                                val downloadTask = MangaDownloaderService.DownloadTask(
                                    title = media.mainName(),
                                    chapter = chapter.number,
                                    scanlator = chapter.scanlator ?: "Unknown",
                                    imageData = images,
                                    sourceMedia = media,
                                    retries = 25,
                                    simultaneousDownloads = 2
                                )

                                val isAlreadyQueued = MangaServiceDataSingleton.downloadQueue.any { it.title == media.mainName() && (it.chapter == chapter.number || it.chapter == chapter.title) } ||
                                                      MangaServiceDataSingleton.currentTasks.any { it.title == media.mainName() && (it.chapter == chapter.number || it.chapter == chapter.title) }
                                if (!isAlreadyQueued) {
                                    MangaServiceDataSingleton.downloadQueue.offer(downloadTask)
                                }

                                val intent = Intent(context, MangaDownloaderService::class.java)
                                withContext(Dispatchers.Main) {
                                    ContextCompat.startForegroundService(requireContext(), intent)
                                }
                                MangaServiceDataSingleton.isServiceRunning = true
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    chapterAdapter.purgeDownload(uniqueNum)
                                }
                            }
                        }
                    }
                }
            }
            if (!hasDirAccess(it)) {
                (it as MediaDetailsActivity).accessAlertDialog(it.launcher) { success ->
                    if (success) {
                        continueDownload()
                    } else {
                        snackString(getString(R.string.download_permission_required))
                    }
                }
            } else {
                continueDownload()
            }
        }
    }

    private fun isNotificationPermissionGranted(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ActivityCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }


    fun onMangaChapterRemoveDownloadClick(i: MangaChapter) {
        downloadManager.removeDownload(
            DownloadedType(
                media.mainName(),
                i.number,
                MediaType.MANGA,
                scanlator = i.scanlator ?: "Unknown"
            )
        ) {
            chapterAdapter.deleteDownload(i)
            val isOffline = model.mangaReadSources?.get(media.selected?.sourceIndex ?: 0) is OfflineMangaParser
            if (isOffline) {
                model.invalidateMangaSource(media.selected?.sourceIndex ?: 0)
                loadChapters(media.selected?.sourceIndex ?: 0, true)
            }
        }
    }

    fun onMangaChapterStopDownloadClick(i: MangaChapter) {
        val cancelIntent = Intent().apply {
            action = MangaDownloaderService.ACTION_CANCEL_DOWNLOAD
            putExtra(MangaDownloaderService.EXTRA_CHAPTER, i.number)
        }
        requireContext().sendBroadcast(cancelIntent)

        downloadManager.removeDownload(
            DownloadedType(
                media.mainName(),
                i.number,
                MediaType.MANGA,
                scanlator = i.scanlator ?: "Unknown"
            )
        ) {
            chapterAdapter.purgeDownload(i.uniqueNumber())
            chapterAdapter.purgeDownload(i.number)
        }
    }

    private val downloadStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!this@MangaReadFragment::chapterAdapter.isInitialized) return
            if (intent.getIntExtra("mediaId", -1) != media.id) return
            when (intent.action) {
                ACTION_DOWNLOAD_STARTED -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_CHAPTER_NUMBER)
                    chapterNumber?.let { chapterAdapter.startDownload(it) }
                }

                ACTION_DOWNLOAD_FINISHED -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_CHAPTER_NUMBER)
                    chapterNumber?.let { chapterAdapter.stopDownload(it) }
                    loadDownloadSizes()
                }

                ACTION_DOWNLOAD_FAILED -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_CHAPTER_NUMBER)
                    chapterNumber?.let {
                        chapterAdapter.purgeDownload(it)
                    }
                }

                ACTION_DOWNLOAD_PROGRESS -> {
                    val chapterNumber = intent.getStringExtra(EXTRA_CHAPTER_NUMBER)
                    val progress = intent.getIntExtra("progress", 0)
                    val downloadedBytes = intent.getLongExtra(EXTRA_DOWNLOADED_BYTES, -1L)
                    val estimatedTotalBytes = intent.getLongExtra(EXTRA_ESTIMATED_TOTAL_BYTES, -1L)
                    chapterNumber?.let {
                        chapterAdapter.updateDownloadProgress(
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


    private fun loadDownloadSizes() {
        val appContext = context?.applicationContext ?: return
        val targets = downloadManager.mangaDownloadedTypes.filter { media.compareName(it.titleName) }
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            for (download in targets) {
                if (chapterAdapter.hasDownloadedSize(download.uniqueName)) continue
                val bytes = DownloadsManager.getDirSize(
                    appContext,
                    MediaType.MANGA,
                    download.titleName,
                    download.chapterName
                )
                withContext(Dispatchers.Main) {
                    if (view == null) return@withContext
                    chapterAdapter.setDownloadedSize(download.uniqueName, bytes)
                    chapterAdapter.setDownloadedSize(download.chapterName, bytes)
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
            media.manga?.chapters?.values?.maxOfOrNull {
                MediaNameAdapter.findChapterNumber(it.number) ?: 0f
            } ?: 0f
        selected.latest =
            media.userProgress?.toFloat()?.takeIf { selected.latest < it } ?: selected.latest

        model.saveSelected(media.id, selected)
        headerAdapter.handleChapters()
        setupSelectionUi()
        var arr: ArrayList<MangaChapter> = arrayListOf()
        if (media.manga!!.chapters != null) {
            val end = if (end != null && end!! < media.manga!!.chapters!!.size) end else null
            arr.addAll(
                media.manga!!.chapters!!.values.toList()
                    .slice(start..(end ?: (media.manga!!.chapters!!.size - 1)))
            )
            if (reverse)
                arr = (arr.reversed() as? ArrayList<MangaChapter>) ?: arr
        }
        val newType = style ?: PrefManager.getVal(PrefName.MangaDefaultView)

        val old = chapterAdapter.arr
        val sameList = old.isNotEmpty() &&
            old.size == arr.size &&
            chapterAdapter.currentType == newType &&
            old.indices.all { old[it].uniqueNumber() == arr[it].uniqueNumber() }
        if (sameList) {
            chapterAdapter.softUpdate(arr)
            for (download in downloadManager.mangaDownloadedTypes) {
                if (media.compareName(download.titleName)) {
                    chapterAdapter.markDownloaded(download.uniqueName)
                    chapterAdapter.markDownloaded(download.chapterName)
                }
            }
            loadDownloadSizes()
            return
        }

        chapterAdapter.clearSelection()
        chapterAdapter.notifyItemRangeRemoved(0, chapterAdapter.arr.size)
        chapterAdapter.arr = arr
        chapterAdapter.updateType(newType)

        for (download in downloadManager.mangaDownloadedTypes) {
            if (media.compareName(download.titleName)) {
                chapterAdapter.stopDownload(download.uniqueName)
                chapterAdapter.stopDownload(download.chapterName)
            }
        }

        chapterAdapter.notifyItemRangeInserted(0, arr.size)
        loadDownloadSizes()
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
        if (screen.ready) chapterAdapter.unregisterAdapterDataObserver(screen.observer)
        selectionBackCallback.isEnabled = false
        loaded = false
        super.onDestroyView()
    }

    override fun onDestroy() {
        model.mangaReadSources?.flushText()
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
        const val EXTRA_CHAPTER_NUMBER = "extra_chapter_number"
        const val EXTRA_DOWNLOADED_BYTES = "extra_downloaded_bytes"
        const val EXTRA_ESTIMATED_TOTAL_BYTES = "extra_estimated_total_bytes"
    }
}
