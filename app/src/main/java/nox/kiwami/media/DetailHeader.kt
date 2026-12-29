package nox.kiwami.media

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import nox.kiwami.R
import nox.kiwami.connections.links.LinkBarView
import nox.kiwami.connections.links.LinkUiState
import nox.kiwami.home.rememberHomeBitmap
import nox.kiwami.ui.theme.Kiwami

internal class DetailHeaderState {
    var cover by mutableStateOf<String?>(null)
    var banner by mutableStateOf<String?>(null)
    var version by mutableStateOf(0L)
    var title by mutableStateOf("")
    var status by mutableStateOf("")
    var list by mutableStateOf("")
    var favorite by mutableStateOf<Boolean?>(null)
    var subscribed by mutableStateOf<Boolean?>(null)
    var mapping by mutableStateOf(false)
    var link by mutableStateOf<LinkUiState?>(null)
    var onLink: () -> Unit = {}
    var onList: () -> Unit = {}
    var onReset: () -> Unit = {}
    var onMap: () -> Unit = {}
    var onFavorite: () -> Unit = {}
    var onNotify: () -> Unit = {}
    var onCover: () -> Unit = {}
}

@Composable
internal fun DetailHeader(state: DetailHeaderState, copy: () -> Unit) {
    val colors = Kiwami.colors
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(start = 156.dp, end = 32.dp, bottom = 16.dp)
            .heightIn(min = 160.dp), verticalArrangement = Arrangement.Bottom) {
            Text(state.title, Modifier.combinedClickable(onLongClick = copy, onClick = {}),
                color = colors.onSurface, fontFamily = cardBold, fontSize = 16.sp, lineHeight = 22.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state.status, Modifier.weight(1f, fill = false).padding(end = 8.dp),
                    color = colors.onSurfaceVariant, fontSize = 14.sp)
                if (state.mapping) DetailAction(false, R.drawable.ic_round_search_sources_24,
                    R.drawable.ic_round_search_sources_24, R.string.search, state.onMap)
                state.favorite?.let {
                    DetailAction(it, R.drawable.ic_round_favorite_24, R.drawable.ic_round_favorite_border_24,
                        R.string.favourites, state.onFavorite)
                }
                state.subscribed?.let {
                    DetailAction(it, R.drawable.ic_round_notifications_active_24, R.drawable.ic_round_notifications_none_24,
                        R.string.notifications, state.onNotify)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 26.dp, bottom = 2.dp).height(60.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(16.dp)
            Box(Modifier.weight(1f).height(48.dp).clip(shape).border(1.dp, colors.onSurface, shape)
                .combinedClickable(role = Role.Button, onLongClick = { state.onReset() }, onClick = { state.onList() })
                .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text(state.list.uppercase(), Modifier.basicMarquee(), maxLines = 1, color = colors.secondary,
                    fontFamily = cardBold, fontSize = 14.sp)
            }
            state.link?.takeIf { it.connected }?.let { DetailLink(it, state.onLink) }
        }
    }
}

@Composable
private fun DetailAction(active: Boolean, on: Int, off: Int, label: Int, action: () -> Unit) {
    val description = stringResource(label)
    Box(Modifier.size(34.dp).clip(CircleShape).semantics { selected = active }
        .clickable(role = Role.Button, onClick = action), contentAlignment = Alignment.Center) {
        Crossfade(active, label = "Media action") {
            Icon(painterResource(if (it) on else off), description, Modifier.size(21.dp),
                tint = if (it) Kiwami.colors.primary else Kiwami.colors.onSurface)
        }
    }
}

