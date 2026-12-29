package nox.kiwami.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.media.MediaCardActions
import nox.kiwami.media.cardSemi
import nox.kiwami.ui.components.KiwamiSkeleton
import nox.kiwami.ui.theme.Kiwami

@Composable
internal fun StoryMenu(home: HomeHeaderState) {

    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.home_stories_menu), Modifier.fillMaxWidth().clickable { expanded = !expanded }
            .padding(horizontal = 32.dp, vertical = 18.dp), fontFamily = cardSemi, color = Kiwami.colors.primary)
        if (expanded) {
            val host = home.ownerActivity
            HomeSlot(home, remember(host) { MediaCardActions(host, 0) })
        }
    }
}

@Composable
internal fun HomeSlot(state: HomeHeaderState, cards: MediaCardActions, friendsOnly: Boolean = false) {
    if (!state.social || state.stories?.isEmpty() == true) return
    if (friendsOnly && state.stories?.any { it.id != Anilist.userid && it.activity.isNotEmpty() } != true) return
    Box(Modifier.fillMaxWidth().height(98.dp)) { Stories(state, cards, friendsOnly) }
}

@Composable
private fun Stories(state: HomeHeaderState, cards: MediaCardActions, friendsOnly: Boolean) {
    val colors = Kiwami.colors
    val users = state.stories
    val watched = state.seen
    LazyRow(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (users == null) {
            items(6) { KiwamiSkeleton(null, Modifier.padding(8.dp).size(54.dp)) }
        } else {
            itemsIndexed(users, key = { _, user -> user.id }) { index, user ->
                val self = user.id == Anilist.userid
                if (friendsOnly && (self || user.activity.isEmpty())) return@itemsIndexed
                Column(Modifier.width(72.dp).combinedClickable(
                    onClick = { state.story(index, false) }, onLongClick = { state.story(index, true) }
                ), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                        val parts = remember(user.activity, watched) { user.activity.map { it.id.toString() in watched } }
                        Canvas(Modifier.fillMaxSize().padding(1.dp)) {
                            val arc = 360f / parts.size.coerceAtLeast(1)
                            val gap = if (parts.size > 1) minOf(5f, arc / 4) else 0f
                            val stroke = Stroke(2.dp.toPx())
                            if (parts.isEmpty()) drawCircle(colors.outline, style = stroke)
                            parts.forEachIndexed { i, seen ->
                                drawArc(if (seen || self) colors.outline else colors.primary,
                                    -90f + arc * i, arc - gap, false, style = stroke)
                            }
                        }
                        HomeImage(rememberHomeBitmap(cards, user.pfp, 44.dp, 44.dp),
                            Modifier.size(44.dp).clip(CircleShape).background(colors.card))
                    }
                    Text(if (self) stringResource(R.string.your_story) else user.name,
                        Modifier.padding(top = 3.dp), color = colors.onSurface, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
