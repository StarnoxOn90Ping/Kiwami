package nox.kiwami.home

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.media.DetailSession
import nox.kiwami.media.DETAIL_SESSION
import nox.kiwami.media.user.LibrarySession
import kotlin.math.roundToInt
import nox.kiwami.util.renderTrace
import kotlinx.coroutines.flow.first
import android.content.Intent
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.bottomBarOrNull
import nox.kiwami.media.user.ListActivity
import nox.kiwami.navBarHeight
import nox.kiwami.statusBarHeight

internal val PanelHandleHeight = 34.dp
internal val LocalHomeLayer = staticCompositionLocalOf<HomeLayer?> { null }

private val openCurve = CubicBezierEasing(.22f, .72f, .22f, 1f)
private val closeCurve = CubicBezierEasing(.38f, .02f, .32f, 1f)

private fun smooth(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
internal fun rememberPanelRim(): GenericShape {
    val density = LocalDensity.current
    return remember(density) {
        GenericShape { size, _ ->
            asAndroidPath().apply {
                waveRim(size.width, density.density)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
        }
    }
}

internal class HomeLayer(val destination: Intent, restored: Boolean = false) {
    val menu = HomeMenu.entries.firstOrNull { it.name == destination.getStringExtra("homeMenu") }
    val library = destination.component?.className == ListActivity::class.java.name
    var progress by mutableFloatStateOf(if (restored) 1f else 0f)
        private set
    val front get() = smooth(progress / .54f)
    val reveal get() = smooth((progress - .32f) / .68f)
    var travelPx by mutableFloatStateOf(0f)
    var updateLibrary: (() -> Unit)? = null

    fun move(position: Float) {
        progress = position.coerceIn(0f, 1f)
        updateLibrary?.invoke()
    }

    val offsetPx get() = travelPx * (1f - progress)
    val surfaceProgress get() = smooth((progress - .12f) / .40f)

    suspend fun awaitOpen() {
        snapshotFlow { progress }.first { it == 1f }
    }
}

internal fun openHomeLayer(host: FragmentActivity, intent: Intent, prepare: () -> Unit = {}) {
    if (host.lifecycle.currentState != Lifecycle.State.RESUMED || host.isFinishing) return
    val nav = bottomBarOrNull
    if (host !is nox.kiwami.MainActivity || nav == null) {
        prepare()
        host.startActivity(intent)
        return
    }
    if (nav.layer != null || host.supportFragmentManager.isStateSaved) return
    prepare()
    nav.layer = HomeLayer(intent)
}

@Composable
internal fun HomeBackdrop(nav: WaveNavigation, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().graphicsLayer {
        val amount = nav.layer?.progress ?: 0f
        scaleX = 1f - (if (nav.layer?.menu != null) .04f else .055f) * amount
        scaleY = scaleX
    }) { content() }
}

@Composable
internal fun FragmentActivity.HomePanel(nav: WaveNavigation, layer: HomeLayer, libraryView: android.view.View, home: HomeHeaderState?) {
    val manager = supportFragmentManager
    val tag = when {
        layer.menu != null -> null
        layer.library -> "home.library"
        else -> DETAIL_SESSION
    }
    var closing by remember(layer) { mutableStateOf(false) }
    var session by remember(layer) { mutableStateOf(tag?.let { manager.findFragmentByTag(it) }) }
    LaunchedEffect(layer) {
        if (tag == null || session != null) return@LaunchedEffect
        do {
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            if (manager.isStateSaved) withFrameNanos { }
            if (nav.layer !== layer || closing) return@LaunchedEffect
        } while (manager.isStateSaved)
        val page = if (layer.library) LibrarySession() else DetailSession()
        page.arguments = android.os.Bundle().apply { putParcelable("destination", layer.destination) }
        renderTrace("Kiwami.panel.mount") {
            val tx = manager.beginTransaction()
            if (layer.library) tx.add(R.id.homeLibrary, page, tag) else tx.add(page, tag)
            tx.commitNow()
        }
        session = page
    }
    val scope = rememberCoroutineScope()
    val motion = ValueAnimator.areAnimatorsEnabled()
    var job by remember { mutableStateOf<Job?>(null) }
    fun settle(close: Boolean, first: Boolean = false, afterClose: (() -> Unit)? = null) {
        if (closing) return
        closing = close
        job?.cancel()
        job = scope.launch {
            val start = layer.progress
            val end = if (close) 0f else 1f
            if (motion && start != end) {
                val duration = when {
                    close -> ((if (layer.menu != null) 285 else 310) * start).roundToInt().coerceAtLeast(90)
                    !first -> 220
                    layer.menu != null -> 345
                    else -> 390
                }
                Animatable(start).animateTo(end, tween(duration, easing = if (close) closeCurve else openCurve)) {
                    layer.move(value)
                }
            }
            layer.move(end)
            if (close) {
                if (motion) withFrameNanos { }
                session?.let { page ->
                    if (!manager.isDestroyed) manager.beginTransaction().remove(page).commitNowAllowingStateLoss()
                }
                nav.layer = null
                if (!manager.isStateSaved && lifecycle.currentState == Lifecycle.State.RESUMED) afterClose?.invoke()
            }
        }
    }

    val mounted = layer.menu != null || session != null
    LaunchedEffect(mounted) {
        if (mounted && !closing && layer.progress == 0f) settle(false, first = true)
    }

    DisposableEffect(layer) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = settle(true)
        }
        onBackPressedDispatcher.addCallback(this@HomePanel, callback)
        onDispose {
            callback.remove()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        val density = LocalDensity.current
        val top = maxOf(maxHeight * .07f, with(density) { statusBarHeight.toDp() })
        val distance = with(density) {
            (constraints.maxHeight - navBarHeight - 89.dp.roundToPx() - top.roundToPx()).coerceAtLeast(1).toFloat()
        }
        val header = with(density) { top.roundToPx() + PanelHandleHeight.roundToPx() }
        if (layer.menu == null) SideEffect { layer.travelPx = distance }
        if (layer.library) {
            val barHeight = with(density) { 89.dp.toPx() } + navBarHeight
            DisposableEffect(libraryView, header, distance, barHeight) {
                val params = libraryView.layoutParams as android.widget.FrameLayout.LayoutParams
                params.topMargin = header
                libraryView.layoutParams = params
                val bounds = android.graphics.Rect()
                fun update() {
                    val height = libraryView.height
                    val shift = layer.offsetPx
                    libraryView.translationY = shift
                    libraryView.alpha = layer.surfaceProgress
                    val bottomClip = (height - shift - barHeight * (1f - layer.front)).roundToInt()
                    bounds.set(0, 0, libraryView.width, bottomClip.coerceAtLeast(0))
                    libraryView.clipBounds = bounds
                }
                val listener = android.view.View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
                libraryView.addOnLayoutChangeListener(listener)
                layer.updateLibrary = ::update
                update()
                onDispose {
                    layer.updateLibrary = null
                    libraryView.removeOnLayoutChangeListener(listener)
                    libraryView.clipBounds = null
                    libraryView.translationY = 0f
                    libraryView.alpha = 1f
                }
            }
        }
        val drag = rememberDraggableState { dy ->
            if (!closing) {
                layer.move(layer.progress - dy / layer.travelPx.coerceAtLeast(1f))
            }
        }
        val handle = Modifier.fillMaxWidth().height(PanelHandleHeight)
            .draggable(drag, Orientation.Vertical, enabled = !closing,
                onDragStarted = { job?.cancel() },
                onDragStopped = { velocity -> settle(velocity > with(density) { 650.dp.toPx() } || layer.progress < .79f) })
            .clickable(interactionSource = null, indication = null,
                onClickLabel = stringResource(R.string.close)) { settle(true) }
        if (layer.menu != null) {
            QuickPanel(layer, home, maxHeight - top, handle, { settle(true) }) { action ->
                settle(true, afterClose = action)
            }
            return@BoxWithConstraints
        }
        val colors = Kiwami.colors
        Spacer(Modifier.fillMaxSize().drawBehind {
            val amount = layer.progress
            if (amount > 0f) {
                val edge = top.toPx() + layer.offsetPx + 44.dp.toPx()
                drawRect(colors.background, size = size.copy(height = minOf(edge, size.height)), alpha = amount * amount)
            }
        })
        Box(Modifier.fillMaxWidth().height(top).clickable(
            interactionSource = null, indication = null, onClickLabel = stringResource(R.string.close)
        ) { settle(true) })
        Box(Modifier.padding(top = top).fillMaxSize()) {
            val rim = rememberPanelRim()
            Box(Modifier.fillMaxSize().graphicsLayer {
                shape = rim
                clip = true
                translationY = layer.offsetPx
            }.background(if (layer.library) colors.surface else colors.background)) {
                if (layer.library) {
                    val tint = remember(colors) {
                        Brush.verticalGradient(listOf(colors.primary.copy(alpha = .10f), colors.primary.copy(alpha = 0f)))
                    }
                    Spacer(Modifier.fillMaxWidth().height(76.dp).background(tint))
                } else {
                    val detail = session as? DetailSession
                    if (detail != null) {
                        CompositionLocalProvider(LocalHomeLayer provides layer) { detail.Render() }
                    }
                }
            }
            Box(Modifier.graphicsLayer { translationY = layer.offsetPx }.then(handle))
        }
    }
}
