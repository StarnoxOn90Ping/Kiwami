package nox.kiwami.home

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import nox.kiwami.onboarding.SoftBlurTransformation
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.util.Logger

@Composable
internal fun rememberHomeBitmap(
    cards: MediaAdaptor,
    url: String?,
    width: Dp,
    height: Dp,
    version: Long = 0,
    blurred: Boolean = false,
    fit: Boolean = false,
    fallbackUrl: String? = null,
    cinematic: Boolean = false,
    highRes: String? = null,
    onFailure: (() -> Unit)? = null
): State<Bitmap?> {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val w = with(density) { width.roundToPx().coerceIn(1, if (cinematic && fit) 2560 else 1440) }
    val h = with(density) { height.roundToPx().coerceIn(1, 1080) }
    val result = remember(url, w, h, version, blurred, fit, fallbackUrl, cinematic, highRes) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(result) {
        if (result.value != null) return@LaunchedEffect
        if (url.isNullOrBlank()) return@LaunchedEffect
        val source = withContext(Dispatchers.IO) {
            try {
                cards.coverModel(url)
            } catch (error: Exception) {
                Logger.log(error)
                null
            }
        } ?: run {
            onFailure?.invoke()
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context)
            .data(source)
            .size(w, h)
            .scale(if (fit) Scale.FIT else Scale.FILL)
            .apply { if (blurred) transformations(SoftBlurTransformation(2)) }
            .allowHardware(false)
            .build()
        result.value = withContext(Dispatchers.IO) {
            val upgrade = highRes?.takeIf { source == url && it.isNotBlank() }
            val candidates = listOfNotNull(upgrade, source, fallbackUrl).distinct()
            candidates.firstNotNullOfOrNull { data ->
                val load = request.newBuilder().data(data).apply {
                    if (cinematic) precision(coil3.size.Precision.EXACT)
                }.build()
                val loaded = context.imageLoader.execute(load) as? SuccessResult
                loaded?.image?.toBitmap()?.also {
                    if (cinematic && android.util.Log.isLoggable("KiwamiHero", android.util.Log.DEBUG)) {
                        android.util.Log.d("KiwamiHero", "target=${w}x$h decoded=${it.width}x${it.height} upgraded=${data == upgrade}")
                    }
                }
            }
        }
        if (result.value == null) onFailure?.invoke()
    }
    return result
}

@Composable
internal fun HomeImage(image: State<Bitmap?>, modifier: Modifier, label: String? = null,
    alignment: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.Center) {
    Box(modifier) {
        val bitmap = image.value ?: return@Box
        Image(remember(bitmap) { bitmap.asImageBitmap() }, label, Modifier.matchParentSize(), alignment = alignment, contentScale = ContentScale.Crop)
    }
}