@Composable
private fun DetailLink(state: LinkUiState, action: () -> Unit) {
    val look = LinkBarView.lookFor(state)
    val tint = Color(look.tint)
    val label = stringResource(look.label)
    val pulse = if (look.breathMillis > 0) rememberInfiniteTransition(label = "Tracker link").animateFloat(
        0f, 1f, infiniteRepeatable(tween(look.breathMillis.toInt()), RepeatMode.Reverse), label = "Tracker glow"
    ) else null
    Box(Modifier.size(60.dp).semantics { contentDescription = label }.clickable(role = Role.Button, onClick = action),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(48.dp)) {
            val radius = CornerRadius(16.dp.toPx())
            val stroke = Stroke(2.dp.toPx())
            pulse?.let { drawRoundRect(tint.copy(alpha = .1f + .27f * it.value), cornerRadius = radius) }
            drawRoundRect(tint, cornerRadius = radius, style = stroke)
            rotate(-45f) {
                for (x in listOf(-10, -2)) drawRoundRect(tint, center + Offset(x.dp.toPx(), -4.dp.toPx()),
                    Size(12.dp.toPx(), 8.dp.toPx()), CornerRadius(4.dp.toPx()), style = stroke)
            }
        }
        look.badge?.let {
            Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp).background(tint, CircleShape),
                contentAlignment = Alignment.Center) {
                Text(it, color = Kiwami.colors.background, fontSize = 12.sp, lineHeight = 14.sp, fontFamily = cardBold)
            }
        }
    }
}

@Composable
internal fun DetailCover(state: DetailHeaderState, cards: MediaCardActions, initial: Bitmap?, longPress: () -> Unit) {
    val image by rememberHomeBitmap(cards, state.cover, 108.dp, 160.dp, state.version)
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
        .combinedClickable(onLongClick = longPress, onClick = { state.onCover() })) {
        (image ?: initial)?.let { Image(it.asImageBitmap(), state.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
internal fun DetailBanner(state: DetailHeaderState, cards: MediaCardActions, animate: Boolean, speed: Float, longPress: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().combinedClickable(onLongClick = longPress, onClick = {})) {
        val blurred = state.banner.isNullOrBlank()
        val image by rememberHomeBitmap(cards, if (blurred) state.cover else state.banner,
            maxWidth, maxHeight, state.version, blurred = blurred)
        val background = Kiwami.colors.background
        val layer = nox.kiwami.home.LocalHomeLayer.current
        val panel = layer != null
        val preview = layer?.bannerPreview?.takeIf { state.version == 0L && !it.isRecycled }
        (image ?: preview)?.let { bitmap ->
            val pixels = remember(bitmap) { bitmap.asImageBitmap() }
            val pan = if (animate && image != null && !blurred && bitmap.width.toFloat() / bitmap.height > maxWidth.value / maxHeight.value)
                rememberInfiniteTransition(label = "Banner").animateFloat(-1f, 1f,
                    infiniteRepeatable(tween((10000 + 15000 * speed).toInt().coerceAtLeast(1)),
                        RepeatMode.Reverse, StartOffset((5000 + 7500 * speed).toInt().coerceAtLeast(0), StartOffsetType.FastForward)),
                    label = "Pan") else null
            Canvas(Modifier.fillMaxSize()) {
                val scale = maxOf(size.width / pixels.width, size.height / pixels.height)
                val width = (pixels.width * scale).toInt()
                val height = (pixels.height * scale).toInt()
                val x = (size.width - width) * (1f + (pan?.value ?: 0f)) / 2
                drawImage(pixels, dstOffset = androidx.compose.ui.unit.IntOffset(x.toInt(), ((size.height - height) / 2).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(width, height))
            }
        }
        Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to background.copy(alpha = if (panel) .42f else .1f),
            .45f to background.copy(alpha = if (panel) .26f else .5f), 1f to background)))
    }
}

@Composable
internal fun DetailTopAction(icon: Int, label: String?, action: (() -> Unit)? = null) {
    val colors = Kiwami.colors
    Box(Modifier.fillMaxSize().clip(CircleShape).background(if (action == null) colors.onSurface else colors.surface)
        .then(if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(24.dp),
            tint = if (action == null) colors.background else colors.onSurface)
    }
}

@Composable
internal fun DetailTitle(title: String, incognito: Boolean, active: Boolean, copy: () -> Unit) {
    if (!active) return
    Box(Modifier.fillMaxSize().padding(start = if (incognito) 96.dp else 64.dp, end = 64.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(title, Modifier.combinedClickable(onLongClick = copy, onClick = {}).basicMarquee(),
            color = Kiwami.colors.onSurface, fontSize = 16.sp, fontFamily = cardBold, maxLines = 1)
    }
}
