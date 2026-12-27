package nox.kiwami.home

import android.animation.ValueAnimator
import android.app.ActivityOptions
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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.bottomBarOrNull
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.media.user.ListActivity
import nox.kiwami.navBarHeight
import nox.kiwami.statusBarHeight

internal val LocalHomeLayer = staticCompositionLocalOf<HomeLayer?> { null }

internal class HomeLayer {
    var progress by mutableFloatStateOf(0f)
}

class HomeDetailsActivity : MediaDetailsActivity()

internal fun openHomeLayer(host: FragmentActivity, intent: Intent, prepare: () -> Unit = {}) {
    if (host.lifecycle.currentState != Lifecycle.State.RESUMED || host.isFinishing) return
    val library = intent.component?.className == ListActivity::class.java.name
    val target = if (library) HomeLibraryActivity::class.java else HomeDetailsActivity::class.java
    val nav = bottomBarOrNull
    if (nav?.layer != null) return
    nav?.layer = HomeLayer()
    prepare()
    host.startActivity(intent.setClass(host, target), ActivityOptions.makeCustomAnimation(host, 0, 0).toBundle())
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
internal fun FragmentActivity.HomePanel(list: android.view.View? = null, content: @Composable () -> Unit) {
    if (this !is HomeDetailsActivity && this !is HomeLibraryActivity) {
        content()
        return
    }
    val nav = bottomBarOrNull
    val layer = remember { nav?.layer ?: HomeLayer().also { nav?.layer = it } }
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
                finish()
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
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
            if (!isChangingConfigurations && nav?.layer === layer) nav?.layer = null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val top = maxOf(maxHeight * .07f, with(density) { statusBarHeight.toDp() })
        val start = maxHeight - with(density) { navBarHeight.toDp() } - 89.dp
        val distance = with(density) { (start - top).toPx().coerceAtLeast(1f) }
        val header = with(density) { (top + 34.dp).roundToPx() }
        SideEffect { nav?.travelPx = distance }
        if (list != null) {
            DisposableEffect(list, header) {
                val params = list.layoutParams as android.widget.FrameLayout.LayoutParams
                params.topMargin = header
                list.layoutParams = params
                onDispose { }
            }
            LaunchedEffect(list, distance) {
                snapshotFlow { layer.progress }.collect { fraction ->
                    list.translationY = distance * (1f - fraction)
                    list.visibility = android.view.View.VISIBLE
                }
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
        }) {
            if (list == null) Box(Modifier.fillMaxSize().padding(top = 34.dp)) {
                CompositionLocalProvider(LocalHomeLayer provides layer) { content() }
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
