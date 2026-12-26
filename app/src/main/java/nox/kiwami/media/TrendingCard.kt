package nox.kiwami.media

import coil3.dispose
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import nox.kiwami.R
import nox.kiwami.loadLogoImage
import nox.kiwami.ui.theme.Kiwami

internal data class TrendingInfo(
    val id: Int,
    val status: String,
    val synopsis: String,
    val labels: List<String>,
    val listed: Boolean,
    val logo: String?
)

@Composable
private fun TrendingTitle(title: String, url: String?) {
    val logoHeight = with(LocalDensity.current) { 84.dp.roundToPx() }
    key(url) {
        var accepted by remember { mutableStateOf(false) }
        Box {
            if (!accepted) {
                Text(title, color = Kiwami.colors.onSurface, fontFamily = cardBold, fontSize = 24.sp,
                    lineHeight = 31.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!url.isNullOrBlank()) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 84.dp).alpha(if (accepted) 1f else 0f),
                    factory = { context ->
                        ImageView(context).apply {
                            adjustViewBounds = true
                            maxHeight = logoHeight
                            scaleType = ImageView.ScaleType.FIT_START
                            contentDescription = title
                            loadLogoImage(url, { accepted = true }, { accepted = false })
                        }
                    },
                    onReset = null,
                    onRelease = { it.dispose() },
                    update = { it.contentDescription = title }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendingCard(
    info: CardInfo,
    hero: TrendingInfo,
    cover: ImageView,
    modifier: Modifier,
    open: () -> Unit,
    edit: () -> Unit
) {
    TrendingCard(info, hero, modifier, open, edit, { TrendingTitle(info.title, hero.logo) }) {
        CardImage(cover, it)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendingCard(
    info: CardInfo,
    hero: TrendingInfo,
    modifier: Modifier,
    open: () -> Unit,
    edit: () -> Unit,
    title: @Composable () -> Unit,
    poster: @Composable (Modifier) -> Unit
) {
    val colors = Kiwami.colors
    val pill = RoundedCornerShape(50)
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                title()
                FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(hero.status.uppercase(), color = colors.primary, fontFamily = cardBold, fontSize = 13.sp)
                    Text(info.totals, color = colors.onSurface, fontSize = 14.sp)
                    Rating(info, true)
                }
            }
            Spacer(Modifier.width(14.dp))
            val shape = RoundedCornerShape(12.dp)
            poster(Modifier.size(88.dp, 128.dp).clip(shape).border(1.dp, colors.divider, shape))
        }
        if (hero.synopsis.isNotBlank()) {
            Text(hero.synopsis, Modifier.padding(top = 12.dp), color = colors.onSurface.copy(alpha = .8f),
                fontSize = 13.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (hero.labels.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                hero.labels.forEach { label ->
                    Text(label, Modifier.background(colors.surface.copy(alpha = .74f), pill)
                        .border(1.dp, colors.divider, pill).padding(horizontal = 14.dp, vertical = 7.dp),
                        color = colors.onSurface, fontFamily = cardSemi, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val button = Modifier.weight(1f).height(48.dp).clip(pill)
            Box(button.background(colors.primary).clickable(onClick = open), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.details), fontSize = 15.sp, fontFamily = cardBold, color = colors.onPrimary)
            }
            Box(button.background(colors.surface.copy(alpha = .8f)).border(1.dp, colors.divider, pill)
                .clickable(onClick = edit), contentAlignment = Alignment.Center) {
                Text(stringResource(if (hero.listed) R.string.hero_edit_list else R.string.hero_add_to_list),
                    fontSize = 15.sp, fontFamily = cardBold, color = colors.onSurface)
            }
        }
    }
}
