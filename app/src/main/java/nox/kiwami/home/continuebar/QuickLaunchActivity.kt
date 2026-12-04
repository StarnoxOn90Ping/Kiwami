package nox.kiwami.home.continuebar

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.media.Media
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.media.MediaDetailsViewModel
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.TrackerList
import nox.kiwami.media.anime.Episode
import nox.kiwami.media.anime.getEpisode
import nox.kiwami.media.manga.MangaChapter
import nox.kiwami.media.manga.mangareader.ChapterLoaderDialog
import nox.kiwami.parsers.AnimeSources
import nox.kiwami.parsers.HAnimeSources
import nox.kiwami.parsers.HMangaSources
import nox.kiwami.parsers.MangaSources
import nox.kiwami.parsers.OfflineMangaParser
import java.io.Serializable

class QuickLaunchActivity : AppCompatActivity() {
    private val model: MediaDetailsViewModel by viewModels()
    private var entry: LastPlayed.Entry? = null
    private var started = false
    private var launched = false
    private var closed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val last = LastPlayed.get()
        if (last == null) {
            finish()
            return
        }
        entry = last
        setContentView(
            FrameLayout(this).apply {
                addView(
                    CircularProgressIndicator(context).apply { isIndeterminate = true },
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER
                    )
                )
            }
        )
        if (last.novel || TrackerList.isActive()) {
            openDetails()
            return
        }
        model.getMedia().observe(this) { media ->
            if (media != null && !started) {
                started = true
                begin(media, last)
            }
        }
        model.loadMedia(last.toMedia())
        lifecycleScope.launch {
            delay(TIMEOUT_MS)
            if (!launched) openDetails()
        }
    }

    override fun onDestroy() {
        closed = true
        super.onDestroy()
    }

    private fun begin(media: Media, e: LastPlayed.Entry) {
        val typeMatches = if (e.anime) media.anime != null else media.manga != null
        if (!typeMatches || media.format == "LOCAL" || media.format == "LOCAL_NOVEL") {
            openDetails()
            return
        }
        media.selected = model.loadSelected(media)
        if (e.anime) beginAnime(media, e) else beginManga(media, e)
    }

    private fun beginAnime(media: Media, e: LastPlayed.Entry) {
        model.watchSources = if (media.isAdult) HAnimeSources else AnimeSources
        val sourceIndex = media.selected!!.sourceIndex
        model.getEpisodes().observe(this) { launchAnime(media, e, it?.get(sourceIndex)) }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { model.loadEpisodes(media, sourceIndex) }
            withContext(Dispatchers.Main) {
                launchAnime(media, e, model.getEpisodes().value?.get(sourceIndex))
                if (!launched) openDetails()
            }
        }
    }

    private fun launchAnime(media: Media, e: LastPlayed.Entry, episodes: MutableMap<String, Episode>?) {
        if (launched || closed || episodes.isNullOrEmpty()) return
        val target = findEpisode(episodes, e) ?: return
        launched = true
        media.anime?.episodes = episodes
        val remembered = QuickLaunchMemory.recall(media.id)
        val selected = media.selected
        if (remembered != null && selected != null) {
            selected.server = remembered.first
            selected.video = remembered.second
            model.saveSelected(media.id, selected)
        }
        model.onEpisodeClick(media, target.number, supportFragmentManager)
    }

    private fun findEpisode(episodes: Map<String, Episode>, e: LastPlayed.Entry): Episode? {
        val shown = e.shownNumber()
        if (shown == null || shown == e.number?.toInt()) {
            e.key?.let { episodes.getEpisode(it) }?.let { return it }
        }
        if (shown == null) return null
        return episodes.values.firstOrNull { MediaNameAdapter.findEpisodeNumber(it.number) == shown.toFloat() }
            ?: episodes.getEpisode(shown.toString())
    }

    private fun beginManga(media: Media, e: LastPlayed.Entry) {
        model.mangaReadSources = if (media.isAdult) HMangaSources else MangaSources
        val sourceIndex = media.selected!!.sourceIndex
        model.getMangaChapters().observe(this) { launchManga(media, e, it) }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { model.loadMangaChapters(media, sourceIndex) }
            withContext(Dispatchers.Main) {
                launchManga(media, e, model.getMangaChapters().value)
                if (!launched) openDetails()
            }
        }
    }

    private fun launchManga(
        media: Media,
        e: LastPlayed.Entry,
        loaded: Map<Int, MutableMap<String, MangaChapter>>?
    ) {
        if (launched || closed) return
        val selected = media.selected ?: return
        val all = loaded?.get(selected.sourceIndex) ?: return
        val hidden = selected.scanlators.orEmpty()
        val offline = model.mangaReadSources?.get(selected.sourceIndex) is OfflineMangaParser
        val chapters = if (offline) all else all.filterNot { (_, chapter) -> chapter.scanlator in hidden }
        if (chapters.isEmpty()) return
        val target = findChapter(chapters, e) ?: return
        launched = true
        media.manga?.chapters = chapters.toMutableMap()
        media.manga?.selectedChapter = target
        model.saveSelected(media.id, selected)
        ContinueTracker.stampManga(media, MediaNameAdapter.findChapterNumber(target.number), target.number)
        ChapterLoaderDialog.newInstance(chapters[target.uniqueNumber()] ?: target, true)
            .show(supportFragmentManager, "dialog")
    }

    private fun findChapter(chapters: Map<String, MangaChapter>, e: LastPlayed.Entry): MangaChapter? {
        val shown = e.shownNumber()
        if (shown == null || shown == e.number?.toInt()) {
            e.key?.let { key -> chapters.values.firstOrNull { it.number == key } }?.let { return it }
        }
        if (shown == null) return null
        return chapters.values.firstOrNull { MediaNameAdapter.findChapterNumber(it.number) == shown.toFloat() }
            ?: chapters.values.firstOrNull { MediaNameAdapter.findChapterNumber(it.number)?.toInt() == shown }
    }

    private fun openDetails() {
        if (closed) return
        closed = true
        entry?.let {
            startActivity(
                Intent(this, MediaDetailsActivity::class.java)
                    .putExtra("media", it.toMedia() as Serializable)
                    .putExtra("forceContinue", true)
            )
        }
        finish()
    }

    private companion object {
        const val TIMEOUT_MS = 25_000L
    }
}
