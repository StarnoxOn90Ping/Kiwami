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
    fallbackUrl: String? = null
): State<Bitmap?> {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val w = with(density) { width.roundToPx().coerceIn(1, 1440) }
    val h = with(density) { height.roundToPx().coerceIn(1, 1080) }
    val result = remember(url, w, h, version, blurred, fit, fallbackUrl) { mutableStateOf<Bitmap?>(null) }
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
        val request = ImageRequest.Builder(context)
            .data(source)
            .size(w, h)
            .scale(if (fit) Scale.FIT else Scale.FILL)
            .apply { if (blurred) transformations(SoftBlurTransformation(2)) }
            .allowHardware(false)
            .build()
        result.value = withContext(Dispatchers.IO) {
            val loaded = context.imageLoader.execute(request) as? SuccessResult
            loaded?.image?.toBitmap() ?: fallbackUrl?.let { fallback ->
                val retry = request.newBuilder().data(fallback).build()
                (context.imageLoader.execute(retry) as? SuccessResult)?.image?.toBitmap()
            }
        }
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
