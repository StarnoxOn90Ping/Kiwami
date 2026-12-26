package nox.kiwami.home

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.util.Logger

@Composable
internal fun rememberHomeBitmap(
    cards: MediaAdaptor,
    url: String?,
    width: Dp,
    height: Dp,
    version: Long = 0
): State<Bitmap?> {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val w = with(density) { width.roundToPx().coerceIn(1, 1440) }
    val h = with(density) { height.roundToPx().coerceIn(1, 1080) }
    val result = remember(url, w, h, version) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(result) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        val source = withContext(Dispatchers.IO) {
            try {
                cards.coverModel(url)
            } catch (error: Exception) {
                Logger.log(error)
                null
            }
        } ?: return@LaunchedEffect
        val manager = Glide.with(context)
        val target = object : CustomTarget<Bitmap>(w, h) {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                result.value = resource
            }

            override fun onLoadCleared(placeholder: Drawable?) {
                result.value = null
            }
        }
        try {
            val request = manager.asBitmap().load(source).override(w, h).centerCrop().dontAnimate()
            if (version != 0L) request.signature(com.bumptech.glide.signature.ObjectKey(version))
            request.into(target)
            awaitCancellation()
        } finally {
            manager.clear(target)
        }
    }
    return result
}

@Composable
internal fun HomeImage(image: State<Bitmap?>, modifier: Modifier, label: String? = null) {
    Box(modifier) {
        val bitmap = image.value ?: return@Box
        Image(remember(bitmap) { bitmap.asImageBitmap() }, label, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}
