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
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import nox.kiwami.onboarding.SoftBlurTransformation
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import coil3.request.CachePolicy
import kotlinx.coroutines.withContext
import nox.kiwami.media.MediaCardActions
import nox.kiwami.util.Logger

@Composable
internal fun rememberHomeBitmap(
    cards: MediaCardActions,
    url: String?,
    width: Dp,
    height: Dp,
    version: Long = 0,
    blurred: Boolean = false,
    fit: Boolean = false,
    fallbackUrl: String? = null,
    cinematic: Boolean = false,
    highRes: String? = null,
    deferMillis: Long = 0,
    onFailure: (() -> Unit)? = null
): State<Bitmap?> {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val w = with(density) { width.roundToPx().coerceIn(1, if (cinematic && fit) 2560 else 1440) }
    val h = with(density) { height.roundToPx().coerceIn(1, 1080) }
    val result = remember(url, w, h, version, blurred, fit, fallbackUrl, cinematic, highRes) { mutableStateOf<Bitmap?>(null) }
    val failure by rememberUpdatedState(onFailure)
    LaunchedEffect(result) {
        if (result.value != null) return@LaunchedEffect
        if (url.isNullOrBlank()) return@LaunchedEffect
        if (deferMillis > 0) delay(deferMillis)
        result.value = withContext(Dispatchers.IO) {
            val source = try {
                cards.coverModel(url)
            } catch (error: Exception) {
                Logger.log(error)
                return@withContext null
            }
            val request = ImageRequest.Builder(context)
                .size(w, h)
                .scale(if (fit) Scale.FIT else Scale.FILL)
                .apply {
                    if (blurred) transformations(SoftBlurTransformation(2))
                    if (cinematic) precision(coil3.size.Precision.EXACT)
                }
                .allowHardware(false)
            val upgrade = highRes?.takeIf { source == url && it.isNotBlank() }
            val candidates = if (upgrade == null && fallbackUrl == null) listOf(source)
                else listOfNotNull(upgrade, source, fallbackUrl).distinct()
            candidates.firstNotNullOfOrNull { data ->
                val load = request.data(data).build()
                val loaded = context.imageLoader.execute(load) as? SuccessResult
                loaded?.image?.toBitmap()?.also {
                    if (cinematic && android.util.Log.isLoggable("KiwamiHero", android.util.Log.DEBUG)) {
                        android.util.Log.d("KiwamiHero", "target=${w}x$h decoded=${it.width}x${it.height} upgraded=${data == upgrade}")
                    }
                }
            }
        }
        if (result.value == null) failure?.invoke()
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

@Composable
internal fun WarmDetailBanner(cards: MediaCardActions, url: String?, id: Int?) {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val width = context.resources.displayMetrics.widthPixels.coerceIn(1, 1440)
    val height = with(density) { (PanelHandleHeight + 159.dp).roundToPx().coerceIn(1, 1080) }
    LaunchedEffect(url, id, width, height) {
        if (id == null || id <= 0) return@LaunchedEffect
        delay(800)
        withContext(Dispatchers.IO) {
            nox.kiwami.connections.anilist.MediaDetailsCache.get(id)
            if (url.isNullOrBlank()) return@withContext
            val source = runCatching { cards.coverModel(url) }.getOrNull() ?: return@withContext
            val request = ImageRequest.Builder(context).data(source).size(width, height)
                .scale(Scale.FILL).allowHardware(false).networkCachePolicy(CachePolicy.DISABLED).build()
            context.imageLoader.execute(request)
        }
    }
}
