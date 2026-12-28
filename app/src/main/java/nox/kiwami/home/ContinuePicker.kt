package nox.kiwami.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.cardSemi
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.ui.theme.Kiwami

@Composable
internal fun StoryMenu(home: HomeHeaderState) {

    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.home_stories_menu), Modifier.fillMaxWidth().clickable { expanded = !expanded }
            .padding(horizontal = 32.dp, vertical = 18.dp), fontFamily = cardSemi, color = Kiwami.colors.primary)
        if (expanded) {
            val host = home.ownerActivity
            HomeSlot(home, remember(host) { MediaAdaptor(0, null, host) })
        }
    }
}

@Composable
internal fun ContinuePicker() {
    val colors = Kiwami.colors
    var selected by remember { mutableIntStateOf(PrefManager.getVal<Int>(PrefName.ContinueStyle)) }
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)
        .clip(RoundedCornerShape(20.dp)).background(colors.card).padding(12.dp)) {
        Text(stringResource(R.string.home_continue_style), color = colors.onSurface, fontFamily = cardSemi)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.home_gallery, R.string.home_poster, R.string.home_stack).forEachIndexed { style, label ->
                val active = selected == style
                val tint = if (active) colors.primary else colors.onSurfaceVariant
                val scale by androidx.compose.animation.core.animateFloatAsState(if (active) 1f else .87f, label = "Layout")
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .11f))
                    .clickable {
                        selected = style
                        PrefManager.setVal(PrefName.ContinueStyle, style)
                    }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(58.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                        contentAlignment = Alignment.Center) {
                        for (i in (if (style == 1) 0 else 2) downTo 0) {
                            val cover = when (i) {
                                1 -> R.drawable.onb_tile_02
                                2 -> R.drawable.preview_amber_manga
                                else -> R.drawable.preview_amber_carriage
                            }
                            Image(painterResource(cover), null, Modifier.size(if (style == 0) 58.dp else 34.dp, 50.dp)
                                .graphicsLayer {
                                    translationX = when (style) {
                                        0 -> (if (i == 0) 0.dp else if (i == 1) 61.dp else (-61).dp).toPx()
                                        1 -> (-19).dp.toPx()
                                        else -> (i * 9 - 10).dp.toPx()
                                    }
                                    if (style == 2) rotationZ = i * 10f - 8f
                                }.clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                        }
                        if (style == 1) Column(Modifier.offset(x = 21.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (w in listOf(31, 20, 27)) Spacer(Modifier.size(w.dp, 4.dp).background(tint))
                        }
                    }
                    Text(stringResource(label), fontSize = 12.sp, color = tint, fontFamily = cardSemi)
                }
            }
        }
    }
}
