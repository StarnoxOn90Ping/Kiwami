package nox.kiwami.home

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.media.DetailSession
import nox.kiwami.media.DETAIL_SESSION
import nox.kiwami.media.user.LibrarySession
import nox.kiwami.util.getSerialized
import nox.kiwami.util.renderTrace
import kotlinx.coroutines.flow.first
import android.content.Intent
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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

internal val LocalHomeLayer = staticCompositionLocalOf<HomeLayer?> { null }

internal class HomeLayer(val destination: Intent, restored: Boolean = false) {
    val library = destination.component?.className == ListActivity::class.java.name
    var progress by mutableFloatStateOf(if (restored) 1f else 0f)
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
    var session by remember(layer) { mutableStateOf(manager.findFragmentByTag(tag)) }
    LaunchedEffect(layer) {
        if (session != null) return@LaunchedEffect
        do {
            snapshotFlow { layer.progress }.first { it >= 1f }
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            withFrameNanos { }
            if (nav.layer !== layer) return@LaunchedEffect
        } while (manager.isStateSaved || layer.progress < 1f)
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
    var closing by remember { mutableStateOf(false) }
    val ease = remember { CubicBezierEasing(.22f, .8f, .18f, 1f) }

    fun settle(close: Boolean, first: Boolean = false) {
        if (closing) return
        closing = close
        job?.cancel()
        job = scope.launch {
            val end = if (close) 0f else 1f
            if (motion) {
                Animatable(layer.progress).animateTo(end, when {
                    first -> tween(560, easing = ease)
                    close -> tween(350, easing = ease)
                    else -> spring(dampingRatio = .82f, stiffness = Spring.StiffnessMedium)
                }) { layer.progress = value.coerceIn(0f, 1f) }
            }
            layer.progress = end
            if (close) {
                session?.let { page ->
                    if (!manager.isDestroyed) manager.beginTransaction().remove(page).commitNowAllowingStateLoss()
                }
                nav.layer = null
            }
        }
    }

    DisposableEffect(layer) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = settle(true)
        }
        onBackPressedDispatcher.addCallback(this@HomePanel, callback)
        if (layer.progress < 1f) settle(false, first = true)
        onDispose {
            callback.remove()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        val density = LocalDensity.current
        val top = maxOf(maxHeight * .07f, with(density) { statusBarHeight.toDp() })
        val start = maxHeight - with(density) { navBarHeight.toDp() } - 89.dp
        val distance = with(density) { (start - top).toPx().coerceAtLeast(1f) }
        val header = with(density) { (top + 34.dp).roundToPx() }
        SideEffect { nav.travelPx = distance }
        if (layer.library) {
            DisposableEffect(libraryView, header) {
                val params = libraryView.layoutParams as android.widget.FrameLayout.LayoutParams
                params.topMargin = header
                libraryView.layoutParams = params
                onDispose { libraryView.translationY = 0f }
            }
        }
        val drag = rememberDraggableState { dy ->
            if (!closing) layer.progress = (layer.progress - dy / distance).coerceIn(0f, 1f)
        }
        Box(Modifier.fillMaxWidth().height(top).clickable(
            interactionSource = null, indication = null, onClickLabel = stringResource(R.string.close)
        ) { settle(true) })
        Box(Modifier.padding(top = top).fillMaxSize().graphicsLayer {
            translationY = distance * (1f - layer.progress)
            if (layer.library) libraryView.translationY = translationY
        }) {
            Box(Modifier.fillMaxSize().padding(top = 34.dp).background(Kiwami.colors.background)) {
                val detail = session as? DetailSession
                if (detail != null) {
                    CompositionLocalProvider(LocalHomeLayer provides layer) { detail.Render() }
                } else if (session == null) {
                    val media = remember(layer) { layer.destination.getSerialized<nox.kiwami.media.Media>("media") }
                    val title = media?.userPreferredName ?: stringResource(
                        if (layer.destination.getBooleanExtra("anime", true)) R.string.anime_list else R.string.manga_list)
                    androidx.compose.foundation.text.BasicText(title, Modifier.padding(20.dp),
                        style = androidx.compose.ui.text.TextStyle(color = Kiwami.colors.onSurface))
                    if (media != null) {
                        val rail = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                            android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        val bounds = if (rail) Modifier.align(Alignment.CenterEnd).width(92.dp).fillMaxHeight()
                        else Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp).graphicsLayer {
                            translationY = size.height * (1f - layer.progress * layer.progress)
                        }
                        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                            Box(bounds.background(Kiwami.colors.surface)) {
                                nox.kiwami.media.DetailsTabs(media.anime != null, media.format,
                                    nox.kiwami.settings.saving.PrefManager.getVal<Int>(
                                        nox.kiwami.settings.saving.PrefName.CommentsEnabled) != 2, 0) {
                                    layer.destination.putExtra("panelTab", it)
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(34.dp)
                .draggable(drag, Orientation.Vertical, enabled = !closing,
                    onDragStarted = { job?.cancel() },
                    onDragStopped = { velocity -> settle(velocity > with(density) { 650.dp.toPx() } || layer.progress < .79f) })
                .clickable(interactionSource = null, indication = null,
                    onClickLabel = stringResource(R.string.close)) { settle(true) })
        }
    }
}
