package nox.kiwami.media

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import nox.kiwami.R
import nox.kiwami.home.PanelHandleHeight
import nox.kiwami.ui.theme.Kiwami
import kotlin.math.roundToInt

abstract class DetailPage : Fragment() {
    internal var content by mutableStateOf<@Composable () -> Unit>({})
    private var initialized = false

    internal abstract fun initializePage()
    internal abstract fun disposePage()

    override fun onStart() {
        super.onStart()
        if (!initialized) {
            initialized = true
            initializePage()
        }
    }

    override fun onDestroy() {
        if (initialized) disposePage()
        super.onDestroy()
    }
}

@Composable
internal fun DetailScreen(
    header: DetailHeaderState, cards: MediaCardActions, initial: Bitmap?, anime: Boolean, format: String?,
    selected: Int, comments: Boolean, pages: Map<Int, DetailPage>, incognito: Boolean, animate: Boolean, speed: Float,
    onHome: () -> Unit, onClose: () -> Unit, copy: () -> Unit, cover: () -> Unit, banner: () -> Unit,
    select: (Int) -> Unit, onTop: (Boolean) -> Unit
) {
    val rail = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density) > 0
    val layer = nox.kiwami.home.LocalHomeLayer.current
    val status = if (layer != null) PanelHandleHeight else with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val coverTop = if (layer != null) status + 87.dp else (status + 58.dp) * 1.5f
    val bar = status + 64.dp
    val colors = Kiwami.colors
    var collapsed by rememberSaveable { mutableFloatStateOf(0f) }
    val range = remember { FloatArray(1) }
    val connection = remember {
        object : NestedScrollConnection {
            fun consume(delta: Float): Offset {
                if (range[0] <= 0f) return Offset.Zero
                val old = collapsed * range[0]
                val next = (old - delta).coerceIn(0f, range[0])
                collapsed = next / range[0]
                return Offset(0f, old - next)
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (available.y < 0) consume(available.y) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (available.y > 0) consume(available.y) else Offset.Zero
        }
    }
    val drag = Modifier.draggable(rememberDraggableState { connection.consume(it) }, Orientation.Vertical)
    val atTop by remember { derivedStateOf { collapsed < .01f } }
    LaunchedEffect(atTop) { onTop(atTop) }
    val bannerActive by remember { derivedStateOf { collapsed < .625f } }
    val titleActive by remember { derivedStateOf { collapsed > .5f } }
    val states = rememberSaveableStateHolder()
    Row(Modifier.fillMaxSize().background(colors.background).navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f)) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().nestedScroll(connection)) {
                Layout(content = {
                    Box(Modifier.fillMaxWidth().height(coverTop + 72.dp).clipToBounds().then(drag)) {
                        DetailBanner(header, cards, animate && bannerActive, speed, banner)
                    }
                    Box(Modifier.fillMaxWidth().then(drag)) {
                        DetailHeader(header, copy)
                        Box(Modifier.padding(start = 32.dp, bottom = 78.dp).align(androidx.compose.ui.Alignment.BottomStart)
                            .size(108.dp, 160.dp)) {
                            DetailCover(header, cards, initial, cover)
                        }
                    }
                    Crossfade(selected, Modifier.fillMaxSize(), animationSpec = tween(160), label = "Details") { page ->
                        states.SaveableStateProvider(page) { pages[page]?.content?.invoke() }
                    }
                }, modifier = Modifier.fillMaxSize()) { children, constraints ->
                    val width = constraints.maxWidth
                    val height = constraints.maxHeight
                    val loose = Constraints(minWidth = width, maxWidth = width)
                    val art = children[0].measure(loose)
                    val details = children[1].measure(loose)
                    val expandedHeight = coverTop.roundToPx() + details.height
                    val distance = (expandedHeight - bar.roundToPx()).coerceAtLeast(0)
                    range[0] = distance.toFloat()
                    val shift = (collapsed * distance).roundToInt()
                    val visibleHeight = expandedHeight - shift
                    val body = children[2].measure(Constraints.fixed(width, (height - visibleHeight).coerceAtLeast(0)))
                    val slide = (collapsed * 1.6f).coerceIn(0f, 1f)
                    layout(width, height) {
                        art.placeWithLayer(0, (-shift * .4f).roundToInt()) { alpha = 1f - slide }
                        details.placeWithLayer((-width * slide).roundToInt(), coverTop.roundToPx() - shift) { alpha = 1f - slide }
                        body.place(0, visibleHeight)
                    }
                }
                Box(Modifier.fillMaxWidth().height(bar).graphicsLayer {
                    alpha = ((collapsed - .5f) * 2f).coerceIn(0f, 1f)
                }.background(colors.background).padding(top = status)) {
                    DetailTitle(header.title, incognito, titleActive, copy)
                }
                Row(Modifier.fillMaxWidth().padding(top = status + 16.dp, start = 16.dp, end = 16.dp)) {
                    Box(Modifier.size(32.dp)) { DetailTopAction(R.drawable.ic_round_home_24, stringResource(R.string.home), onHome) }
                    if (incognito) Box(Modifier.padding(start = 8.dp).size(32.dp)) {
                        DetailTopAction(R.drawable.ic_incognito_24, null)
                    }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(32.dp)) { DetailTopAction(R.drawable.ic_round_close_24, stringResource(R.string.close), onClose) }
                }
            }
            if (!rail && !ime) Box(Modifier.height(64.dp).fillMaxWidth().graphicsLayer {
                if (layer != null) {
                    translationY = (size.height + nox.kiwami.navBarHeight) * (1f - layer.reveal) - layer.offsetPx
                }
            }.background(colors.surface)) {
                DetailsTabs(anime, format, comments, selected, select)
            }
        }
        if (rail && !ime) Box(Modifier.width(92.dp).fillMaxHeight().padding(top = status)) {
            DetailsTabs(anime, format, comments, selected, select)
        }
    }
}
