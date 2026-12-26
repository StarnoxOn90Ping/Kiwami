package nox.kiwami.media.anime

import nox.kiwami.media.TrackerList
import androidx.lifecycle.lifecycleScope
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat.getString
import androidx.core.content.ContextCompat.startActivity
import nox.kiwami.R
import nox.kiwami.media.Media
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.SourcePicker
import nox.kiwami.media.SourceSearchDialogFragment
import nox.kiwami.openSettings
import nox.kiwami.util.LanguageMapper
import nox.kiwami.webview.CookieCatcher
import nox.kiwami.parsers.DynamicAnimeParser
import nox.kiwami.parsers.WatchSources
import nox.kiwami.settings.FAQActivity
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.toast
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.util.system.WebViewUtil
import kotlinx.coroutines.launch


class AnimeWatchAdapter(
    var media: Media,
    private val fragment: AnimeWatchFragment,
    private val watchSources: WatchSources
) : nox.kiwami.media.CatalogHeader() {
    private var autoSelect = true
    private var source = media.selected!!.sourceIndex
    init {
        onPage = fragment::onChipClicked
        onScan = {
            fragment.onScanlatorChange(it)
            fragment.onScanlatorsSelected()
        }
        filter = { dialog = "options" }
        reset = { dialog = "reset" }
        local = media.format == "LOCAL"
        styles = listOf(R.string.list, R.string.grid, R.string.compact)
        style = { media.selected?.recyclerStyle ?: PrefManager.getVal<Int>(PrefName.AnimeDefaultView) }
        reversed = { media.selected?.recyclerReversed ?: false }
        applyLayout = fragment::onIconPressed
        batch = { fragment.multiDownload(n = it) }
        refreshAfterWeb = { fragment.loadEpisodes(source, true) }
        resetAction = {
            val prefix = "${media.id}_"
            val regex = Regex("^${prefix}\\d+$")

            PrefManager.getAllCustomValsForMedia(prefix)
                .keys
                .filter { it.matches(regex) }
                .onEach { key -> PrefManager.removeCustomVal(key) }
            snackString("Deleted the progress of all Episodes for ${media.nameRomaji}")
        }
        web = {
            if (!WebViewUtil.supportsWebView(fragment.requireContext())) {
                nox.kiwami.toast(R.string.webview_not_installed)
            } else if (source in watchSources.names.indices) {
                val parser = watchSources[source] as? DynamicAnimeParser
                val http = parser?.extension?.sources?.firstOrNull() as? AnimeHttpSource
                if (http != null) {
                    val headers = runCatching { http.headers.toMultimap().mapValues { it.value.firstOrNull().orEmpty() } }
                        .getOrDefault(emptyMap())
                    fragment.startActivity(Intent(fragment.requireContext(), CookieCatcher::class.java)
                        .putExtra("url", http.baseUrl).putExtra("headers", HashMap(headers)))
                }
            }
        }
        metadata = { value ->
            PrefManager.setVal(PrefName.EpisodeMetadataSource, value)
            if (value == 0) fragment.loadKitsuEpisodesAsync()
            fragment.loadEpisodes(source, true)
        }
        faq = { fragment.startActivity(Intent(fragment.requireContext(), FAQActivity::class.java)) }
        hiddenScanlators = media.selected?.scanlators?.toMutableList() ?: mutableListOf()
        if (!TrackerList.isActive() && media.format != "LOCAL") {
            search = { SourceSearchDialogFragment().show(fragment.requireActivity().supportFragmentManager, null) }
            choose = ::openPicker
            bind(source, media.selected!!.langIndex)
        }
        onDub = { dub = it; fragment.onDubClicked(it) }
        if (media.anime?.youtube != null && PrefManager.getVal<Boolean>(PrefName.ShowYtButton)) {
            youtube = { fragment.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(media.anime?.youtube))) }
        }
    }

    fun clearBinding() {
        if (source in watchSources.names.indices) watchSources[source].showUserTextListener = null
    }

    private fun bind(index: Int, lang: Int) {
        name = watchSources.names.getOrNull(index) ?: return
        source = index
        val parser = watchSources[index]
        status = parser.showUserText.orEmpty()
        parser.showUserTextListener = { text ->
            fragment.lifecycleScope.launch { if (index == source) status = text.orEmpty() }
        }
        parser.selectDub = media.selected!!.preferDub
        dub = if (parser.isDubAvailableSeparately()) parser.selectDub else null
        val dynamic = parser as? DynamicAnimeParser
        configure = null
        languages = emptyList()
        if (dynamic != null) {
            configure = { fragment.openSettings(dynamic.extension) }
            languages = dynamic.extension.sources.map { LanguageMapper.getLanguageName(it.lang) }
            language = if (lang in languages.indices) lang else 0
            dynamic.sourceLanguage = language
            onLanguage = { i ->
                dynamic.sourceLanguage = i
                fragment.onLangChange(i)
                fragment.onSourceChange(index)
                bind(index, i)
                fragment.loadEpisodes(index, true)
            }
        }
    }

    private fun openPicker() {
        autoSelect = false
        val names = watchSources.names.filter { it != "Local" }
        picker(names.map { label ->
            val extension = (watchSources[watchSources.names.indexOf(label)] as? DynamicAnimeParser)?.extension
            SourcePicker.Item(label, SourcePicker.subtitle(extension?.lang, extension?.versionName, extension?.isNsfw == true))
        }, "anime", { pick(watchSources.names.indexOf(names[it])) })
    }

    private fun pick(index: Int) {
        if (index !in watchSources.names.indices) return
        hiddenScanlators = mutableListOf()
        startLoading()
        fragment.onSourceChange(index, true)
        bind(index, 0)
        fragment.loadEpisodes(index, watchSources.isDownloadedSource(index))
    }

    private fun emptySource() {
        if (!autoSelect || TrackerList.isActive() || media.format == "LOCAL" ||
            !PrefManager.getVal<Boolean>(PrefName.SearchSources)) return
        val next = (source + 1 until watchSources.names.size).firstOrNull { watchSources.names[it] != "Local" } ?: return
        fragment.activity?.window?.decorView?.post { if (fragment.isAdded && total == 0 && !busy && next > source) pick(next) }
    }

    fun handleEpisodes() {
        resume = null
        val entries = media.anime?.episodes
        busy = entries == null
        total = entries?.size ?: 0
        if (entries == null) return
        if (entries.isEmpty()) return emptySource()
        val media = this.media
        val episodes = entries.keys.toTypedArray()
        val anilistEp = (media.userProgress ?: 0).plus(1)
        val appEp = PrefManager.getCustomVal<String?>(
            "${media.id}_current_ep", ""
        )?.let { MediaNameAdapter.findEpisodeNumber(it)?.toInt() ?: it.toIntOrNull() } ?: 1

        val maxAvailableEp = episodes.maxOfOrNull { key ->
            MediaNameAdapter.findEpisodeNumber(key) ?: media.anime?.episodes?.get(key)?.number?.let { MediaNameAdapter.findEpisodeNumber(it) } ?: 0f
        } ?: episodes.size.toFloat()

        if (media.userProgress != null && media.userProgress!!.toFloat() >= maxAvailableEp && (media.userProgress ?: 0) >= appEp) {
            return
        }

        val appEpKey = episodes.find { key ->
            val epObj = media.anime?.episodes?.get(key)
            MediaNameAdapter.findEpisodeNumber(key)?.toInt() == appEp ||
            (epObj?.number != null && MediaNameAdapter.findEpisodeNumber(epObj.number)?.toInt() == appEp)
        } ?: episodes.getOrNull(appEp - 1)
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

        var matchingKey: String? = episodes.find { key ->
            val epObj = entries[key]
            MediaNameAdapter.findEpisodeNumber(key) == targetEpNum ||
            (epObj?.number != null && MediaNameAdapter.findEpisodeNumber(epObj.number) == targetEpNum)
        }

        if (matchingKey == null) {
            val targetIdx = targetEpNum.toInt() - 1
            if (targetIdx in episodes.indices) {
                matchingKey = episodes[targetIdx]
            }
        }

        val threshold = PrefManager.getVal<Float>(PrefName.WatchPercentage)
        var key = matchingKey ?: return
        if ((nox.kiwami.media.LocalProgress.fraction(media.id, key) ?: 0f) > threshold) {
            key = episodes.getOrNull(episodes.indexOf(key) + 1) ?: return
        }
        val ep = entries[key] ?: return
        resumeImage = ep.thumb?.url ?: media.banner ?: media.cover
        resume = fragment.getString(R.string.continue_episode, ep.number,
            if (ep.filler) fragment.getString(R.string.filler_tag) else "",
            ep.title?.let { MediaNameAdapter.removeEpisodeNumber(it) }.orEmpty())
        onResume = { fragment.onEpisodeClick(key) }
        if (fragment.continueEp && (nox.kiwami.media.LocalProgress.fraction(media.id, key) ?: 0f) < threshold) {
            fragment.continueEp = false
            onResume()
        }
    }
}
