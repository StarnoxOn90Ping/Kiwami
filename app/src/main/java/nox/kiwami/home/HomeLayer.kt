package nox.kiwami.home

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.bottomBarOrNull
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.media.user.ListActivity
import nox.kiwami.navBarHeight
import nox.kiwami.statusBarHeight
import nox.kiwami.ui.theme.Kiwami

internal class HomeArt {
    var coordinates: LayoutCoordinates? = null

    fun capture(image: Bitmap?): LayerArt? {
        val bounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow() ?: return null
        if (image == null || image.isRecycled || bounds.isEmpty) return null
        return LayerArt(image, bounds)
    }
}

internal class LayerArt(val bitmap: Bitmap, val bounds: Rect)

internal class HomeLayer(val art: LayerArt?) {
    var progress by mutableFloatStateOf(0f)
}

class HomeDetailsActivity : MediaDetailsActivity()

internal fun openHomeLayer(host: FragmentActivity, intent: Intent, art: LayerArt? = null, prepare: () -> Unit = {}) {
    if (host.lifecycle.currentState != Lifecycle.State.RESUMED || host.isFinishing) return
    val library = intent.component?.className == ListActivity::class.java.name
    val target = if (library) HomeLibraryActivity::class.java else HomeDetailsActivity::class.java
    val nav = bottomBarOrNull
    if (host !is HomeLibraryActivity) {
        if (nav?.layer != null) return
        nav?.layer = HomeLayer(art)
    } else {
        if (host.child != null) return
        host.child = HomeLayer(art)
    }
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
internal fun FragmentActivity.HomePanel(content: @Composable () -> Unit) {
    if (this !is HomeDetailsActivity && this !is HomeLibraryActivity) {
        content()
        return
    }
    val nav = bottomBarOrNull
    val parent = remember { nav?.library?.get() }
    val nested = this is HomeDetailsActivity && parent != null
    val layer = remember { (if (nested) parent?.child else nav?.layer) ?: HomeLayer(null) }
    val colors = Kiwami.colors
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
        if (this@HomePanel is HomeLibraryActivity) nav?.library = java.lang.ref.WeakReference(this@HomePanel)
        if (layer.progress < 1f) settle(false, first = true)
        onDispose {
            callback.remove()
            if (!isChangingConfigurations) {
                if (nav?.layer === layer) nav?.layer = null
                if (parent?.child === layer) parent?.child = null
            }
            if (nav?.library?.get() === this@HomePanel) nav?.library = null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val top = maxOf(maxHeight * .07f, with(density) { statusBarHeight.toDp() })
        val start = maxHeight - with(density) { navBarHeight.toDp() } - 89.dp
        val distance = with(density) { (start - top).toPx().coerceAtLeast(1f) }
        val radius = minOf(44.dp, maxWidth * .11f)
        val drag = rememberDraggableState { dy ->
            if (!closing) layer.progress = (layer.progress - dy / distance).coerceIn(0f, 1f)
        }
        Box(Modifier.matchParentSize().graphicsLayer { alpha = .48f * layer.progress }
            .background(colors.background).clickable { settle(true) })
        Box(Modifier.padding(top = top).fillMaxSize().graphicsLayer {
            translationY = distance * (1f - layer.progress)
            shape = RoundedCornerShape(topStart = radius * (1f - .4f * layer.progress),
                topEnd = radius * (1f - .4f * layer.progress))
            clip = true
        }.background(colors.surface)) {
            Box(Modifier.fillMaxSize().padding(top = 32.dp).graphicsLayer {
                translationY = (1f - layer.progress) * 76.dp.toPx()
            }) { content() }
            Box(Modifier.fillMaxWidth().height(34.dp)
                .draggable(drag, Orientation.Vertical, enabled = !closing,
                    onDragStarted = { job?.cancel() },
                    onDragStopped = { velocity -> settle(velocity > with(density) { 650.dp.toPx() } || layer.progress < .79f) })
                .clickable(onClickLabel = stringResource(R.string.close)) { settle(true) },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(28.dp, 3.dp).graphicsLayer {
                    scaleX = 1f + layer.progress * .8f
                    scaleY = 1f + layer.progress * .33f
                    translationY = -9.5.dp.toPx() * (1f - layer.progress)
                }.background(colors.primary, CircleShape))
            }
        }
        val art = layer.art
        val transitioning by remember { derivedStateOf { layer.progress < 1f } }
        if (motion && transitioning && art != null && !art.bitmap.isRecycled) {
            val bounds = art.bounds
            val targetY = with(density) { (top + 32.dp).toPx() }
            Image(remember(art) { art.bitmap.asImageBitmap() }, null,
                Modifier.fillMaxWidth().height(minOf(maxHeight * .42f, 350.dp)).graphicsLayer {
                    val p = layer.progress
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = bounds.left * (1f - p)
                    translationY = bounds.top + (targetY - bounds.top) * p
                    scaleX = p + (1f - p) * bounds.width / size.width
                    scaleY = p + (1f - p) * bounds.height / size.height
                    alpha = ((1f - p) * 6f).coerceIn(0f, 1f)
                }.clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
        }
    }
}
