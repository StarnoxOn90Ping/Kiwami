package nox.kiwami

import android.content.ContextWrapper
import android.app.Activity
import android.content.Context
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.fragment.app.FragmentActivity
import nox.kiwami.ui.ImageViewDialog
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import jp.wasabeef.glide.transformations.BlurTransformation
import java.io.File
import androidx.core.net.toUri

fun ImageView.loadImage(url: String?, size: Int = 0) {
    if (!url.isNullOrEmpty()) {
        nox.kiwami.media.images.CustomMediaImages.overrideFor(url)?.let {
            loadLocalImage(it, size)
            return
        }
        val localFile = if (url.startsWith("http") || url.startsWith("content://")) null else File(url)
        if (localFile != null && localFile.exists()) {
            loadLocalImage(localFile, size)
        } else {
            loadImage(FileUrl(url), size)
        }
    }
}

fun ImageView.loadImage(file: FileUrl?, size: Int = 0) {
    file?.url = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { file.url }
    nox.kiwami.media.images.CustomMediaImages.overrideFor(file?.url)?.let {
        loadLocalImage(it, size)
        return
    }
    if (file?.url?.isNotEmpty() == true) {
        tryWith {
            if (file.url.startsWith("content://")) {
                Glide.with(this.context).load(file.url.toUri()).transition(withCrossFade())
                    .override(size).into(this)
            } else {
                val pinned = PinnedImages.fileFor(file.url)
                if (pinned != null) {
                    Glide.with(this.context).load(pinned).transition(withCrossFade())
                        .override(size).into(this)
                } else {
                    val glideUrl = GlideUrl(file.url) { file.headers }
                    Glide.with(this.context).load(glideUrl).transition(withCrossFade()).override(size)
                        .into(this)
                }
            }
        }
    }
}

fun ImageView.loadImage(file: FileUrl?, width: Int = 0, height: Int = 0) {
    file?.url = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { file.url }
    nox.kiwami.media.images.CustomMediaImages.overrideFor(file?.url)?.let { custom ->
        tryWith {
            Glide.with(this.context).load(custom).transition(withCrossFade())
                .override(width, height).into(this)
        }
        return
    }
    if (file?.url?.isNotEmpty() == true) {
        tryWith {
            if (file.url.startsWith("content://")) {
                Glide.with(this.context).load(file.url.toUri()).transition(withCrossFade())
                    .override(width, height).into(this)
            } else {
                val pinned = PinnedImages.fileFor(file.url)
                if (pinned != null) {
                    Glide.with(this.context).load(pinned).transition(withCrossFade())
                        .override(width, height).into(this)
                } else {
                    val glideUrl = GlideUrl(file.url) { file.headers }
                    Glide.with(this.context).load(glideUrl).transition(withCrossFade())
                        .override(width, height)
                        .into(this)
                }
            }
        }
    }
}


fun ImageView.loadLocalImage(file: File?, size: Int = 0) {
    if (file?.exists() == true) {
        tryWith {
            Glide.with(this.context).load(file).transition(withCrossFade()).override(size)
                .into(this)
        }
    }
}

private const val BANNER_BLUR_RADIUS = 2
private const val BANNER_BLUR_SAMPLING = 2

private const val MIN_LOGO_ASPECT_RATIO = 1.6f
private const val LOGO_LOAD_SIZE = 1000

fun ImageView.loadLogoImage(url: String, onAccepted: () -> Unit, onRejected: () -> Unit) {
    if (!url.startsWith("http")) {
        onAccepted()
        loadImage(url)
        return
    }
    val resolved = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { url }
    val targetWidth = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
        .coerceIn(1, LOGO_LOAD_SIZE)
    val targetHeight = maxHeight.coerceIn(1, LOGO_LOAD_SIZE)
    Glide.with(context)
        .load(GlideUrl(resolved))
        .override(targetWidth, targetHeight)
        .fitCenter()
        .listener(object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?,
                model: Any?,
                target: Target<Drawable>,
                isFirstResource: Boolean
            ): Boolean {
                onRejected()
                return false
            }

            override fun onResourceReady(
                resource: Drawable,
                model: Any,
                target: Target<Drawable>,
                dataSource: DataSource,
                isFirstResource: Boolean
            ): Boolean {
                val ratio = resource.intrinsicWidth.toFloat() / resource.intrinsicHeight.coerceAtLeast(1)
                if (ratio < MIN_LOGO_ASPECT_RATIO) {
                    onRejected()
                    return true
                }
                onAccepted()
                return false
            }
        })
        .into(this)
}

private fun Context.findHostActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

fun blurImage(imageView: ImageView, originalBanner: String?) {
    val banner = nox.kiwami.media.images.CustomMediaImages.overrideFor(originalBanner)?.absolutePath
        ?: originalBanner
    if (banner != null) {
        val context = imageView.context
        if (context.findHostActivity()?.isDestroyed == false) {
            val url = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { banner }
            Glide.with(context as Context)
                .load(
                    if (banner.startsWith("http")) GlideUrl(url) else if (banner.startsWith("content://")) url.toUri() else File(url)
                )
                .diskCacheStrategy(DiskCacheStrategy.RESOURCE).override(400)
                .apply(
                    RequestOptions.bitmapTransform(
                        BlurTransformation(BANNER_BLUR_RADIUS, BANNER_BLUR_SAMPLING)
                    )
                )
                .into(imageView)
        }
    } else {
        imageView.setImageResource(R.drawable.linear_gradient_bg)
    }
}

private const val BANNER_SHARP_SIZE = 1080

fun loadBannerImage(imageView: ImageView, originalBanner: String?, size: Int = BANNER_SHARP_SIZE) {
    val banner = nox.kiwami.media.images.CustomMediaImages.overrideFor(originalBanner)?.absolutePath
        ?: originalBanner
    if (banner != null) {
        val context = imageView.context
        if (!(context as Activity).isDestroyed) {
            val url = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { banner }
            Glide.with(context as Context)
                .load(
                    if (banner.startsWith("http")) GlideUrl(url) else if (banner.startsWith("content://")) url.toUri() else File(url)
                )
                .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                .override(size)
                .into(imageView)
        }
    } else {
        imageView.setImageResource(R.drawable.linear_gradient_bg)
    }
}

fun ImageView.openImage(title: String, image: String) {
    setOnLongClickListener {
        ImageViewDialog.newInstance(
            context as FragmentActivity, title, image
        )
    }
}
