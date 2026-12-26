package nox.kiwami.media.manga

import nox.kiwami.addons.download.DownloaderGate
import nox.kiwami.media.TrackerList
import androidx.lifecycle.lifecycleScope
import android.content.Intent
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat.getString
import androidx.core.content.ContextCompat.startActivity
import nox.kiwami.R
import nox.kiwami.currContext
import nox.kiwami.databinding.DialogLayoutBinding
import nox.kiwami.media.Media
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.SourcePicker
import nox.kiwami.media.SourceSearchDialogFragment
import nox.kiwami.openSettings
import nox.kiwami.util.LanguageMapper
import nox.kiwami.webview.CookieCatcher
import nox.kiwami.parsers.DynamicMangaParser
import nox.kiwami.parsers.MangaReadSources
import nox.kiwami.settings.FAQActivity
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.WebViewUtil
import kotlinx.coroutines.launch


class MangaReadAdapter(
    var media: Media,
    private val fragment: MangaReadFragment,
    private val mangaReadSources: MangaReadSources
) : nox.kiwami.media.CatalogHeader() {
    private var autoSelect = true
    private var source = media.selected!!.sourceIndex
    init {
        onPage = fragment::onChipClicked
        onScan = {
            fragment.onScanlatorChange(it)
            fragment.onScanlatorsSelected()
        }
        filter = ::showFilterDialog
        reset = ::resetProgress
        faq = { fragment.startActivity(Intent(fragment.requireContext(), FAQActivity::class.java)) }
        hiddenScanlators = media.selected?.scanlators?.toMutableList() ?: mutableListOf()
        if (!TrackerList.isActive() && media.format != "LOCAL") {
            search = { SourceSearchDialogFragment().show(fragment.requireActivity().supportFragmentManager, null) }
            choose = ::openPicker
            bind(source, media.selected!!.langIndex)
        }
        onManual = fragment::showManualProgress
    }

    fun clearBinding() {
        if (source in mangaReadSources.names.indices) mangaReadSources[source].showUserTextListener = null
    }

    private fun bind(index: Int, lang: Int) {
        name = mangaReadSources.names.getOrNull(index) ?: return
        source = index
        val parser = mangaReadSources[index]
        status = parser.showUserText.orEmpty()
        parser.showUserTextListener = { text ->
            fragment.lifecycleScope.launch { if (index == source) status = text.orEmpty() }
        }
        val dynamic = parser as? DynamicMangaParser
        configure = null
        languages = emptyList()
        if (dynamic != null) {
            configure = { fragment.openSettings(dynamic.extension) }
            languages = dynamic.extension.sources.map { LanguageMapper.getLanguageName(it.lang) }
            language = if (lang in languages.indices) lang else 0
            dynamic.sourceLanguage = language
            onLanguage = { i ->
                dynamic.sourceLanguage = i
                fragment.onLangChange(i, dynamic.saveName)
                fragment.onSourceChange(index)
                bind(index, i)
                fragment.loadChapters(index, true)
            }
        }
    }

    private fun openPicker() {
        autoSelect = false
        val names = mangaReadSources.names.filter { it != "Local" }
        SourcePicker.show(fragment.requireContext(), names.map { label ->
            val extension = (mangaReadSources[mangaReadSources.names.indexOf(label)] as? DynamicMangaParser)?.extension
            SourcePicker.Item(label, SourcePicker.subtitle(extension?.lang, extension?.versionName, extension?.isNsfw == true))
        }, name, "manga", { pick(mangaReadSources.names.indexOf(names[it])) }, {})
    }

    private fun pick(index: Int) {
        if (index !in mangaReadSources.names.indices) return
        hiddenScanlators = mutableListOf()
        startLoading()
        fragment.onSourceChange(index, true)
        bind(index, 0)
        fragment.loadChapters(index, index == mangaReadSources.names.lastIndex)
    }

    private fun emptySource() {
        if (!autoSelect || TrackerList.isActive() || media.format == "LOCAL" ||
            !PrefManager.getVal<Boolean>(PrefName.SearchSources)) return
        val next = (source + 1 until mangaReadSources.names.size).firstOrNull { mangaReadSources.names[it] != "Local" } ?: return
        fragment.activity?.window?.decorView?.post { if (fragment.isAdded && total == 0 && !busy && next > source) pick(next) }
    }

    private fun resetProgress() {
        fragment.requireContext().customAlertDialog().apply {
            setTitle(" Delete Progress for all chapters of ${media.nameRomaji}")
            setMessage("This will delete all the locally stored progress for chapters")
            setPosButton(R.string.ok) {
                clearCustomValsForMedia("${media.id}", "_Chapter")
                clearCustomValsForMedia("${media.id}", "_Vol")
                snackString("Deleted the progress of Chapters for ${media.nameRomaji}")
            }
            setNegButton(R.string.no)
            show()
        }
    }

    private fun showFilterDialog() {
        val dialogBinding = DialogLayoutBinding.inflate(fragment.layoutInflater)
        var refresh = false
        var run = false
        var reversed = media.selected!!.recyclerReversed
        var style =
            media.selected!!.recyclerStyle ?: PrefManager.getVal(PrefName.MangaDefaultView)
        dialogBinding.apply {
            mediaSourceTop.rotation = if (reversed) -90f else 90f
            sortText.text = if (reversed) "Down to Up" else "Up to Down"
            mediaSourceTop.setOnClickListener {
                reversed = !reversed
                mediaSourceTop.rotation = if (reversed) -90f else 90f
                sortText.text = if (reversed) "Down to Up" else "Up to Down"
                run = true
            }

            mediaSourceGrid.visibility = View.GONE
            var selected = when (style) {
                0 -> mediaSourceList
                1 -> mediaSourceCompact
                else -> mediaSourceList
            }
            when (style) {
                0 -> layoutText.setText(R.string.list)
                1 -> layoutText.setText(R.string.compact)
                else -> mediaSourceList
            }
            selected.alpha = 1f
            fun selected(it: ImageButton) {
                selected.alpha = 0.33f
                selected = it
                selected.alpha = 1f
            }
            mediaSourceList.setOnClickListener {
                selected(it as ImageButton)
                style = 0
                layoutText.setText(R.string.list)
                run = true
            }
            mediaSourceCompact.setOnClickListener {
                selected(it as ImageButton)
                style = 1
                layoutText.setText(R.string.compact)
                run = true
            }
            mediaWebviewContainer.setOnClickListener {
                if (!WebViewUtil.supportsWebView(fragment.requireContext())) {
                    toast(R.string.webview_not_installed)
                }
                if (mangaReadSources.names.isNotEmpty() && source in 0 until mangaReadSources.names.size) {
                    val sourceAHH = mangaReadSources[source] as? DynamicMangaParser
                    val sourceHttp = sourceAHH?.extension?.sources?.firstOrNull() as? HttpSource
                    val url = sourceHttp?.baseUrl
                    url?.let {
                        refresh = true
                        val headersMap = try {
                            sourceHttp.headers.toMultimap()
                                .mapValues { it.value.getOrNull(0) ?: "" }
                        } catch (e: Exception) {
                            emptyMap()
                        }
                        val intent =
                            Intent(fragment.requireContext(), CookieCatcher::class.java)
                                .putExtra("url", url)
                                .putExtra("headers", headersMap as HashMap<String, String>)
                        startActivity(fragment.requireContext(), intent, null)
                    }
                }
            }

            if (!DownloaderGate.isEnabled()) animeDownloadContainer.visibility = View.GONE
            if (media.format == "LOCAL") {
                animeDownloadContainer.visibility = View.GONE
                mediaWebviewContainer.visibility = View.GONE
            } else {
                mediaDownloadTop.visibility = View.VISIBLE
                mediaDownloadTop.setOnClickListener {
                    fragment.requireContext().customAlertDialog().apply {
                        setTitle("Multi Chapter Downloader")
                    setMessage("Enter the number of chapters to download")
                    val input = View.inflate(currContext(), R.layout.dialog_layout, null)
                    val editText = input.findViewById<EditText>(R.id.downloadNo)
                    setCustomView(input)
                    setPosButton(R.string.ok) {
                        val value = editText.text.toString().toIntOrNull()
                        if (value != null && value > 0) {
                            downloadNo.setText(value.toString(), TextView.BufferType.EDITABLE)
                            fragment.multiDownload(value)
                        } else {
                            toast("Please enter a valid number")
                        }
                    }
                    setNegButton(R.string.cancel)
                    show()
                }
            }
            }
            resetProgress.setOnClickListener {
                fragment.requireContext().customAlertDialog().apply {
                    setTitle(" Delete Progress for all chapters of ${media.nameRomaji}")
                    setMessage("This will delete all the locally stored progress for chapters")
                    setPosButton(R.string.ok) {
                        clearCustomValsForMedia("${media.id}", "_Chapter")
                        clearCustomValsForMedia("${media.id}", "_Vol")

                        snackString("Deleted the progress of Chapters for ${media.nameRomaji}")
                    }
                    setNegButton(R.string.no)
                    show()
                }
            }
            resetProgressDef.text = getString(currContext()!!, R.string.clear_stored_chapter)

            fragment.requireContext().customAlertDialog().apply {
                setTitle("Options")
                setCustomView(root)
                setPosButton("OK") {
                    if (run) fragment.onIconPressed(style, reversed)
                    val value = downloadNo.text.toString().toIntOrNull()
                    if (value != null && value > 0) {
                        fragment.multiDownload(value)
                    }
                    if (refresh) fragment.loadChapters(source, true)
                }
                setNegButton("Cancel") {
                    if (refresh) fragment.loadChapters(source, true)
                }
                show()
            }
        }
    }

    private fun clearCustomValsForMedia(mediaId: String, suffix: String) {
        val customVals = PrefManager.getAllCustomValsForMedia("$mediaId$suffix")
        customVals.forEach { (key) ->
            PrefManager.removeCustomVal(key)
        }
    }

    private val continueThreshold = 0.8f

    private fun savedProgressRatio(chapterNumber: String): Float? {
        val clean = MediaNameAdapter.findChapterNumber(chapterNumber)?.let {
            if (it % 1 == 0f) it.toInt().toString() else it.toString()
        }
        val curr = PrefManager.getNullableCustomVal("${media.id}_$chapterNumber", null, Long::class.java)
            ?: clean?.let { PrefManager.getNullableCustomVal("${media.id}_$it", null, Long::class.java) }
        val max = PrefManager.getNullableCustomVal("${media.id}_${chapterNumber}_max", null, Long::class.java)
            ?: clean?.let { PrefManager.getNullableCustomVal("${media.id}_${it}_max", null, Long::class.java) }
        if (curr == null || max == null || max <= 0L) return null
        return curr.toFloat() / max.toFloat()
    }

    private fun appChapterNumber(): Int =
        PrefManager.getNullableCustomVal("${media.id}_current_chp", null, String::class.java)
            ?.let { MediaNameAdapter.findChapterNumber(it)?.toInt() ?: it.toIntOrNull() }
            ?: PrefManager.getNullableCustomVal("${media.id}_current_chp_num", null, String::class.java)?.toIntOrNull()
            ?: 1

    fun continueTargetNumber(chapters: Collection<MangaChapter>): Float {
        val anilistEp = (media.userProgress ?: 0).plus(1)
        val appEp = appChapterNumber()
        val appChapter = chapters.find { ch ->
            MediaNameAdapter.findChapterNumber(ch.number)?.toInt() == appEp
        } ?: chapters.elementAtOrNull(appEp - 1)
        val appChapterActive = appChapter != null &&
            (savedProgressRatio(appChapter.number)?.let { it < continueThreshold } ?: false)
        return (if (anilistEp > appEp && !appChapterActive) anilistEp else appEp).toFloat()
    }

    fun handleChapters() {
        resume = null
        val chapters = media.manga?.chapters
        busy = chapters == null
        total = chapters?.size ?: 0
        if (chapters == null) return
        if (chapters.isEmpty()) return emptySource()
        val filteredChapters = chapters
        val appEp = appChapterNumber()

        val maxAvailableChapter = filteredChapters.values.maxOfOrNull {
            MediaNameAdapter.findChapterNumber(it.number) ?: 0f
        } ?: filteredChapters.size.toFloat()

        if (media.userProgress != null && media.userProgress!!.toFloat() >= maxAvailableChapter && (media.userProgress ?: 0) >= appEp) {

            fragment.showSkeleton(false)
            return
        }

        val targetChpNum = continueTargetNumber(filteredChapters.values)

        var continueChap = filteredChapters.values.find { ch ->
            val num = MediaNameAdapter.findChapterNumber(ch.number)
            num != null && (num == targetChpNum || num.toInt() == targetChpNum.toInt())
        } ?: filteredChapters.values.elementAtOrNull(targetChpNum.toInt() - 1)

        var chapter = continueChap ?: return
        if ((nox.kiwami.media.LocalProgress.fraction(media.id, chapter.number) ?: 0f) > continueThreshold) {
            val list = filteredChapters.values.toList()
            chapter = list.getOrNull(list.indexOf(chapter) + 1) ?: return
        }
        resumeImage = media.banner ?: media.cover
        resume = fragment.getString(R.string.continue_chapter, chapter.number, chapter.title.orEmpty())
        onResume = { fragment.onMangaChapterClick(chapter) }
        if (fragment.continueEp && (nox.kiwami.media.LocalProgress.fraction(media.id, chapter.number) ?: 0f) < continueThreshold) {
            fragment.continueEp = false
            onResume()
        }
    }
}
