package nox.kiwami.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.home.continuebar.LastPlayed
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.cardBold
import nox.kiwami.media.cardSemi
import nox.kiwami.ui.components.KiwamiSkeleton
import nox.kiwami.ui.theme.Kiwami

@Composable
internal fun HomeSlot(state: HomeHeaderState, cards: MediaAdaptor) {
    val entry = state.entry
    val social = state.social && state.stories?.isEmpty() != true
    if (entry == null && !social) return
    val both = entry != null && social
    val page = if (entry == null) 1 else if (!social) 0 else state.slot
    val density = LocalDensity.current.density
    var travel by remember { mutableFloatStateOf(0f) }
    val drag = rememberDraggableState { dy ->
        travel = (travel + dy).coerceIn(-72f * density, 72f * density)
    }
    val colors = Kiwami.colors
    Box(Modifier.fillMaxWidth().height(98.dp).clipToBounds().draggable(
        state = drag, orientation = Orientation.Vertical, enabled = both,
        onDragStarted = { travel = 0f },
        onDragStopped = { velocity ->
            if (kotlin.math.abs(travel) > 25f * density || kotlin.math.abs(velocity) > 520f * density) state.toggle()
            travel = 0f
        }
    )) {
        AnimatedContent(page, modifier = Modifier.fillMaxSize().graphicsLayer { translationY = travel * .5f },
            transitionSpec = {
                val direction = if (targetState == 1) 1 else -1
                (slideInVertically(tween(280)) { it * direction } + fadeIn()) togetherWith
                    (slideOutVertically(tween(280)) { -it * direction } + fadeOut())
            }, label = "Continue and stories") { selected ->
            if (selected == 0) {
                if (entry != null) ContinueCard(state, cards, entry)
            } else Stories(state, cards)
        }
        if (both) {
            val label = stringResource(R.string.home_switch_panel)
            Column(Modifier.align(Alignment.CenterEnd).size(32.dp, 64.dp)
                .semantics { contentDescription = label }.clickable(onClick = state::toggle),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                repeat(2) { i ->
                    val scale = animateFloatAsState(if (i == page) 1f else .72f, label = "Slot dot")
                    Box(Modifier.padding(vertical = 3.dp).size(6.dp).graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }.background(if (i == page) colors.primary else colors.onSurface.copy(alpha = .35f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(state: HomeHeaderState, cards: MediaAdaptor, entry: LastPlayed.Entry) {
    val colors = Kiwami.colors
    val shape = RoundedCornerShape(22.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val amount = animateFloatAsState(if (pressed) 1f else 0f, tween(120), label = "Play press")
    val image = rememberHomeBitmap(cards, entry.banner ?: entry.cover,
        (LocalConfiguration.current.screenWidthDp - 64).coerceAtLeast(1).dp, 93.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp).height(93.dp).graphicsLayer {
        scaleX = 1f - amount.value * .03f
        scaleY = scaleX
    }.clip(shape).background(colors.surface).border(1.dp, colors.onSurface.copy(alpha = .16f), shape)
        .clickable(interactionSource = interaction, indication = null, onClick = state::resumeMedia)) {
        HomeImage(image, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            listOf(colors.surface.copy(alpha = .25f), colors.surface.copy(alpha = .94f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 15.dp, end = 72.dp, bottom = 12.dp)) {
            val number = state.number
            val label = if (number == null) stringResource(if (entry.anime) R.string.continue_watching else R.string.continue_reading)
                else stringResource(if (entry.anime) R.string.home_continue_episode else R.string.home_continue_chapter, number)
            Text(label, fontSize = 9.5.sp, fontFamily = cardSemi, color = colors.primary, letterSpacing = 1.sp, maxLines = 1)
            Text(entry.name, fontSize = 16.8.sp, fontFamily = cardBold, color = colors.onSurface,
                overflow = TextOverflow.Ellipsis, maxLines = 1)
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp)
            .size(52.dp).background(colors.primary.copy(alpha = .3f), CircleShape).padding(6.dp)
            .graphicsLayer { scaleX = 1f - .1f * amount.value; scaleY = scaleX }
            .background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_round_play_arrow_24), null,
                Modifier.graphicsLayer { translationX = amount.value * 2.dp.toPx() }, tint = colors.onPrimary)
        }
    }
}

@Composable
private fun Stories(state: HomeHeaderState, cards: MediaAdaptor) {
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
