package nox.kiwami.media

import coil3.load
import coil3.dispose
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.flaviofaria.kenburnsview.KenBurnsView
import com.flaviofaria.kenburnsview.RandomTransitionGenerator
import java.io.File
import java.io.Serializable
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.SafeClickListener
import nox.kiwami.blurImage
import nox.kiwami.home.canPlayBanner
import nox.kiwami.home.syncBannerPlayback
import nox.kiwami.loadBannerImage
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.ui.theme.KiwamiTheme
import nox.kiwami.util.EpisodeNumbers

private val htmlTag = Regex("<[^>]*>")
private val whitespace = Regex("\\s+")

class MediaAdaptor(
    var type: Int,
    val mediaList: MutableList<Media>?,
    private val activity: FragmentActivity,
    private val matchParent: Boolean = false,
    private val viewPager: ViewPager2? = null,
    private val fav: Boolean = false,
    private val isOtherUser: Boolean = false,
    private val onPick: ((Media) -> Unit)? = null,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val carouselBannerSize by lazy {
        (activity.resources.displayMetrics.widthPixels * 1.25f).toInt().coerceIn(512, 1080)
    }
    private val releasingText by lazy { activity.getString(R.string.status_releasing) }
    private val episodePlural by lazy { activity.getString(R.string.episode_plural) }
    private val episodeSingular by lazy { activity.getString(R.string.episode_singular) }
    private val chapterPlural by lazy { activity.getString(R.string.chapter_plural) }
    private val chapterSingular by lazy { activity.getString(R.string.chapter_singular) }

    private inner class TileHolder(
        root: View,
        content: ComposeView,
        val kind: Int,
        val banner: KenBurnsView? = null,
        val still: ImageView? = null
    ) : RecyclerView.ViewHolder(root) {
        val cover = ImageView(root.context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            transitionName = "mediaCover"
        }
        var coverJob: Job? = null
        var logoJob: Job? = null
        var boundCover: String? = null
        var card by mutableStateOf<CardInfo?>(null)
        var hero by mutableStateOf<TrendingInfo?>(null)

        private val open = SafeClickListener {
            val adapter = bindingAdapter as? MediaAdaptor ?: return@SafeClickListener
            val pos = bindingAdapterPosition
            val selected = adapter.mediaAt(pos) ?: return@SafeClickListener
            if (selected.id < 0) return@SafeClickListener
            adapter.onPick?.let {
                it(selected)
                return@SafeClickListener
            }
            if (kind >= 2) adapter.clicked(pos, null)
            else adapter.openCard(selected, cover)
        }
        private val edit = SafeClickListener {
            (bindingAdapter as? MediaAdaptor)?.longClicked(bindingAdapterPosition)
        }

        init {
            content.setContent {
                KiwamiTheme {
                    val info = card ?: return@KiwamiTheme
                    val actions = Modifier.combinedClickable(
                        enabled = !info.loading,
                        onLongClick = if (info.editable) ({ edit.onClick(itemView) }) else null,
                        onClick = { open.onClick(itemView) }
                    )
                    when (kind) {
                        0 -> CompactCard(info, cover, actions.fillMaxWidth())
                        1 -> LargeCard(info, cover, actions.fillMaxWidth())
                        else -> hero?.let {
                            TrendingCard(info, it, cover, actions,
                                { open.onClick(itemView) }, { edit.onClick(itemView) })
                        }
                    }
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val context = parent.context
        if (viewType == 2 || viewType == 3) {
            val layout = if (viewType == 2) R.layout.item_media_page else R.layout.item_media_page_small
            val root = LayoutInflater.from(context).inflate(layout, parent, false)
            return TileHolder(root, root.findViewById<ComposeView>(R.id.itemCompactTitleContainer), viewType,
                root.findViewById<KenBurnsView>(R.id.itemCompactBanner), root.findViewById<ImageView>(R.id.itemCompactBannerNoKen))
        }
        val density = context.resources.displayMetrics.density
        val itemWidth = if (viewType == 0 && !matchParent) (114 * density).roundToInt() else ViewGroup.LayoutParams.MATCH_PARENT
        val root = ComposeView(context).apply {
            layoutParams = RecyclerView.LayoutParams(itemWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (viewType == 1) {
                    val margin = (8 * density).roundToInt()
                    setMargins(margin, margin, margin, margin)
                }
            }
        }
        return TileHolder(root, root, viewType)
    }

    internal fun coverModel(url: String): Any {
        CustomMediaImages.overrideFor(url)?.let { return it }
        if (!url.startsWith("http") && !url.startsWith("content://")) return File(url)
        val source = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { url }
        if (source != url) CustomMediaImages.overrideFor(source)?.let { return it }
        if (source.startsWith("content://")) return source.toUri()
        return PinnedImages.fileFor(source) ?: source
    }

    private fun bindCover(holder: TileHolder, url: String?) {
        holder.coverJob?.cancel()
        val target = holder.cover
        if (holder.boundCover != url || url.isNullOrBlank()) {
            target.dispose()
            target.setImageDrawable(null)
        }
        holder.boundCover = url
        if (url.isNullOrBlank()) return
        holder.coverJob = activity.lifecycleScope.launch { loadCover(target, url, holder.kind) }
    }

    internal suspend fun loadCover(target: ImageView, url: String, kind: Int = 0) {
        val model = withContext(Dispatchers.IO) {
            try {
                coverModel(url)
            } catch (error: Exception) {
                nox.kiwami.util.Logger.log(error)
                null
            }
        } ?: return
        if (activity.isDestroyed) return
        val density = target.resources.displayMetrics.density
        val width = when (kind) {
            0 -> 102
            1 -> 108
            else -> 88
        }
        val height = when (kind) {
            0 -> 154
            1 -> 160
            else -> 128
        }
        target.load(model) {
            size((width * density).roundToInt(), (height * density).roundToInt())
            scale(coil3.size.Scale.FILL)
        }
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        holder.itemView.clearAnimation()
        (holder as TileHolder).banner?.pause()
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        super.onViewAttachedToWindow(holder)
        viewPager?.let { it.syncBannerPlayback(it.currentItem, it.scrollState != ViewPager2.SCROLL_STATE_IDLE) }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        val tile = holder as TileHolder
        tile.coverJob?.cancel()
        tile.logoJob?.cancel()
        tile.coverJob = null
        tile.logoJob = null
        tile.boundCover = null
        tile.card = null
        tile.hero = null
        tile.cover.dispose()
        tile.banner?.dispose()
        tile.still?.dispose()
        super.onViewRecycled(holder)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val tile = holder as TileHolder
        val media = mediaAt(position) ?: return
        bindCover(tile, media.takeIf { it.id >= 0 }?.cover)
        tile.card = cardInfo(media)
        if (type < 2) return
        val banner = requireNotNull(tile.banner)
        val still = requireNotNull(tile.still)
        val animate = PrefManager.getVal<Boolean>(PrefName.BannerAnimations) && ValueAnimator.areAnimatorsEnabled()
        banner.isVisible = animate
        still.isVisible = !animate
        if (animate) {
            banner.setTransitionGenerator(RandomTransitionGenerator(
                (10000 + 15000 * PrefManager.getVal<Float>(PrefName.AnimationSpeed)).toLong(),
                AccelerateDecelerateInterpolator()
            ))
        }
        bindHeroBanner(media, if (animate) banner else still)
        if (animate && viewPager != null && position == viewPager.currentItem && viewPager.canPlayBanner()) {
            banner.resume()
        } else banner.pause()

        tile.logoJob?.cancel()
        val showLogo = PrefManager.getVal<Boolean>(PrefName.CarouselClearLogo)
        val hero = TrendingInfo(
            media.id, media.status.orEmpty(), media.description?.let { sanitizeDescription(it) }.orEmpty(),
            media.genres.ifEmpty { media.tags }.take(4), media.userStatus != null,
            if (showLogo) media.clearLogo else null
        )
        tile.hero = hero
        if (showLogo && hero.logo.isNullOrBlank()) {
            tile.logoJob = activity.lifecycleScope.launch {
                val logo = CarouselLogoResolver.resolve(media)
                if (!logo.isNullOrBlank() && tile.hero?.id == media.id) {
                    media.clearLogo = logo
                    tile.hero = hero.copy(logo = logo)
                }
            }
        }
    }

    internal fun cardInfo(media: Media): CardInfo {
        val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
        val aired = media.anime?.nextAiringEpisode
        val units = when {
            type == 0 -> ""
            media.anime != null -> if (total == 1) episodeSingular else episodePlural
            media.manga != null -> if (total == 1) chapterSingular else chapterPlural
            else -> ""
        }
        val totals = if (units.isEmpty()) "" else (aired?.let { "$it / " } ?: "") + (total ?: "??") + " " + units
        val personal = onPick == null && media.userScore != 0
        val score = if (personal) media.userScore else media.meanScore ?: 0
        val showProgress = type == 0 && !fav
        return CardInfo(
            title = media.userPreferredName,
            score = if (onPick == null) (score / 10.0).toString() else media.meanScore?.let { "$it%" }.orEmpty(),
            personal = personal,
            ongoing = media.status == releasingText,
            dotPosition = PrefManager.getVal(PrefName.AiringDotPosition),
            relation = media.relation,
            progress = EpisodeNumbers(media.userProgress, aired, total, media.manga != null),
            style = if (showProgress) PrefManager.getVal<Int>(PrefName.EpisodeNumbersStyle) else 0,
            totals = totals,
            banner = media.banner ?: media.cover,
            loading = media.id < 0,
            editable = !isOtherUser && onPick == null,
            showProgress = showProgress
        )
    }

    private fun bindHeroBanner(media: Media, target: ImageView) {
        if (media.banner.isNullOrBlank()) blurImage(target, media.cover) else loadBannerImage(target, media.banner, carouselBannerSize)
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

    val mediaCount: Int get() = mediaList?.size ?: 0

    override fun getItemCount(): Int {
        val count = mediaCount
        return if (viewPager != null && count > 1) count * 5 else count
    }

    private fun mediaAt(position: Int): Media? {
        val count = mediaCount
        if (count == 0 || position !in 0 until itemCount) return null
        return mediaList?.getOrNull(position % count)
    }

    override fun getItemViewType(position: Int): Int {
        return type
    }

    fun randomOptionClick() {
        val media = if (!mediaList.isNullOrEmpty()) {
            mediaList.random()
        } else {
            null
        }
        media?.let {
            val index = mediaList?.indexOf(it) ?: -1
            clicked(index, null)
        }
    }

    fun clicked(position: Int, itemCompactImage: ImageView?, bitmap: Bitmap? = null) {
        openMedia(mediaAt(position) ?: return, itemCompactImage, bitmap)
    }

    internal fun openCard(media: Media, cover: ImageView) {
        val thumbnail = if (PrefManager.getVal<Boolean>(PrefName.UseSourceTheme)) {
            themeThumbnail(getBitmapFromImageView(cover))
        } else null
        openMedia(media, cover, thumbnail)
    }

    private var themeSource = java.lang.ref.WeakReference<Bitmap>(null)
    private var themeGeneration = 0
    private var themePreview: Bitmap? = null

    private fun themeThumbnail(image: Bitmap?): Bitmap? {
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
        resume: Boolean = false, art: nox.kiwami.home.LayerArt? = null) {
        val thumbnail = if (PrefManager.getVal<Boolean>(PrefName.UseSourceTheme)) {
            themeThumbnail(image)
        } else null
        if (fromHome && media.id >= 0) {
            val intent = Intent(activity, MediaDetailsActivity::class.java)
                .putExtra("media", media as Serializable).putExtra("forceContinue", resume)
            nox.kiwami.home.openHomeLayer(activity, intent, art) { MediaSingleton.bitmap = thumbnail }
        } else openMedia(media, null, thumbnail)
    }

    private fun openMedia(media: Media, itemCompactImage: ImageView?, bitmap: Bitmap?) {
        if (media.id < 0) return
        if (bitmap != null) MediaSingleton.bitmap = bitmap
        ContextCompat.startActivity(
            activity,
            Intent(activity, MediaDetailsActivity::class.java).putExtra(
                "media",
                media as Serializable
            ),
            if (itemCompactImage != null) {
                ActivityOptionsCompat.makeSceneTransitionAnimation(
                    activity,
                    itemCompactImage,
                    ViewCompat.getTransitionName(itemCompactImage)!!
                ).toBundle()
            } else {
                null
            }
        )
    }

    fun longClicked(position: Int): Boolean = mediaAt(position)?.let { editCard(it) } ?: false

    internal fun editCard(media: Media): Boolean {
        if (isOtherUser || onPick != null || media.id < 0) return false
        val manager = activity.supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag("list") != null) return false
        MediaListDialogSmallFragment.newInstance(media).show(manager, "list")
        return true
    }

    fun getBitmapFromImageView(imageView: ImageView): Bitmap? {
        val drawable = imageView.drawable ?: return null

        if (drawable is BitmapDrawable) {
            return drawable.bitmap
        }

        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else imageView.width
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else imageView.height
        if (width <= 0 || height <= 0) return null

        val bitmap = try {
            Bitmap.createBitmap(
                width,
                height,
                Bitmap.Config.ARGB_8888
            )
        } catch (_: Exception) {
            return null
        }

        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)

        return bitmap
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
