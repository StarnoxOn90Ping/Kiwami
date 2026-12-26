package nox.kiwami

import coil3.request.*
import coil3.size.Scale
import coil3.size.Dimension
import nox.kiwami.media.images.withHeaders
import nox.kiwami.onboarding.SoftBlurTransformation
import coil3.load
import coil3.dispose
import android.widget.ImageView
import androidx.fragment.app.FragmentActivity
import nox.kiwami.ui.ImageViewDialog
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import java.io.File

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
    loadImage(file, size, size)
}

fun ImageView.loadImage(file: FileUrl?, width: Int = 0, height: Int = 0) {
    file ?: return
    val url = PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { file.url }
    if (url.isEmpty()) return
    val source = nox.kiwami.media.images.CustomMediaImages.overrideFor(url)
        ?: PinnedImages.fileFor(url) ?: url
    load(source) {
        withHeaders(file.headers)
        crossfade(true)
        if (width > 0 || height > 0) {
            size(if (width > 0) Dimension.Pixels(width) else Dimension.Undefined,
                if (height > 0) Dimension.Pixels(height) else Dimension.Undefined)
        }
    }
}

fun ImageView.loadLocalImage(file: File?, size: Int = 0) {
    if (file?.exists() == true) load(file) {
        crossfade(true)
        if (size > 0) size(size)
    }
}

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
    load(resolved) {
        size(targetWidth, targetHeight)
        scale(Scale.FIT)
        listener(
            onError = { _, _ -> onRejected() },
            onSuccess = { _, result ->
                val ratio = result.image.width.toFloat() / result.image.height.coerceAtLeast(1)
                if (ratio < MIN_LOGO_ASPECT_RATIO) {
                    this@loadLogoImage.setImageDrawable(null)
                    onRejected()
                } else onAccepted()
            }
        )
    }
}

fun blurImage(imageView: ImageView, originalBanner: String?) {
    bindBanner(imageView, originalBanner, 200, true)
}

private const val BANNER_SHARP_SIZE = 1080

fun loadBannerImage(imageView: ImageView, originalBanner: String?, size: Int = BANNER_SHARP_SIZE) {
    bindBanner(imageView, originalBanner, size, false)
}

private fun bindBanner(view: ImageView, url: String?, pixels: Int, blur: Boolean) {
    if (url == null) {
        view.dispose()
        view.setImageResource(R.drawable.linear_gradient_bg)
        return
    }
    val source = nox.kiwami.media.images.CustomMediaImages.overrideFor(url)
        ?: PrefManager.getVal<String>(PrefName.ImageUrl).ifEmpty { url }
    view.load(source) {
        if (pixels > 0) size(pixels)
        if (blur) transformations(SoftBlurTransformation(2))
    }
}

fun ImageView.openImage(title: String, image: String) {
    setOnLongClickListener {
        ImageViewDialog.newInstance(
            context as FragmentActivity, title, image
        )
    }
}
