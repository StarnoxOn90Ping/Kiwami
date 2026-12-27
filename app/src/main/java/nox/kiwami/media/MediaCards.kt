package nox.kiwami.media

import coil3.dispose
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import nox.kiwami.R
import nox.kiwami.blurImage
import nox.kiwami.ui.components.KiwamiSkeleton
import nox.kiwami.ui.theme.Kiwami
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.Color
import nox.kiwami.util.EpisodeNumbers

internal val cardBold = FontFamily(Font(R.font.poppins_bold))
internal val cardSemi = FontFamily(Font(R.font.poppins_semi_bold))

internal data class CardInfo(
    val title: String,
    val score: String,
    val personal: Boolean,
    val ongoing: Boolean,
    val dotPosition: Int,
    val relation: String?,
    val progress: EpisodeNumbers,
    val style: Int,
    val totals: String,
    val banner: String?,
    val loading: Boolean,
    val editable: Boolean,
    val showProgress: Boolean
)

@Composable
internal fun CardImage(view: ImageView, modifier: Modifier) {
    AndroidView(factory = {
        (view.parent as? ViewGroup)?.removeView(view)
        view
    }, modifier = modifier)
}

@Composable
internal fun Rating(info: CardInfo, hero: Boolean = false) {
    val shape = RoundedCornerShape(if (hero) 16.dp else 9.dp)
    val colors = Kiwami.colors
    val ink = colorResource(android.R.color.white)
    val shade = colorResource(android.R.color.black)
    val edge = if (info.personal) colors.tertiary else ink.copy(alpha = if (hero) .25f else .12f)
    Row(
        Modifier.background(shade.copy(alpha = if (hero) .4f else .6f), shape)
            .border(1.dp, edge, shape)
            .padding(horizontal = if (hero) 10.dp else 5.dp, vertical = if (hero) 3.dp else 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(info.score, color = ink, fontFamily = cardSemi, fontSize = if (hero) 13.sp else 11.sp)
        Spacer(Modifier.width(if (hero) 4.dp else 2.dp))
        Icon(painterResource(R.drawable.ic_round_star_24), null,
            Modifier.size(if (hero) 16.dp else 13.dp), tint = Kiwami.colors.primary)
    }
}

@Composable
private fun Poster(
    info: CardInfo,
    large: Boolean,
    pulse: State<Float>?,
    image: @Composable (Modifier) -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.size(if (large) 108.dp else 102.dp, if (large) 160.dp else 154.dp)) {
        val frame = Modifier.matchParentSize().shadow(4.dp, shape).background(Kiwami.colors.card)
        image(frame)
        if (!info.loading) {
            if (info.score.isNotEmpty()) Box(Modifier.align(Alignment.BottomEnd).padding(7.dp)) { Rating(info) }
            if (info.ongoing) {
                val corner = when (info.dotPosition) {
                    1 -> Alignment.TopEnd
                    2 -> Alignment.BottomStart
                    else -> Alignment.TopStart
                }
                val live = Color(nox.kiwami.util.LIVE_GREEN)
                val animation = pulse ?: nox.kiwami.ui.components.rememberShimmerPhase(
                    nox.kiwami.ui.components.KiwamiMotion(true, 1.33f)
                )
                Canvas(Modifier.align(corner).size(32.dp)) {
                    val phase = animation?.value ?: 0f
                    drawCircle(live.copy(alpha = .32f * (1f - phase)), (7f + phase * 8f).dp.toPx())
                    drawCircle(Color.Black.copy(alpha = .45f), 6.dp.toPx())
                    drawCircle(live, 5.dp.toPx())
                }
            }
        }
    }
}

@Composable
internal fun CompactCard(info: CardInfo, cover: ImageView, modifier: Modifier) {
    CompactCard(info, modifier, null) { CardImage(cover, it) }
}

