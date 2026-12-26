package nox.kiwami.media.novel

import android.content.Intent
import androidx.core.content.ContextCompat.startActivity
import nox.kiwami.R
import nox.kiwami.media.Media
import nox.kiwami.parsers.ShowResponse
import nox.kiwami.parsers.NovelReadSources
import nox.kiwami.webview.CookieCatcher
import nox.kiwami.settings.FAQActivity
import nox.kiwami.settings.saving.PrefManager
import eu.kanade.tachiyomi.util.system.WebViewUtil

class NovelReadAdapter(
    var media: Media,
    private val fragment: NovelReadFragment,
    private val novelReadSources: NovelReadSources
) : nox.kiwami.media.CatalogHeader() {
    init {
        filter = { dialog = "options" }
        local = media.format?.startsWith("LOCAL") == true
        styles = listOf(R.string.list, R.string.compact, R.string.media_cover)
        style = { fragment.style }
        reversed = { fragment.reverse }
        applyLayout = fragment::onLayoutChanged
        batch = fragment::multiDownload
        resetAction = {
            val prefix = "${fragment.media.id}_"
            val regex = Regex("^${prefix}\\d+$")
            PrefManager.getAllCustomValsForMedia(prefix)
                .keys
                .filter { it.matches(regex) }
                .onEach { key -> PrefManager.removeCustomVal(key) }
            nox.kiwami.snackString("Deleted the progress of Chapters for ${fragment.media.nameRomaji}")
        }
        web = {
            if (!WebViewUtil.supportsWebView(fragment.requireContext())) {
                nox.kiwami.toast(R.string.webview_not_installed)
            } else if (fragment.source in novelReadSources.names.indices) {
                val url = novelReadSources[fragment.source]?.hostUrl
                if (!url.isNullOrBlank() && url != "Empty" && url != "Offline") {
                    fragment.startActivity(Intent(fragment.requireContext(), CookieCatcher::class.java)
                        .putExtra("url", url).putExtra("headers", hashMapOf<String, String>()))
                }
            }
        }
        onPage = fragment::onChipClicked
        faq = { fragment.startActivity(Intent(fragment.requireContext(), FAQActivity::class.java)) }
        onQuery = { fragment.search(it, fragment.source, true) }
        if (media.format != "LOCAL_NOVEL" && media.format != "LOCAL") {
            choose = {
                val names = novelReadSources.names.filter { it != "Local" }
                picker(
                    names.map { nox.kiwami.media.SourcePicker.Item(it, "") }, "novel", { index ->
                        val actual = novelReadSources.names.indexOf(names[index])
                        fragment.onSourceChange(actual)
                        bind(actual)
                        fragment.search(fragment.searchQuery, actual, true)
                    })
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
