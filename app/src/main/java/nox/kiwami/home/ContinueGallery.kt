package nox.kiwami.home

import android.animation.ValueAnimator
import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import nox.kiwami.R
import nox.kiwami.media.CarouselLogoResolver
import nox.kiwami.media.Media
import nox.kiwami.media.MediaCardActions
import nox.kiwami.media.cardBold
import nox.kiwami.media.cardSemi
import nox.kiwami.onboarding.SoftBlurTransformation
import nox.kiwami.ui.theme.Kiwami

private const val ROTATION_MS = 6000L

@Composable
internal fun ContinueGallery(state: HomeHeaderState, cards: MediaCardActions, inset: Dp, running: Boolean) {
    val rows = state.recent
    val colors = Kiwami.colors
    val shade = remember(colors) {
        val bg = colors.background
        Brush.verticalGradient(0f to bg.copy(alpha = .72f), .28f to bg.copy(alpha = .14f),
            .57f to bg.copy(alpha = .52f), .83f to bg)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        if (rows.isEmpty()) {
            val banner = rememberHomeBitmap(cards, state.banner, width, 148.dp + inset, state.bannerVersion)
            Box(Modifier.fillMaxWidth().height(148.dp + inset)) {
                HomeImage(banner, Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(shade))
            }
            return@BoxWithConstraints
        }
        val count = rows.size
        val motion = ValueAnimator.areAnimatorsEnabled()
        val coverWidth = (width * .405f).coerceAtMost(190.dp)
        val coverHeight = coverWidth * 1.5f
        val top = inset + 80.dp
        val bannerHeight = top + coverHeight + 92.dp
        key(rows.map { it.media.id to (it.media.anime != null) }) {
            val scope = rememberCoroutineScope()
            val pager = rememberPagerState(initialPage = if (count > 1) count * 2 else 0) {
                if (count > 1) count * 5 else 1
            }
            val moving = pager.isScrollInProgress
            val current = pager.currentPage % count
            val covers = ArrayList<State<Bitmap?>>(count)
            val banners = ArrayList<Bitmap?>(count)
            rows.forEachIndexed { index, item ->
                val cover = rememberHomeBitmap(cards, item.cover ?: item.banner, coverWidth, coverHeight,
                    fallbackUrl = item.banner?.takeIf { item.cover != null },
                    cinematic = true, highRes = item.media.cinematicCover)
                covers.add(cover)
                banners.add(GalleryBanner(item, cards, cover, width, bannerHeight, pager, index, count,
                    running && !moving && current == index, state.bannerMotion && motion, state.animationSpeed))
            }
            Box(Modifier.fillMaxWidth().height(bannerHeight).background(shade))
            fun openTitle(index: Int, resume: Boolean) {
                if (pager.isScrollInProgress) return
                if (resume && index == 0 && state.entry != null) {
                    state.resumeMedia()
                } else {
                    cards.openBitmapCard(rows[index].media.copy(cameFromContinue = resume),
                        covers[index].value, fromHome = true, resume = resume, banner = banners[index])
                }
            }
            fun go(page: Int) {
                scope.launch {
                    if (motion) pager.animateScrollToPage(page, animationSpec = tween(480))
                    else pager.scrollToPage(page)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = top), horizontalAlignment = Alignment.CenterHorizontally) {
                val rail = width.coerceAtMost(coverWidth * 2.5f)
                HorizontalPager(state = pager,
                    contentPadding = PaddingValues(horizontal = (rail - coverWidth) / 2),
                    pageSpacing = coverWidth * .15f,
                    modifier = Modifier.width(rail).height(coverHeight)) { page ->
                    val index = page % count
                    val media = rows[index].media
                    val shape = RoundedCornerShape(16.dp)
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val distance = if (motion) abs(pager.currentPage - page + pager.currentPageOffsetFraction)
                            .coerceAtMost(1f) else if (page == pager.currentPage) 0f else 1f
                        scaleX = 1f - .12f * distance
                        scaleY = scaleX
                        alpha = 1f - .48f * distance
                    }.clip(shape).background(colors.card).border(1.dp, colors.onSurface.copy(alpha = .16f), shape)
                        .combinedClickable(onClick = {
                            if (page == pager.currentPage) openTitle(index, false) else go(page)
                        }, onLongClick = { cards.editCard(media) })) {
                        HomeImage(covers[index], Modifier.matchParentSize(), media.userPreferredName)
                    }
                }
                val logos = ArrayList<State<Bitmap?>>(count)
                rows.forEachIndexed { index, item ->
                    logos.add(rememberGalleryLogo(item.media, cards, state.logos, running && !moving && current == index))
                }
                GalleryCaption(rows[current], logos[current], state.trackingOnly, pager, motion,
                    { openTitle(current, false) }, { cards.editCard(rows[current].media) },
                    { openTitle(current, !state.trackingOnly) })
                if (count > 1) GalleryTimer(pager, rows, running, motion, ::go)
                else Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun rememberGalleryLogo(media: Media, cards: MediaCardActions, enabled: Boolean, active: Boolean): State<Bitmap?> {
    var resolved by remember(media.id, media.idMAL) { mutableStateOf<String?>(null) }
    val logo = media.clearLogo?.takeIf { it.isNotBlank() } ?: resolved
    LaunchedEffect(enabled, active, media.id, media.idMAL, logo) {
        if (enabled && active && logo == null) resolved = CarouselLogoResolver.resolve(media).orEmpty()
    }
    return rememberHomeBitmap(cards, logo.takeIf { enabled }, 300.dp, 62.dp, fit = true)
}

@Composable
private fun GalleryBanner(
    item: ContinueItem, cards: MediaCardActions, cover: State<Bitmap?>, width: Dp, height: Dp,
    pager: PagerState, index: Int, count: Int, active: Boolean, animate: Boolean, speed: Float
): Bitmap? {
    var failed by remember(item.banner, width, height) { mutableStateOf(false) }
    val banner = rememberHomeBitmap(cards, item.banner, width * 2.7f, height,
        fit = true, cinematic = true, deferMillis = if (active) 0L else 180L, onFailure = { failed = true })
    val blur = failed || item.banner.isNullOrBlank()
    val bitmap = if (blur) {
        val source = cover.value
        key(source) {
            produceState<Bitmap?>(null) {
                if (source != null) value = withContext(Dispatchers.Default) {
                    blurredCover(source)
                }
            }.value
        }
    } else banner.value
    if (bitmap == null) return null
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val pan = remember(bitmap, animate) { Animatable(0f) }
    var end by remember(pan) { mutableFloatStateOf(if (index % 2 == 0) 1f else -1f) }
    LaunchedEffect(pan, active, speed) {
        if (active && animate && !blur) {
            val duration = (10000 + 15000 * speed).toInt().coerceAtLeast(1)
            while (ValueAnimator.areAnimatorsEnabled()) {
                pan.animateTo(end, tween((duration * abs(end - pan.value) / 2).toInt().coerceAtLeast(1), easing = LinearEasing))
                end = -end
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        val offset = pager.currentPage % count - index + pager.currentPageOffsetFraction
        val distance = minOf(abs(offset), count - abs(offset))
        val alpha = (1f - distance).coerceIn(0f, 1f)
        if (alpha <= 0f) return@Canvas
        val scale = maxOf(size.width / image.width, size.height / image.height)
        val w = (image.width * scale).roundToInt()
        val h = (image.height * scale).roundToInt()
        val x = (size.width - w) * (.5f + .43f * pan.value)
        drawImage(image, dstOffset = IntOffset(x.roundToInt(), ((size.height - h) / 2).roundToInt()),
            dstSize = IntSize(w, h), alpha = alpha)
    }
    return bitmap
}

@Composable
private fun GalleryCaption(
    item: ContinueItem, logo: State<Bitmap?>, trackingOnly: Boolean, pager: PagerState, motion: Boolean,
    openTitle: () -> Unit, edit: () -> Unit, resume: () -> Unit
) {
    val colors = Kiwami.colors
    val anime = item.media.anime != null
    val title = item.media.userPreferredName
    val action = stringResource(if (anime) R.string.continue_watching else R.string.continue_reading)
    val art = logo.value?.takeIf { it.isWideTitleLogo() }
    val titleHeight = with(LocalDensity.current) { maxOf(62.dp, 58.sp.toDp()) }
    Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(top = 18.dp, start = 24.dp, end = 24.dp)
        .graphicsLayer {
            if (motion) {
                val offset = pager.currentPageOffsetFraction
                alpha = (1f - abs(offset) * 2f).coerceIn(0f, 1f)
                translationX = -offset * 38.dp.toPx()
            }
        }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(action.uppercase(), fontFamily = cardBold, color = colors.primary,
            fontSize = 10.sp, letterSpacing = 1.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(titleHeight).combinedClickable(onClick = openTitle, onLongClick = edit),
            contentAlignment = Alignment.Center) {
            if (art != null) {
                Image(remember(art) { art.asImageBitmap() }, title,
                    Modifier.widthIn(max = 300.dp).fillMaxSize().padding(vertical = 4.dp), contentScale = ContentScale.Fit)
            } else {
                Text(title, color = colors.onSurface, fontFamily = cardBold, fontSize = 23.sp, lineHeight = 26.sp,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                val number = item.number
                val total = item.total
                if (number != null) {
                    val label = stringResource(if (anime) R.string.numbers_episode else R.string.numbers_chapter, number.toString())
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (total == null) label else stringResource(R.string.home_continue_of, label, total),
                            Modifier.weight(1f), fontSize = 13.sp, fontFamily = cardSemi, color = colors.onSurface)
                        val pos = item.position
                        if (pos != null && pos.current < pos.total) {
                            val detail = if (anime) stringResource(R.string.home_continue_minutes,
                                (pos.total - pos.current + 59999L) / 60000L)
                            else stringResource(R.string.home_continue_pages, pos.current, pos.total)
                            Text(detail, fontSize = 11.sp, color = colors.onSurface.copy(alpha = .78f))
                        }
                    }
                    if (total != null) {
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape)
                            .background(colors.onSurface.copy(alpha = .22f))) {
                            Box(Modifier.fillMaxWidth((number.toFloat() / total).coerceIn(0f, 1f))
                                .fillMaxHeight().background(colors.primary))
                        }
                    }
                } else {
                    Text(title, fontFamily = cardSemi, color = colors.onSurface, fontSize = 13.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.size(52.dp).background(colors.primary.copy(alpha = .2f), CircleShape).padding(4.dp)
                .clip(CircleShape).background(colors.primary).clickable(onClick = resume),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(if (trackingOnly) R.drawable.ic_round_info_24 else if (anime)
                    R.drawable.ic_round_play_arrow_24 else R.drawable.ic_round_import_contacts_24),
                    if (trackingOnly) title else action, Modifier.size(28.dp), tint = colors.onPrimary)
            }
        }
    }
}

@Composable
private fun GalleryTimer(
    pager: PagerState, rows: List<ContinueItem>, running: Boolean, motion: Boolean, go: (Int) -> Unit
) {
    val count = rows.size
    val colors = Kiwami.colors
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    val moving = pager.isScrollInProgress || dragging
    val settled = pager.settledPage
    var elapsed by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager, running, moving, settled) {
        if (moving) {
            elapsed = 0L
            return@LaunchedEffect
        }
        if (settled !in count until count * 4) {
            pager.scrollToPage(count * 2 + settled % count)
            return@LaunchedEffect
        }
        if (!running) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (elapsed < ROTATION_MS) {
            val now = withFrameMillis { it }
            elapsed += now - last
            last = now
        }
        if (!pager.isScrollInProgress && pager.currentPage == settled) {
            elapsed = 0L
            scope.launch { pager.animateScrollToPage(settled + 1, animationSpec = tween(680)) }
        }
    }
    Row(Modifier.padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val current = pager.currentPage
            val selected = current % count == i
            val length by animateDpAsState(if (selected) 52.dp else 6.dp,
                if (motion) tween(320) else snap(), label = "Continue indicator")
            Box(Modifier.width(28.dp + (length - 6.dp) * (34f / 46f)).height(32.dp).clickable(onClickLabel = rows[i].media.userPreferredName) {
                elapsed = 0L
                val forward = (i - current % count + count) % count
                val target = current + if (forward > count / 2) forward - count else forward
                if (target != current) go(target.coerceIn(0, pager.pageCount - 1))
            }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.width(length)
                    .height(5.dp).clip(CircleShape)) {
                    if (selected) {
                        drawRect(colors.primary.copy(alpha = .32f))
                        val fraction = if (motion) (elapsed.toFloat() / ROTATION_MS).coerceAtMost(1f) else 1f
                        drawRect(colors.primary, size = Size(size.width * fraction, size.height))
                    } else drawRect(colors.onSurface.copy(alpha = .4f))
                }
            }
        }
    }
}

private val softCovers = java.util.WeakHashMap<Bitmap, java.lang.ref.WeakReference<Bitmap>>()

private suspend fun blurredCover(source: Bitmap): Bitmap {
    synchronized(softCovers) {
        softCovers[source]?.get()?.takeUnless { it.isRecycled }?.let { return it }
    }
    val scale = minOf(1f, 320f / maxOf(source.width, source.height))
    val small = Bitmap.createScaledBitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1),
        (source.height * scale).roundToInt().coerceAtLeast(1), true)
    val result = SoftBlurTransformation(12).transform(small, coil3.size.Size.ORIGINAL)
    synchronized(softCovers) { softCovers[source] = java.lang.ref.WeakReference(result) }
    return result
}
