package nox.kiwami.home

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import nox.kiwami.R
import nox.kiwami.bottomBarOrNull
import nox.kiwami.statusBarHeight
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.ui.theme.KiwamiTheme

private const val FROM_HOME = "nox.kiwami.home.layer"

internal class HomeLayer(val host: FragmentActivity, val launch: () -> Unit) {
    var launched = false
}

internal fun openHomeLayer(host: FragmentActivity, intent: Intent, prepare: () -> Unit = {}) {
    if (host.lifecycle.currentState != Lifecycle.State.RESUMED || host.isFinishing) return
    val nav = bottomBarOrNull
    if (nav?.layer != null) return
    intent.putExtra(FROM_HOME, true)
    if (nav == null || !ValueAnimator.areAnimatorsEnabled()) {
        prepare()
        host.startActivity(intent)
        return
    }
    nav.layer = HomeLayer(host) {
        if (!host.isFinishing && host.lifecycle.currentState == Lifecycle.State.RESUMED) {
            prepare()
            host.startActivity(intent, ActivityOptions.makeCustomAnimation(host,
                android.R.anim.fade_in, android.R.anim.fade_out).toBundle())
        } else nav.layer = null
    }
}

@Composable
internal fun HomeNavigationLayer(
    nav: WaveNavigation,
    inset: Dp,
    resumed: Boolean,
    front: @Composable (State<Float>) -> Unit
) {
    val request = nav.layer
    val lift = remember { Animatable(0f) }
    Box(if (request == null) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter) {
        if (request != null) {
            DisposableEffect(request) {
                val callback = object : OnBackPressedCallback(true) {
                    override fun handleOnBackPressed() {
                        nav.layer = null
                    }
                }
                request.host.onBackPressedDispatcher.addCallback(request.host, callback)
                onDispose { callback.remove() }
            }
            val colors = Kiwami.colors
            val distance = with(LocalDensity.current) { (68.dp + inset).toPx() }
            Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) {}
                .graphicsLayer { alpha = lift.value * .44f }.background(colors.background))
            Box(Modifier.matchParentSize().graphicsLayer {
                translationY = (size.height - distance) * (1f - lift.value)
            }.background(Brush.verticalGradient(listOf(colors.surface, colors.background)),
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))) {
                Box(Modifier.align(Alignment.TopCenter).graphicsLayer {
                    translationY = 3.dp.toPx() + lift.value * (statusBarHeight + 8.dp.toPx())
                }.size(36.dp, 3.dp).background(colors.primary, CircleShape))
            }
        }
        front(lift.asState())
    }
    LaunchedEffect(request, resumed) {
        when {
            request == null -> lift.snapTo(0f)
            !resumed -> if (!request.launched) nav.layer = null
            request.launched -> {
                lift.animateTo(0f, tween(290))
                nav.layer = null
            }
            else -> {
                lift.animateTo(1f, tween(320))
                request.launched = true
                request.launch()
            }
        }
    }
}

internal fun FragmentActivity.setHomeContent(content: View) {
    if (!intent.getBooleanExtra(FROM_HOME, false)) {
        setContentView(content)
        return
    }
    val host = FrameLayout(this)
    val height = (26 * resources.displayMetrics.density).toInt()
    host.addView(content, FrameLayout.LayoutParams(-1, -1).apply { topMargin = height })
    val grip = ComposeView(this)
    host.addView(grip, FrameLayout.LayoutParams(-1, height).apply {
        topMargin = if (content.fitsSystemWindows) 0 else statusBarHeight
    })
    setContentView(host)
    grip.setContent {
        KiwamiTheme {
            val close = stringResource(R.string.close)
            val colors = Kiwami.colors
            val dismiss = { onBackPressedDispatcher.onBackPressed() }
            Box(Modifier.fillMaxSize().clickable(onClickLabel = close, onClick = dismiss)
                .pointerInput(Unit) {
                    var drag = 0f
                    detectVerticalDragGestures(onDragStart = { drag = 0f },
                        onDragEnd = { if (drag > 40.dp.toPx()) dismiss() }
                    ) { change, dy ->
                        change.consume()
                        drag += dy
                    }
                }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 3.dp).background(colors.primary, CircleShape))
            }
        }
    }
}