@Composable
internal fun CompactCard(
    info: CardInfo,
    modifier: Modifier,
    pulse: State<Float>?,
    homeBadge: Boolean = false,
    image: @Composable (Modifier) -> Unit
) {
    Column(modifier.padding(top = 6.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Poster(info, false, pulse, image)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.width(108.dp)) {
            if (info.loading) {
                KiwamiSkeleton(null, Modifier.fillMaxWidth().padding(vertical = 4.dp).height(12.dp))
                if (info.showProgress) KiwamiSkeleton(null, Modifier.width(54.dp).height(8.dp))
            } else {
                val ink = Kiwami.colors.onSurface
                info.relation?.let {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.Center, Alignment.CenterVertically) {
                        Icon(painterResource(if (info.progress.isManga) R.drawable.ic_round_import_contacts_24
                            else R.drawable.ic_round_movie_filter_24), null, Modifier.size(18.dp), ink.copy(alpha = .58f))
                        Text(it, Modifier.padding(start = 4.dp), color = ink.copy(alpha = .58f),
                            fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(info.title, style = Kiwami.typography.body.copy(platformStyle = PlatformTextStyle(includeFontPadding = true)), color = ink, maxLines = 2, fontSize = with(LocalDensity.current) { 14.dp.toSp() },
                    lineHeight = with(LocalDensity.current) { 17.dp.toSp() },
                    overflow = TextOverflow.Ellipsis)
                if (info.showProgress) {
                    if (homeBadge && info.progress.watched != null) HomeProgress(info.progress)
                    else CardProgress(info.progress, info.style)
                }
            }
        }
    }
}

@Composable
internal fun LargeCard(info: CardInfo, cover: ImageView, modifier: Modifier) {
    LargeCard(info, modifier, { CardImage(cover, it) }) {
        AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
            modifier = Modifier.fillMaxWidth().height(152.dp),
            onReset = null,
            onRelease = { it.dispose() },
            update = {
                if (it.tag != info.banner) {
                    it.tag = info.banner
                    blurImage(it, info.banner)
                }
            })
    }
}

@Composable
internal fun LargeCard(
    info: CardInfo,
    modifier: Modifier,
    poster: @Composable (Modifier) -> Unit,
    banner: @Composable () -> Unit
) {
    val base = colorResource(R.color.nav_bg)
    val top = colorResource(R.color.nav_bg_inv)
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(base)) {
        if (!info.loading) {
            banner()
            Box(Modifier.fillMaxWidth().height(153.dp).background(Brush.verticalGradient(listOf(top, base))))
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Bottom) {
            Poster(info, true, null, poster)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                if (info.loading) {
                    KiwamiSkeleton(null, Modifier.fillMaxWidth().height(14.dp))
                } else {
                    Text(info.title, color = Kiwami.colors.onSurface, fontFamily = cardBold,
                        fontSize = with(LocalDensity.current) { 14.dp.toSp() }, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(info.totals, color = Kiwami.colors.onSurfaceVariant, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
internal fun NovelCard(title: String, cover: ImageView, expanded: Boolean, modifier: Modifier) {
    Column(modifier.width(114.dp).padding(6.dp)) {
        CardImage(cover, Modifier.size(102.dp, 154.dp).shadow(4.dp, RoundedCornerShape(16.dp)))
        Spacer(Modifier.height(6.dp))
        Text(title, if (expanded) Modifier else Modifier.basicMarquee(),
            style = Kiwami.typography.body, color = Kiwami.colors.onSurface, fontSize = 14.sp, maxLines = if (expanded) Int.MAX_VALUE else 1)
    }
}

@Composable
private fun HomeProgress(progress: EpisodeNumbers) {
    val colors = Kiwami.colors
    val label = if (progress.isManga) R.string.numbers_chapter else R.string.numbers_episode
    Row(Modifier.padding(top = 4.dp).background(colors.primary.copy(alpha = .14f), RoundedCornerShape(7.dp))
        .padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(if (progress.isManga) R.drawable.ic_round_import_contacts_24
            else R.drawable.ic_round_movie_filter_24), null, Modifier.size(13.dp), tint = colors.primary)
        Text(stringResource(label, progress.watched.toString()), Modifier.padding(start = 4.dp),
            color = colors.primary, fontSize = 10.sp, fontFamily = cardSemi, maxLines = 1)
        (progress.total ?: progress.aired)?.let {
            Text(" / $it", color = colors.onSurface, fontSize = 10.sp, fontFamily = cardSemi, maxLines = 1)
        }
    }
}
