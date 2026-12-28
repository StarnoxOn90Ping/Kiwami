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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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

internal class HomeLayer(val destination: Intent, restored: Boolean = false) {
    val library = destination.component?.className == ListActivity::class.java.name
    var progress by mutableFloatStateOf(if (restored) 1f else 0f)
        private set
    var front by mutableFloatStateOf(progress)
        private set
    var reveal by mutableFloatStateOf(progress)
        private set
    var travelPx by mutableFloatStateOf(0f)
    var updateLibrary: (() -> Unit)? = null

    fun move(position: Float, foreground: Float = position, content: Float = position) {
        progress = position.coerceIn(0f, 1f)
        front = foreground.coerceIn(0f, 1f)
        reveal = content.coerceIn(0f, 1f)
        updateLibrary?.invoke()
    }

    val offsetPx get() = travelPx * (1f - progress)
    val surfaceProgress: Float
        get() {
            val t = ((progress - .12f) / .40f).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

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
        scaleX = 1f - .055f * amount
        scaleY = scaleX
    }) { content() }
}

@Composable
internal fun FragmentActivity.HomePanel(nav: WaveNavigation, layer: HomeLayer, libraryView: android.view.View) {
    val manager = supportFragmentManager
    val tag = if (layer.library) "home.library" else DETAIL_SESSION
    var closing by remember(layer) { mutableStateOf(false) }
    var session by remember(layer) { mutableStateOf(manager.findFragmentByTag(tag)) }
    LaunchedEffect(layer) {
        if (session != null) return@LaunchedEffect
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
    fun smooth(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun settle(close: Boolean, first: Boolean = false) {
        if (closing) return
        closing = close
        job?.cancel()
        job = scope.launch {
            val end = if (close) 0f else 1f
            if (motion && (first || close)) {
                val start = layer.progress
                val front = layer.front
                val reveal = layer.reveal
                val duration = if (close) (420 * start).roundToInt().coerceAtLeast(1) else 520
                Animatable(0f).animateTo(1f, tween(duration, easing = LinearEasing)) {
                    val elapsed = value * duration
                    val remaining = duration - elapsed
                    val position = start + (end - start) * smooth(value)
                    val bar = if (close) front * smooth(remaining / minOf(duration, 260))
                        else smooth(elapsed / 240f)
                    val content = if (close) reveal * (1f - smooth(elapsed / minOf(duration, 340)))
                        else smooth((elapsed - 120f) / 340f)
                    layer.move(position, bar, content)
                }
            } else if (motion) {
                val start = layer.progress
                val front = layer.front
                val reveal = layer.reveal
                Animatable(0f).animateTo(1f, spring(dampingRatio = .82f, stiffness = Spring.StiffnessMedium)) {
                    layer.move(start + (1f - start) * value, front + (1f - front) * value,
                        reveal + (1f - reveal) * value)
                }
            }
            layer.move(end)
            if (close) {
                if (motion) withFrameNanos { }
                session?.let { page ->
                    if (!manager.isDestroyed) manager.beginTransaction().remove(page).commitNowAllowingStateLoss()
                }
                nav.layer = null
            }
        }
    }

    val mounted = session != null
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
        SideEffect { layer.travelPx = distance }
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
                val delta = -dy / distance
                val next = (layer.progress + delta).coerceIn(0f, 1f)
                if (next == 0f || next == 1f) layer.move(next)
                else layer.move(next, layer.front + minOf(next, .62f) / .62f -
                    minOf(layer.progress, .62f) / .62f, layer.reveal + delta)
            }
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
            val rim = remember(density) {
                GenericShape { size, _ ->
                    asAndroidPath().apply {
                        waveRim(size.width, density.density)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                }
            }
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
            Box(Modifier.fillMaxWidth().height(PanelHandleHeight)
                .graphicsLayer { translationY = layer.offsetPx }
                .draggable(drag, Orientation.Vertical, enabled = !closing,
                    onDragStarted = { job?.cancel() },
                    onDragStopped = { velocity -> settle(velocity > with(density) { 650.dp.toPx() } || layer.progress < .79f) })
                .clickable(interactionSource = null, indication = null,
                    onClickLabel = stringResource(R.string.close)) { settle(true) })
        }
    }
}
