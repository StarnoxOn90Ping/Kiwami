package nox.kiwami.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nox.kiwami.media.*
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.ui.theme.Kiwami

internal fun android.graphics.Bitmap.isWideTitleLogo() = width >= height * 1.6f

@Composable
internal fun DiscoveryCarousel(entries: List<HomeEntry>, cards: MediaCardActions, active: Boolean) {
    val colors = Kiwami.colors
    val height = 430.dp + with(LocalDensity.current) { statusBarHeight.toDp() }
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        val count = entries.size
        if (count == 0) {
            CircularProgressIndicator(color = colors.primary)
            return@Box
        }
        val loop = count > 1
        val pager = rememberPagerState(initialPage = if (loop) count * 2 else 0) {
            if (loop) count * 5 else 1
        }
        val moving = pager.isScrollInProgress
        val enabled = active && !moving && ValueAnimator.areAnimatorsEnabled()
        LaunchedEffect(enabled, count, pager.currentPage) {
            if (!enabled || !loop) return@LaunchedEffect
            val page = pager.currentPage
            if (page !in count until count * 4) {
                pager.scrollToPage(count * 2 + page % count)
            } else if (PrefManager.getVal<Boolean>(PrefName.TrendingScroller)) {
                delay(4000)
                pager.animateScrollToPage(page + 1)
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(),
            key = { page -> "$page-${entries[page % count].key}" }) { page ->
            Hero(entries[page % count], cards, enabled && pager.currentPage == page)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 17.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) { index ->
                val selected = pager.currentPage % count == index
                val width by animateDpAsState(if (selected) 18.dp else 6.dp, tween(220), label = "Page dot")
                Box(Modifier.size(width, 6.dp).background(
                    if (selected) colors.primary else colors.onSurface.copy(alpha = .35f), CircleShape))
            }
        }
    }
}

@Composable
private fun Hero(entry: HomeEntry, cards: MediaCardActions, active: Boolean) {
    val media = entry.media
    val info = remember(entry) { cards.cardInfo(media) }
    val cover = rememberHomeBitmap(cards, media.cover, 88.dp, 128.dp)
    val blur = media.banner.isNullOrBlank()
    val banner = rememberHomeBitmap(cards, info.banner, if (blur) 110.dp else 540.dp,
        if (blur) 110.dp else 430.dp, blurred = blur)
    val colors = Kiwami.colors
    val gradient = remember(colors) {
        Brush.verticalGradient(listOf(colors.background.copy(alpha = .5f),
            colors.background.copy(alpha = .36f), colors.background))
    }
    val hero = remember(entry) {
        TrendingInfo(media.id, media.status.orEmpty(),
            media.description?.let(cards::sanitizeDescription).orEmpty(),
            media.genres.ifEmpty { media.tags }.take(4), media.userStatus != null, media.clearLogo)
    }
    val logos = remember(active) { PrefManager.getVal<Boolean>(PrefName.CarouselClearLogo) }
    var logo by remember(entry) { mutableStateOf(hero.logo) }
    LaunchedEffect(entry, active, logos) {
        if (active && logos && logo.isNullOrBlank()) {
            CarouselLogoResolver.resolve(media)?.let {
                media.clearLogo = it
                logo = it
            }
        }
    }
    val pan = remember(entry) { Animatable(0f) }
    LaunchedEffect(active, entry) {
        if (active && PrefManager.getVal<Boolean>(PrefName.BannerAnimations)) {
            val duration = (10000 + 15000 * PrefManager.getVal<Float>(PrefName.AnimationSpeed)).toInt().coerceAtLeast(1)
            while (true) {
                pan.animateTo(if (pan.value > 0f) -1f else 1f, tween(duration))
            }
        }
    }
    val open: () -> Unit = { cards.openBitmapCard(media, cover.value, fromHome = true, banner = banner.value) }
    val edit: () -> Unit = { cards.editCard(media) }
    Box(Modifier.fillMaxSize().clipToBounds().combinedClickable(onClick = open, onLongClick = edit)) {
        HomeImage(banner, Modifier.matchParentSize().graphicsLayer {
            val shift = pan.value
            scaleX = 1f + .06f * kotlin.math.abs(shift)
            scaleY = scaleX
            translationX = size.width * .025f * shift
        })
        Box(Modifier.matchParentSize().background(gradient))
        TrendingCard(info, hero, Modifier.align(Alignment.BottomCenter), open, edit, {
            val image = rememberHomeBitmap(cards, logo.takeIf { logos }, 300.dp, 84.dp, fit = true).value
            if (image != null && image.isWideTitleLogo()) {
                Image(remember(image) { image.asImageBitmap() }, info.title,
                    Modifier.fillMaxWidth().heightIn(max = 84.dp), Alignment.CenterStart, ContentScale.Fit)
            } else {
                Text(info.title, color = colors.onSurface, fontFamily = cardBold,
                    fontSize = 24.sp, lineHeight = 31.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }) { HomeImage(cover, it) }
    }
}
