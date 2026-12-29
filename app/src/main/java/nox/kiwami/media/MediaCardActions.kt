package nox.kiwami.media

import android.content.Intent
import android.graphics.Bitmap
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import java.io.File
import java.io.Serializable
import nox.kiwami.R
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.EpisodeNumbers

private val htmlTag = Regex("<[^>]*>")
private val whitespace = Regex("\\s+")

internal class MediaCardActions(
    private val activity: FragmentActivity,
    private val type: Int = 0,
    private val fav: Boolean = false,
    private val isOtherUser: Boolean = false,
    private val picking: Boolean = false
) {
    private val releasingText by lazy { activity.getString(R.string.status_releasing) }
    private val episodePlural by lazy { activity.getString(R.string.episode_plural) }
    private val episodeSingular by lazy { activity.getString(R.string.episode_singular) }
    private val chapterPlural by lazy { activity.getString(R.string.chapter_plural) }
    private val chapterSingular by lazy { activity.getString(R.string.chapter_singular) }

    internal fun coverModel(url: String): Any {
        CustomMediaImages.overrideFor(url)?.let { return it }
        if (!url.startsWith("http") && !url.startsWith("content://")) return File(url)
        val source = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { url }
        if (source != url) CustomMediaImages.overrideFor(source)?.let { return it }
        if (source.startsWith("content://")) return source.toUri()
        return PinnedImages.fileFor(source) ?: source
    }

    internal fun cardInfo(media: Media, type: Int = this.type): CardInfo {
        val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
        val aired = media.anime?.nextAiringEpisode
        val units = when {
            type == 0 -> ""
            media.anime != null -> if (total == 1) episodeSingular else episodePlural
            media.manga != null -> if (total == 1) chapterSingular else chapterPlural
            else -> ""
        }
        val totals = if (units.isEmpty()) "" else (aired?.let { "$it / " } ?: "") + (total ?: "??") + " " + units
        val personal = !picking && media.userScore != 0
        val score = if (personal) media.userScore else media.meanScore ?: 0
        val showProgress = type == 0 && !fav
        return CardInfo(
            title = media.userPreferredName,
            score = if (!picking) (score / 10.0).toString() else media.meanScore?.let { "$it%" }.orEmpty(),
            personal = personal,
            ongoing = media.status == releasingText,
            dotPosition = PrefManager.getVal(PrefName.AiringDotPosition),
            relation = media.relation,
            progress = EpisodeNumbers(media.userProgress, aired, total, media.manga != null),
            style = if (showProgress) PrefManager.getVal<Int>(PrefName.EpisodeNumbersStyle) else 0,
            totals = totals,
            banner = media.banner ?: media.cover,
            loading = media.id < 0,
            editable = !isOtherUser && !picking,
            showProgress = showProgress
        )
    }

    private val descriptions by lazy { android.util.LruCache<String, String>(32) }

    internal fun sanitizeDescription(desc: String): String {
        descriptions.get(desc)?.let { return it }
        return desc
            .replace(htmlTag, " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(whitespace, " ")
            .trim()
            .also { if (desc.length <= 8192) descriptions.put(desc, it) }
    }

    internal fun editCard(media: Media): Boolean {
        if (isOtherUser || picking || media.id < 0) return false
        val manager = activity.supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag("list") != null) return false
        MediaListDialogSmallFragment.newInstance(media).show(manager, "list")
        return true
    }

    private var themeSource = java.lang.ref.WeakReference<Bitmap>(null)
    private var themeGeneration = 0
    private var themePreview: Bitmap? = null

    fun themeThumbnail(image: Bitmap?): Bitmap? {
        if (image == null || image.isRecycled) return null
        if (themeSource.get() === image && themeGeneration == image.generationId) {
            themePreview?.takeUnless { it.isRecycled }?.let { return it }
        }
        val result = resizeBitmap(image, 100)
        themeSource = java.lang.ref.WeakReference(image)
        themeGeneration = image.generationId
        themePreview = result
        return result
    }

    internal fun openBitmapCard(media: Media, image: Bitmap?, fromHome: Boolean = false,
        resume: Boolean = false, banner: Bitmap? = null) {
        if (media.id < 0) return
        val intent = Intent(activity, MediaDetailsActivity::class.java)
            .putExtra("media", media as Serializable).putExtra("forceContinue", resume)
        if (fromHome && activity is nox.kiwami.MainActivity) {
            nox.kiwami.home.openHomeLayer(activity, intent, image?.takeUnless { it.isRecycled },
                banner?.takeUnless { it.isRecycled })
        } else {
            MediaSingleton.bitmap = if (PrefManager.getVal<Boolean>(PrefName.UseSourceTheme)) themeThumbnail(image) else null
            activity.startActivity(intent)
        }
    }

    fun resizeBitmap(source: Bitmap?, maxDimension: Int): Bitmap? {
        if (source == null) return null
        val width = source.width
        val height = source.height
        val newWidth: Int
        val newHeight: Int

        if (width > height) {
            newWidth = maxDimension
            newHeight = (height * (maxDimension.toFloat() / width)).toInt()
        } else {
            newHeight = maxDimension
            newWidth = (width * (maxDimension.toFloat() / height)).toInt()
        }

        return Bitmap.createScaledBitmap(source, newWidth.coerceAtLeast(1), newHeight.coerceAtLeast(1), true)
    }
}
