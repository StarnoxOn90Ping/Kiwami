package nox.kiwami.media.user

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import nox.kiwami.media.cardBold
import nox.kiwami.ui.theme.Kiwami
import kotlin.math.abs

@Composable
internal fun CategoryStrip(labels: List<String>, index: Int, modifier: Modifier, select: (Int) -> Unit) {
    val colors = Kiwami.colors
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = remember { TextStyle(fontFamily = cardBold, fontSize = 14.sp) }
    val widths = remember(labels, density, measurer) {
        labels.map { label ->
            with(density) {
                val text = measurer.measure(label, style = style, maxLines = 1)
                (text.size.width.toDp() + 36.dp).coerceIn(88.dp, 230.dp)
            }
        }
    }
    val state = rememberLazyListState()
    val midpoint = with(density) { 44.dp.roundToPx() }
    val currentSelect by rememberUpdatedState(select)
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, tween(650, 150, CubicBezierEasing(.2f, .9f, .35f, 1.18f)))
    }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(index, widths) {
        val offset = with(density) { ((widths[index] - 88.dp) / 2).roundToPx() }
        if (placed) state.animateScrollToItem(index, offset)
        else state.scrollToItem(index, offset)
        placed = true
    }
    LaunchedEffect(state, widths, midpoint) {
        state.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Stop) {
                withFrameNanos { }
                snapshotFlow { state.isScrollInProgress }.first { !it }
                state.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - midpoint) }
                    ?.index?.takeIf { it in labels.indices }?.let(currentSelect)
            }
        }
    }
    val center by remember(state, index, widths, midpoint) {
        derivedStateOf {
            state.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - midpoint) }
                ?.index?.coerceIn(widths.indices) ?: index
        }
    }
    val pill = animateDpAsState(widths[center], tween(280, easing = CubicBezierEasing(.2f, .9f, .35f, 1.18f)),
        label = "Category width")
    BoxWithConstraints(modifier.fillMaxWidth().height(64.dp).graphicsLayer {
        translationY = (1f - entrance.value) * 140.dp.toPx()
    }.clip(CircleShape).background(colors.onSurface.copy(alpha = .13f)),
        contentAlignment = Alignment.Center) {
        val half = ((maxWidth - 88.dp) / 2).coerceAtLeast(0.dp)
        Box(Modifier.height(44.dp).width(pill.value).background(colors.primary, CircleShape))
        LazyRow(state = state, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = half),
            flingBehavior = rememberSnapFlingBehavior(state), verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(labels) { i, label ->
                Box(Modifier.width(widths[i]).fillMaxHeight().graphicsLayer {
                    val layout = state.layoutInfo
                    val item = layout.visibleItemsInfo.firstOrNull { it.index == i }
                    val distance = if (item == null) 1f else
                        (abs(item.offset + item.size / 2f - midpoint) / (layout.viewportSize.width * .38f).coerceAtLeast(1f))
                            .coerceIn(0f, 1f)
                    scaleX = 1.1f - .26f * distance
                    scaleY = scaleX
                    alpha = 1f - .55f * distance
                }.semantics { selected = index == i }.clickable { select(i) }, contentAlignment = Alignment.Center) {
                    Text(label, Modifier.padding(horizontal = 10.dp), style = style,
                        color = if (center == i) colors.onPrimary else colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
