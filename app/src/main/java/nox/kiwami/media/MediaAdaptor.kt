package nox.kiwami.media

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.home.canPlayBanner
import nox.kiwami.home.syncBannerPlayback
import nox.kiwami.blurImage
import nox.kiwami.databinding.ItemMediaCompactBinding
import nox.kiwami.databinding.ItemMediaLargeBinding
import nox.kiwami.databinding.ItemMediaPageBinding
import nox.kiwami.databinding.ItemMediaPageSmallBinding
import nox.kiwami.loadBannerImage
import androidx.core.net.toUri
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.loadLogoImage
import nox.kiwami.setAnimation
import nox.kiwami.setSafeOnClickListener
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.EpisodeNumbers
import com.flaviofaria.kenburnsview.RandomTransitionGenerator
import java.io.Serializable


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
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val carouselBannerSize by lazy {
        (activity.resources.displayMetrics.widthPixels * 1.25f).toInt().coerceIn(512, 1080)
    }
    private val releasingText by lazy { activity.getString(R.string.status_releasing) }
    private val episodePlural by lazy { activity.getString(R.string.episode_plural) }
    private val episodeSingular by lazy { activity.getString(R.string.episode_singular) }
    private val chapterPlural by lazy { activity.getString(R.string.chapter_plural) }
    private val chapterSingular by lazy { activity.getString(R.string.chapter_singular) }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (type) {
            0 -> MediaViewHolder(
                ItemMediaCompactBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            1 -> MediaLargeViewHolder(
                ItemMediaLargeBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            2 -> MediaPageViewHolder(
                ItemMediaPageBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            3 -> MediaPageSmallViewHolder(
                ItemMediaPageSmallBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            else -> throw IllegalArgumentException()
        }

    }

    abstract class TileHolder(root: View, val cover: ImageView) : RecyclerView.ViewHolder(root) {
        var coverJob: Job? = null
        var boundCover: String? = null
    }

    private fun coverModel(url: String): Any {
        CustomMediaImages.overrideFor(url)?.let { return it }
        if (!url.startsWith("http") && !url.startsWith("content://")) return File(url)
        val source = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { url }
        if (source != url) CustomMediaImages.overrideFor(source)?.let { return it }
        if (source.startsWith("content://")) return source.toUri()
        return PinnedImages.fileFor(source) ?: GlideUrl(source) { emptyMap() }
    }

    private fun bindCover(holder: TileHolder, url: String?) {
        holder.coverJob?.cancel()
        val target = holder.cover
        if (holder.boundCover != url || url.isNullOrBlank()) {
            Glide.with(activity.applicationContext).clear(target)
            target.setImageDrawable(null)
        }
        holder.boundCover = url
        if (url.isNullOrBlank()) return
        holder.coverJob = activity.lifecycleScope.launch {
            val model = withContext(Dispatchers.IO) {
                try {
                    coverModel(url)
                } catch (error: Exception) {
                    nox.kiwami.util.Logger.log(error)
                    null
                }
            } ?: return@launch
            if (!activity.isDestroyed) {
                Glide.with(activity).load(model).transition(withCrossFade()).into(target)
            }
        }
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        holder.itemView.clearAnimation()
        when (holder) {
            is MediaPageViewHolder -> holder.binding.itemCompactBanner.pause()
            is MediaPageSmallViewHolder -> holder.binding.itemCompactBanner.pause()
        }
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        super.onViewAttachedToWindow(holder)
        viewPager?.let { it.syncBannerPlayback(it.currentItem, it.scrollState != ViewPager2.SCROLL_STATE_IDLE) }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is TileHolder) {
            holder.coverJob?.cancel()
            holder.coverJob = null
            holder.boundCover = null
            Glide.with(activity.applicationContext).clear(holder.cover)
        }
        super.onViewRecycled(holder)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val media = mediaAt(position)
        bindCover(holder as TileHolder, media?.takeIf { it.id >= 0 }?.cover)
        when (type) {
            0 -> {
                val vh = holder as MediaViewHolder
                val b = vh.binding
                setAnimation(activity, b.root)
                if (media != null) {
                    if (media.id < 0) {
                        if (vh.skeleton != true) {
                            showSkeletonLayout(b)
                            vh.skeleton = true
                        }
                        b.itemCompactTitle.text = ""
                        b.itemCompactUserProgress.text = ""
                        b.itemCompactTotal.text = ""
                        b.itemCompactEpisodeNumbers.isVisible = false
                        b.itemCompactScoreBG.isVisible = false
                        b.itemCompactOngoing.isVisible = false
                        b.itemCompactType.isVisible = false
                        b.itemCompactImage.setImageResource(R.drawable.skeleton_cover_placeholder)
                    } else {
                        if (vh.skeleton != false) {
                            showContentLayout(b)
                            vh.skeleton = false
                        }
                        b.itemCompactScoreBG.isVisible = true
                        b.itemCompactOngoing.isVisible =
                            media.status == releasingText
                        b.itemCompactTitle.text = media.userPreferredName
                        b.itemCompactScore.text =
                            ((if (media.userScore == 0) (media.meanScore
                                ?: 0) else media.userScore) / 10.0).toString()
                        b.itemCompactScoreBG.setBackgroundResource(if (media.userScore != 0) R.drawable.item_user_score else R.drawable.item_score)
                        b.itemCompactUserProgress.text = (media.userProgress ?: "~").toString()
                        if (media.relation != null) {
                            b.itemCompactRelation.text = "${media.relation}  "
                            b.itemCompactType.visibility = View.VISIBLE

                            if (media.relation!!.contains("\n")) {
                                b.itemCompactRelation.apply {
                                    isSingleLine = false
                                    maxLines = 2
                                    ellipsize = TextUtils.TruncateAt.START

                                    includeFontPadding = false
                                    setLineSpacing(0f, 0.9f)
                                }
                            } else {
                                b.itemCompactRelation.isSingleLine = true
                                b.itemCompactRelation.maxLines = 1
                            }
                        } else {
                            b.itemCompactType.visibility = View.GONE
                        }
                        
                        if (media.anime != null) {
                            if (media.relation != null) b.itemCompactTypeImage.setImageResource(R.drawable.ic_round_movie_filter_24)
                            b.itemCompactTotal.text =
                                " | ${if (media.anime.nextAiringEpisode != null) (media.anime.nextAiringEpisode.toString() + " | " + (media.anime.totalEpisodes ?: "~").toString()) else (media.anime.totalEpisodes ?: "~").toString()}"
                        } else if (media.manga != null) {
                            if (media.relation != null) b.itemCompactTypeImage.setImageResource(R.drawable.ic_round_import_contacts_24)
                            b.itemCompactTotal.text = " | ${media.manga.totalChapters ?: "~"}"
                        }
                        b.itemCompactEpisodeNumbers.bind(
                            b.itemCompactUserProgress,
                            b.itemCompactTotal,
                            EpisodeNumbers(
                                watched = media.userProgress,
                                aired = media.anime?.nextAiringEpisode,
                                total = media.anime?.totalEpisodes ?: media.manga?.totalChapters,
                                isManga = media.manga != null
                            )
                        )
                    }
                    b.itemCompactProgressContainer.visibility = if (fav) View.GONE else View.VISIBLE
                }
            }

            1 -> {
                val b = (holder as MediaLargeViewHolder).binding
                setAnimation(activity, b.root)
                if (media != null) {
                    blurImage(b.itemCompactBanner, media.banner ?: media.cover)
                    b.itemCompactOngoing.isVisible =
                        media.status == releasingText
                    b.itemCompactTitle.text = media.userPreferredName
                    b.itemCompactScore.text =
                        ((if (media.userScore == 0) (media.meanScore
                            ?: 0) else media.userScore) / 10.0).toString()
                    b.itemCompactScoreBG.setBackgroundResource(if (media.userScore != 0) R.drawable.item_user_score else R.drawable.item_score)
                    if (media.anime != null) {
                        val itemTotal = " " + if ((media.anime.totalEpisodes
                                ?: 0) != 1
                        ) episodePlural else episodeSingular
                        b.itemTotal.text = itemTotal
                        b.itemCompactTotal.text =
                            if (media.anime.nextAiringEpisode != null) (media.anime.nextAiringEpisode.toString() + " / " + (media.anime.totalEpisodes
                                ?: "??").toString()) else (media.anime.totalEpisodes
                                ?: "??").toString()
                    } else if (media.manga != null) {
                        val itemTotal = " " + if ((media.manga.totalChapters
                                ?: 0) != 1
                        ) chapterPlural else chapterSingular
                        b.itemTotal.text = itemTotal
                        b.itemCompactTotal.text = "${media.manga.totalChapters ?: "??"}"
                    }
                }
            }

            2 -> {
                val b = (holder as MediaPageViewHolder).binding
                if (media != null) {

                    val bannerAnimations: Boolean = PrefManager.getVal(PrefName.BannerAnimations)
                    if (bannerAnimations)
                        b.itemCompactBanner.setTransitionGenerator(
                            RandomTransitionGenerator(
                                (10000 + 15000 * ((PrefManager.getVal(PrefName.AnimationSpeed)) as Float)).toLong(),
                                AccelerateDecelerateInterpolator()
                            )
                        )
                    bindHeroBanner(media, if (bannerAnimations) b.itemCompactBanner else b.itemCompactBannerNoKen)
                    if (bannerAnimations && viewPager != null) {
                        if (position == viewPager.currentItem && viewPager.canPlayBanner()) b.itemCompactBanner.resume() else b.itemCompactBanner.pause()
                    }
                    bindHeroContent(
                        media,
                        b.itemCompactTitle,
                        b.itemCompactLogo,
                        b.itemCompactSynopsis,
                        b.itemCompactStatus,
                        b.itemCompactTotal,
                        b.itemTotal,
                        b.itemCompactScore,
                        b.itemCompactScoreBG,
                        b.itemCompactAddToList,
                        b.itemCompactGenreChips
                    )
                }
            }

            3 -> {
                val b = (holder as MediaPageSmallViewHolder).binding
                if (media != null) {
                    val bannerAnimations: Boolean = PrefManager.getVal(PrefName.BannerAnimations)
                    if (bannerAnimations)
                        b.itemCompactBanner.setTransitionGenerator(
                            RandomTransitionGenerator(
                                (10000 + 15000 * ((PrefManager.getVal(PrefName.AnimationSpeed) as Float))).toLong(),
                                AccelerateDecelerateInterpolator()
                            )
                        )
                    bindHeroBanner(media, if (bannerAnimations) b.itemCompactBanner else b.itemCompactBannerNoKen)
                    if (bannerAnimations && viewPager != null) {
                        if (position == viewPager.currentItem && viewPager.canPlayBanner()) b.itemCompactBanner.resume() else b.itemCompactBanner.pause()
                    }
                    bindHeroContent(
                        media,
                        b.itemCompactTitle,
                        b.itemCompactLogo,
                        b.itemCompactSynopsis,
                        b.itemCompactStatus,
                        b.itemCompactTotal,
                        b.itemTotal,
                        b.itemCompactScore,
                        b.itemCompactScoreBG,
                        b.itemCompactAddToList,
                        b.itemCompactGenreChips
                    )
                }
            }
        }
    }

    private fun bindHeroBanner(media: Media, target: ImageView) {
        if (media.banner.isNullOrBlank()) blurImage(target, media.cover) else loadBannerImage(target, media.banner, carouselBannerSize)
    }

    private fun bindHeroContent(
        media: Media,
        title: TextView,
        logo: ImageView,
        synopsis: TextView,
        status: TextView,
        total: TextView,
        totalLabel: TextView,
        score: TextView,
        scoreBackground: View,
        addToList: TextView,
        chips: ViewGroup
    ) {
        title.text = media.userPreferredName
        bindCarouselLogo(media, title, logo)

        val description = media.description?.let { sanitizeDescription(it) }
        synopsis.text = description
        synopsis.isVisible = !description.isNullOrBlank()

        status.text = media.status ?: ""
        addToList.text = activity.getString(if (media.userStatus != null) R.string.hero_edit_list else R.string.hero_add_to_list)
        score.text = ((if (media.userScore == 0) (media.meanScore ?: 0) else media.userScore) / 10.0).toString()
        scoreBackground.setBackgroundResource(if (media.userScore != 0) R.drawable.hero_score_pill_user else R.drawable.hero_score_pill)

        if (media.anime != null) {
            totalLabel.text = " " + if ((media.anime.totalEpisodes ?: 0) != 1) episodePlural else episodeSingular
            total.text =
                if (media.anime.nextAiringEpisode != null) "${media.anime.nextAiringEpisode} / ${media.anime.totalEpisodes ?: "??"}"
                else (media.anime.totalEpisodes ?: "??").toString()
        } else if (media.manga != null) {
            totalLabel.text = " " + if ((media.manga.totalChapters ?: 0) != 1) chapterPlural else chapterSingular
            total.text = "${media.manga.totalChapters ?: "??"}"
        }

        val labels = media.genres.ifEmpty { media.tags }
        val count = minOf(4, labels.size)
        if (chips.childCount > count) chips.removeViews(count, chips.childCount - count)
        for (index in 0 until count) {
            val chip = chips.getChildAt(index) as? TextView ?: run {
                val inflater = LayoutInflater.from(chips.context)
                val added = inflater.inflate(R.layout.item_hero_genre_chip, chips, false) as TextView
                chips.addView(added)
                added
            }
            if (chip.text != labels[index]) chip.text = labels[index]
        }
    }

    private fun showSkeletonLayout(b: ItemMediaCompactBinding) {
        val density = activity.resources.displayMetrics.density
        b.itemCompactTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            width = (108 * density).toInt()
            height = (12 * density).toInt()
            bottomMargin = (4 * density).toInt()
            topMargin = (4 * density).toInt()
        }
        b.itemCompactTitle.background = ContextCompat.getDrawable(b.root.context, R.drawable.skeleton_text_placeholder)
        b.itemCompactProgressContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            width = (54 * density).toInt()
            height = (8 * density).toInt()
            topMargin = (2 * density).toInt()
        }
        b.itemCompactProgressContainer.background = ContextCompat.getDrawable(b.root.context, R.drawable.skeleton_stats_placeholder)
    }

    private fun showContentLayout(b: ItemMediaCompactBinding) {
        val density = activity.resources.displayMetrics.density
        b.itemCompactTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            width = (108 * density).toInt()
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            bottomMargin = 0
            topMargin = 0
        }
        b.itemCompactTitle.background = null
        b.itemCompactProgressContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            topMargin = 0
        }
        b.itemCompactProgressContainer.background = null
    }

    private fun bindCarouselLogo(
        media: Media,
        titleView: TextView,
        logoView: ImageView
    ) {
        logoView.tag = media.id
        val clearLogoEnabled: Boolean = PrefManager.getVal(PrefName.CarouselClearLogo)
        if (!clearLogoEnabled) {
            titleView.visibility = View.VISIBLE
            logoView.visibility = View.GONE
            return
        }

        val currentId = media.id

        fun showLogo(url: String) {
            logoView.loadLogoImage(
                url,
                onAccepted = {
                    if (logoView.tag == currentId) {
                        logoView.visibility = View.VISIBLE
                        titleView.visibility = View.GONE
                    }
                },
                onRejected = {
                    if (logoView.tag == currentId) {
                        titleView.visibility = View.VISIBLE
                        logoView.visibility = View.GONE
                    }
                }
            )
        }

        fun showTitle() {
            titleView.visibility = View.VISIBLE
            logoView.visibility = View.GONE
        }

        if (!media.clearLogo.isNullOrBlank()) {
            showTitle()
            showLogo(media.clearLogo!!)
        } else {
            showTitle()
            activity.lifecycleScope.launch(Dispatchers.Main) {
                val logo = CarouselLogoResolver.resolve(media)
                if (logoView.tag == currentId) {
                    if (!logo.isNullOrBlank()) {
                        media.clearLogo = logo
                        showLogo(logo)
                    } else {
                        showTitle()
                    }
                }
            }
        }
    }

    private val descriptions by lazy { android.util.LruCache<String, String>(32) }

    private fun sanitizeDescription(desc: String): String {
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

    inner class MediaViewHolder(val binding: ItemMediaCompactBinding) :
        TileHolder(binding.root, binding.itemCompactImage) {
        var skeleton: Boolean? = null

        init {
            if (matchParent) itemView.updateLayoutParams { width = -1 }
            itemView.setSafeOnClickListener {
                val currentAdapter = bindingAdapter as? MediaAdaptor ?: this@MediaAdaptor
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setSafeOnClickListener
                val media = currentAdapter.mediaAt(pos)
                if (media == null || media.id < 0) return@setSafeOnClickListener
                currentAdapter.clicked(
                    pos,
                    binding.itemCompactImage,
                    resizeBitmap(getBitmapFromImageView(binding.itemCompactImage), 100)
                )
            }
            itemView.setOnLongClickListener {
                val currentAdapter = bindingAdapter as? MediaAdaptor ?: this@MediaAdaptor
                currentAdapter.longClicked(bindingAdapterPosition)
            }
        }
    }

    inner class MediaLargeViewHolder(val binding: ItemMediaLargeBinding) :
        TileHolder(binding.root, binding.itemCompactImage) {
        init {
            itemView.setSafeOnClickListener {
                val currentAdapter = bindingAdapter as? MediaAdaptor ?: this@MediaAdaptor
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setSafeOnClickListener
                val media = currentAdapter.mediaAt(pos)
                if (media == null || media.id < 0) return@setSafeOnClickListener
                currentAdapter.clicked(
                    pos,
                    binding.itemCompactImage,
                    resizeBitmap(getBitmapFromImageView(binding.itemCompactImage), 100)
                )
            }
            itemView.setOnLongClickListener {
                val currentAdapter = bindingAdapter as? MediaAdaptor ?: this@MediaAdaptor
                currentAdapter.longClicked(bindingAdapterPosition)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    inner class MediaPageViewHolder(val binding: ItemMediaPageBinding) :
        TileHolder(binding.root, binding.itemCompactCover) {
        init {
            binding.itemCompactTitleContainer.setSafeOnClickListener { openHeroMedia(this) }
            binding.itemCompactDetails.setSafeOnClickListener { openHeroMedia(this) }
            binding.itemCompactAddToList.setSafeOnClickListener { editHeroList(this) }
            itemView.setOnTouchListener { _, _ -> true }
            binding.itemCompactTitleContainer.setOnLongClickListener { editHeroList(this) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    inner class MediaPageSmallViewHolder(val binding: ItemMediaPageSmallBinding) :
        TileHolder(binding.root, binding.itemCompactCover) {
        init {
            binding.itemCompactTitleContainer.setSafeOnClickListener { openHeroMedia(this) }
            binding.itemCompactDetails.setSafeOnClickListener { openHeroMedia(this) }
            binding.itemCompactAddToList.setSafeOnClickListener { editHeroList(this) }
            itemView.setOnTouchListener { _, _ -> true }
            binding.itemCompactTitleContainer.setOnLongClickListener { editHeroList(this) }
        }
    }

    private fun openHeroMedia(holder: RecyclerView.ViewHolder) {
        val currentAdapter = holder.bindingAdapter as? MediaAdaptor ?: this
        val pos = holder.bindingAdapterPosition
        if (pos == RecyclerView.NO_POSITION) return
        val media = currentAdapter.mediaAt(pos)
        if (media == null || media.id < 0) return
        currentAdapter.clicked(pos, null)
    }

    private fun editHeroList(holder: RecyclerView.ViewHolder): Boolean {
        val currentAdapter = holder.bindingAdapter as? MediaAdaptor ?: this
        return currentAdapter.longClicked(holder.bindingAdapterPosition)
    }

    fun clicked(position: Int, itemCompactImage: ImageView?, bitmap: Bitmap? = null) {
        if (position in 0 until itemCount) {
            val media = mediaAt(position) ?: return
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
    }


    fun longClicked(position: Int): Boolean {
        if (isOtherUser) return false
        if (position in 0 until itemCount) {
            val media = mediaAt(position) ?: return false
            if (media.id < 0) return false
            if (activity.supportFragmentManager.findFragmentByTag("list") == null) {
                MediaListDialogSmallFragment.newInstance(media)
                    .show(activity.supportFragmentManager, "list")
                return true
            }
        }
        return false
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

        return Bitmap.createScaledBitmap(source, newWidth, newHeight, true)
    }

}
