package nox.kiwami.media.novel

import nox.kiwami.addons.download.DownloaderGate
import android.content.Intent
import android.view.View
import android.widget.ImageButton
import androidx.core.content.ContextCompat.startActivity
import nox.kiwami.R
import nox.kiwami.databinding.DialogLayoutBinding
import nox.kiwami.media.Media
import nox.kiwami.parsers.ShowResponse
import nox.kiwami.parsers.NovelReadSources
import nox.kiwami.webview.CookieCatcher
import nox.kiwami.settings.FAQActivity
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.util.customAlertDialog
import eu.kanade.tachiyomi.util.system.WebViewUtil

class NovelReadAdapter(
    var media: Media,
    private val fragment: NovelReadFragment,
    private val novelReadSources: NovelReadSources
) : nox.kiwami.media.CatalogHeader() {
    init {
        filter = ::showFilterDialog
        onPage = fragment::onChipClicked
        faq = { fragment.startActivity(Intent(fragment.requireContext(), FAQActivity::class.java)) }
        onQuery = { fragment.search(it, fragment.source, true) }
        if (media.format != "LOCAL_NOVEL" && media.format != "LOCAL") {
            choose = {
                val names = novelReadSources.names.filter { it != "Local" }
                nox.kiwami.media.SourcePicker.show(fragment.requireContext(),
                    names.map { nox.kiwami.media.SourcePicker.Item(it, "") }, name, "novel", { index ->
                        val actual = novelReadSources.names.indexOf(names[index])
                        fragment.onSourceChange(actual)
                        bind(actual)
                        fragment.search(fragment.searchQuery, actual, true)
                    }, {})
            }
            bind(fragment.source)
        }
    }

    private fun bind(index: Int) {
        name = novelReadSources.names.getOrNull(index) ?: return
        val parser = novelReadSources[index]
        status = media.mainName()
        query = if (name == "Local" || name == "Downloaded" || parser is nox.kiwami.parsers.novel.LnReaderNovelParser)
            null else fragment.searchQuery
        configure = if (parser is nox.kiwami.parsers.novel.DynamicNovelParser) ({
            fragment.openSettings(parser.extension)
        }) else null
        search = {
                val dialog = nox.kiwami.media.SourceSearchDialogFragment().apply {
                    isNovel = true
                    media = fragment.media
                    onSourceSelected = { selected ->
                        val isLnReader = fragment.model.novelSources[fragment.source] is nox.kiwami.parsers.novel.LnReaderNovelParser
                        if (isLnReader) {
                            fragment.overrideNovelSource(selected)
                        } else {
                            fragment.resetChapterState()
                            fragment.onNovelClick(selected)
                        }
                    }
                }
                dialog.show(fragment.requireActivity().supportFragmentManager, "SourceSearchDialogFragment")
        }
    }

    fun clearBinding() {}

    private fun showFilterDialog() {
        val dialogBinding = DialogLayoutBinding.inflate(fragment.layoutInflater)
        var run = false
        var reversed = fragment.reverse
        var style = fragment.style

        dialogBinding.apply {

            mediaSourceTop.rotation = if (reversed) -90f else 90f
            sortText.text = if (reversed) "Down to Up" else "Up to Down"
            mediaSourceTop.setOnClickListener {
                reversed = !reversed
                mediaSourceTop.rotation = if (reversed) -90f else 90f
                sortText.text = if (reversed) "Down to Up" else "Up to Down"
                run = true
            }


            mediaSourceGrid.visibility = View.VISIBLE
            var selected = when (style) {
                0 -> mediaSourceList
                1 -> mediaSourceCompact
                2 -> mediaSourceGrid
                else -> mediaSourceGrid
            }
            when (style) {
                0 -> layoutText.setText(R.string.list)
                1 -> layoutText.setText(R.string.compact)
                2 -> layoutText.text = "Cover"
                else -> layoutText.text = "Cover"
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
            mediaSourceGrid.setOnClickListener {
                selected(it as ImageButton)
                style = 2
                layoutText.text = "Cover"
                run = true
            }


            if (fragment.media.format == "LOCAL") {
                animeDownloadContainer.visibility = View.GONE
            } else {
                animeDownloadContainer.visibility =
                    if (DownloaderGate.isEnabled()) View.VISIBLE else View.GONE
                mediaDownloadTop.visibility = View.VISIBLE
                mediaDownloadTop.setOnClickListener {
                    fragment.requireContext().customAlertDialog().apply {
                        setTitle("Multi Chapter Downloader")
                        setMessage("Enter the number of chapters to download")
                        val input = View.inflate(nox.kiwami.currContext(), R.layout.dialog_layout, null)
                        val editText = input.findViewById<android.widget.EditText>(R.id.downloadNo)
                        setCustomView(input)
                        setPosButton(R.string.ok) {
                            val value = editText.text.toString().toIntOrNull()
                            if (value != null && value > 0) {
                                downloadNo.setText(value.toString(), android.widget.TextView.BufferType.EDITABLE)
                                fragment.multiDownload(value)
                            } else {
                                nox.kiwami.toast("Please enter a valid number")
                            }
                        }
                        setNegButton(R.string.cancel)
                        show()
                    }
                }
            }
            val currentSource = fragment.source
            val isLocal = currentSource in 0 until novelReadSources.names.size && (novelReadSources.names[currentSource] == "Local" || novelReadSources.names[currentSource] == "Downloaded")
            if (isLocal) {
                mediaWebviewContainer.visibility = View.GONE
            } else {
                mediaWebviewContainer.visibility = View.VISIBLE
                mediaWebviewContainer.setOnClickListener {
                    if (!WebViewUtil.supportsWebView(fragment.requireContext())) {
                        nox.kiwami.toast(R.string.webview_not_installed)
                        return@setOnClickListener
                    }
                    val src = fragment.source
                    if (novelReadSources.names.isNotEmpty() && src in 0 until novelReadSources.names.size) {
                        val currentParser = novelReadSources[src]
                        val url = currentParser?.hostUrl?.takeIf { it.isNotBlank() && it != "Empty" && it != "Offline" }
                        url?.let {
                            val intent = Intent(fragment.requireContext(), CookieCatcher::class.java)
                                .putExtra("url", it)
                                .putExtra("headers", hashMapOf<String, String>())
                            fragment.requireContext().startActivity(intent)
                        }
                    }
                }
            }


            resetProgressDef.text = "Clear stored chapter details"
            resetProgress.setOnClickListener {
                fragment.requireContext().customAlertDialog().apply {
                    setTitle("Delete Progress for all chapters of ${fragment.media.nameRomaji}")
                    setMessage("This will delete all the locally stored progress for chapters")
                    setPosButton(R.string.ok) {
                        val prefix = "${fragment.media.id}_"
                        val regex = Regex("^${prefix}\\d+$")
                        PrefManager.getAllCustomValsForMedia(prefix)
                            .keys
                            .filter { it.matches(regex) }
                            .onEach { key -> PrefManager.removeCustomVal(key) }
                        nox.kiwami.snackString("Deleted the progress of Chapters for ${fragment.media.nameRomaji}")
                    }
                    setNegButton(R.string.no)
                    show()
                }
            }
        }

        fragment.requireContext().customAlertDialog().apply {
            setTitle("Options")
            setCustomView(dialogBinding.root)
            setPosButton(R.string.ok) {
                if (run) {
                    fragment.onLayoutChanged(style, reversed)
                }
            }
            setNegButton(R.string.cancel)
            show()
        }
    }

    fun updateContinue(responses: List<ShowResponse>) {
        busy = false
        total = responses.size
        val lastReadName = PrefManager.getCustomVal("${media.id}_last_read_volume", "")

        var continueNovel: ShowResponse? = null
        if (lastReadName.isNotBlank() && responses.isNotEmpty()) {
            continueNovel = responses.firstOrNull { it.name == lastReadName } ?: responses.first()
        } else if (responses.isNotEmpty()) {
            continueNovel = responses.first()
        }
        resumeImage = media.banner ?: media.cover
        resume = continueNovel?.let { chapter ->
            onResume = { fragment.onNovelClick(chapter) }
            fragment.getString(R.string.continue_reading) + "\n" + chapter.name
        }
    }
}
