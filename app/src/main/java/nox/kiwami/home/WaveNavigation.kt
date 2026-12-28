package nox.kiwami.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import com.google.android.material.color.MaterialColors
import nox.kiwami.R
import kotlin.math.sin
import kotlin.math.min
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import nox.kiwami.media.cardSemi
import nox.kiwami.navBarHeight
import nox.kiwami.ui.theme.Kiwami

class WaveNavigation {
    internal var layer by mutableStateOf<HomeLayer?>(null)
    var current by mutableIntStateOf(1)
        private set
    var offline by mutableStateOf(false)
        private set
    var recovered by mutableStateOf(false)
        private set
    var retryEnabled by mutableStateOf(true)
    var retry: (() -> Unit)? = null
    var onTabSelected: ((Int) -> Unit)? = null
    var height = 0
    var atEnd by mutableStateOf(false)
    var pulse by mutableIntStateOf(0)
        private set

    fun initialize(index: Int, disconnected: Boolean) {
        current = index.coerceIn(0, 2)
        setConnection(disconnected)
    }

    fun selectTabAt(index: Int) {
        if (index !in 0..2 || offline) return
        val changed = current != index
        current = index
        pulse++
        if (changed) onTabSelected?.invoke(index)
    }

    fun setConnection(disconnected: Boolean) {
        offline = disconnected
        recovered = false
        retryEnabled = true
    }

    fun showRecovery() {
        recovered = true
        retryEnabled = false
    }
}

internal fun Path.waveRim(width: Float, density: Float): Float {
    val radius = min(44f * density, width * .11f)
    rewind()
    moveTo(0f, radius)
    quadTo(0f, 0f, radius, 0f)
    lineTo(width - radius, 0f)
    quadTo(width, 0f, width, radius)
    return radius
}

private class WavePainter(context: Context, private val rtl: Boolean) {
    private var width = 0
    private var height = 0
    private val density = context.resources.displayMetrics.density
    private val accent = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, 0)
    private val surface = MaterialColors.getColor(context, android.R.attr.colorBackground, 0)
    private val ink = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, 0)
    private val muted = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0)
    private val base = ColorUtils.blendARGB(surface, ink, 0.085f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val contrast = if (ColorUtils.calculateLuminance(surface) < ColorUtils.calculateLuminance(ink)) surface else ink
    private val rear = ColorUtils.blendARGB(base, accent, 0.15f)
    private val haloRadius = 36f * density
    private val halo = RadialGradient(0f, 0f, haloRadius,
        ColorUtils.setAlphaComponent(accent, 46), ColorUtils.setAlphaComponent(accent, 0),
        Shader.TileMode.CLAMP)
    private val rim = Path()
    private val rimMeasure = PathMeasure()
    private val progressPath = Path()
    var progress = 0f
    private var frontShade: Shader? = null
    private var rearShade: Shader? = null
    private val front = Path()
    private val back = Path()
    private val rearRim = Path()
    private val weights = FloatArray(3)
    private var lift = 0f
    private val shapes = listOf(
        "M3 9Q3 7 5 7H19Q21 7 21 9V18Q21 20 19 20H5Q3 20 3 18Z",
        "M3 11Q3 10 4 9L11 3Q12 2 13 3L20 9Q21 10 21 11V20Q21 21 20 21H15V15H9V21H4Q3 21 3 20Z",
        "M5 6Q5 4 7 4H19V20H7Q5 20 5 18Z"
    ).map { requireNotNull(PathParser.createPathFromPathData(it)) }
    private val settingsIcons = listOf(R.drawable.ic_settings_anime, R.drawable.ic_settings_manga).map {
        requireNotNull(context.getDrawable(it)).mutate().apply { setBounds(0, 0, 96, 96) }
    }
    private val glint = LinearGradient(-7f, 0f, 7f, 5f,
        intArrayOf(ColorUtils.setAlphaComponent(ink, 0), ColorUtils.blendARGB(ink, surface, 0.05f),
            ColorUtils.setAlphaComponent(ink, 0)), null, Shader.TileMode.CLAMP)
    private val matrix = Matrix()

    private val paddingTop = (15f * density).toInt()
    var current = 1
    var position = 1f
    var expanded = 0f
    var shine = 1f
    var glow = 0f
    private val initial = FloatArray(3)
    private var previous = 0f
    private var start = 1f

    fun prepare(index: Int) {
        current = index
        start = position
        previous = expanded
        weights.copyInto(initial)
    }

    fun update(offline: Boolean, ms: Float) {
        val target = if (offline) 1f else current.toFloat()
        val open = if (offline) 1f else 0f
        val t = (ms / 490f).coerceIn(0f, 1f)
        val eased = t * t * t * (10f + t * (-15f + 6f * t))
        position = start + (target - start) * eased
        for (i in weights.indices) {
            val end = if (i == current) 1f else 0f
            weights[i] = initial[i] + (end - initial[i]) * eased
        }
        lift = sin(t * Math.PI).toFloat()
        expanded = previous + (open - previous) * eased
        shine = ((ms - 295f) / 600f).coerceIn(0f, 1f)
    }

    private fun resize(w: Int, h: Int) {
        width = w
        height = h
        val radius = rim.waveRim(w.toFloat(), density)
        val right = w.toFloat()
        val top = paddingTop.toFloat()
        rearRim.set(rim)
        rim.offset(0f, top)
        rimMeasure.setPath(rim, false)
        front.set(rim)
        front.lineTo(right, h.toFloat())
        front.lineTo(0f, h.toFloat())
        front.close()
        rearShade = LinearGradient(0f, 0f, 0f, top + radius,
            ColorUtils.blendARGB(rear, ink, 0.08f), base, Shader.TileMode.CLAMP)
        frontShade = LinearGradient(0f, top, 0f, h.toFloat(),
            base, ColorUtils.blendARGB(base, surface, 0.55f), Shader.TileMode.CLAMP)
    }
    private fun drawProgress(canvas: Canvas) {
        if (progress <= 0f) return
        progressPath.rewind()
        rimMeasure.getSegment(0f, rimMeasure.length * progress, progressPath, true)
        val opacity = 1f - expanded * 0.78f
        for (i in 3 downTo 0) {
            paint.strokeWidth = (1.8f + i * 2.4f) * density
            val alpha = if (i == 0) 255 else 30 / i
            paint.color = ColorUtils.setAlphaComponent(accent, (alpha * opacity).toInt())
            canvas.drawPath(progressPath, paint)
        }
    }
    private fun slot(index: Float): Float {
        val logical = if (rtl) 2f - index else index
        return width * (logical + 1.5f) / 5f
    }

    fun drawRear(canvas: Canvas, w: Int, h: Int, top: Float, bottom: Float, expanded: Float, artwork: Float) {
        if (width != w || height != h) resize(w, h)
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        canvas.save()
        canvas.translate(0f, top)
        if (artwork < 1f) {
            back.set(rearRim)
            back.lineTo(w.toFloat(), bottom - top)
            back.lineTo(0f, bottom - top)
            back.close()
            paint.shader = rearShade
            paint.alpha = ((1f - artwork) * 255f).toInt()
            canvas.drawPath(back, paint)
            paint.shader = null
        }
        val half = min(14f * density, width * 0.035f) * (1f + .8f * expanded)
        val mid = paddingTop / 2f + 9.5f * density * expanded
        val thickness = (1.5f + .5f * expanded) * density
        if (artwork > 0f) {
            for (step in 3 downTo 1) {
                val inset = step * .8f * density
                val radius = thickness + inset
                paint.color = ColorUtils.setAlphaComponent(contrast, (artwork * (4 - step) * 24).toInt())
                canvas.drawRoundRect(width / 2f - half - inset, mid - radius + density,
                    width / 2f + half + inset, mid + radius + density, radius, radius, paint)
            }
        }
        paint.color = accent
        canvas.drawRoundRect(width / 2f - half, mid - thickness,
            width / 2f + half, mid + thickness, density * 2f, density * 2f, paint)
        canvas.restore()
    }

    fun draw(canvas: Canvas, w: Int, h: Int, bottom: Float) {
        if (width != w || height != h) resize(w, h)
        val cx = slot(position)
        val cy = (paddingTop + height) / 2f
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = frontShade
        canvas.drawPath(front, paint)
        if (bottom > h) canvas.drawRect(0f, h - 1f, w.toFloat(), bottom, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = ColorUtils.setAlphaComponent(ink, 42)
        canvas.drawPath(rim, paint)
        drawProgress(canvas)
        paint.style = Paint.Style.FILL
        canvas.save()
        canvas.clipPath(front)
        canvas.translate(cx, cy)
        val spread = min(3.2f, width / (120f * density))
        canvas.scale(1f + expanded * (spread - 1.45f + 0.45f * glow), 1f)
        paint.alpha = (255f - expanded * (130f - glow * 130f)).toInt()
        paint.shader = halo
        canvas.drawRect(-haloRadius, -haloRadius, haloRadius, haloRadius, paint)
        paint.shader = null
        canvas.restore()
        val fold = (expanded * 2f).coerceIn(0f, 1f)
        val iconOpacity = 1f - fold
        if (iconOpacity == 0f) return
        for (i in 0..2) {
            val active = weights[i]
            val bounce = if (i == current) lift else 0f
            canvas.save()
            val x = slot(i.toFloat())
            val foldedX = x + (width / 2f - x) * fold * 0.75f
            canvas.translate(foldedX, cy - (2f * active + 2f * bounce) * density)
            val scale = density * (26f / 24f) * (1f + 0.07f * active + 0.09f * bounce)
            val size = scale * (1f - 0.45f * fold)
            canvas.scale(size, size)
            canvas.translate(-12f, -12f)
            val shape = shapes[i]
            paint.style = Paint.Style.FILL
            paint.color = ColorUtils.setAlphaComponent(accent, (255 * active * iconOpacity).toInt())
            canvas.drawPath(shape, paint)
            if (i == current && shine > 0f && shine < 1f) {
                matrix.setTranslate(shine * 58f - 17f, 0f)
                glint.setLocalMatrix(matrix)
                paint.shader = glint
                canvas.drawPath(shape, paint)
                paint.shader = null
            }
            val tint = ColorUtils.blendARGB(muted, accent, active)
            val opacity = (255 * iconOpacity).toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.8f
            if (i == 1) {
                paint.color = ColorUtils.setAlphaComponent(tint, opacity)
                canvas.drawPath(shape, paint)
            } else {
                val icon = settingsIcons[i / 2]
                icon.setTint(tint)
                icon.alpha = opacity
                canvas.save()
                canvas.scale(0.25f, 0.25f)
                icon.draw(canvas)
                canvas.restore()
                if (i == 2 && active > 0f) {
                    paint.color = ColorUtils.setAlphaComponent(base, (opacity * active).toInt())
                    canvas.drawLine(9f, 8f, 15f, 8f, paint)
                    canvas.drawLine(7f, 16f, 18f, 16f, paint)
                }
            }
            canvas.restore()
        }
    }
}

@Composable
private fun RearSurface(nav: WaveNavigation, painter: WavePainter) {
    ComposeCanvas(Modifier.fillMaxSize()) {
        val layer = nav.layer
        val progress = layer?.progress ?: 0f
        val bar = 89.dp.roundToPx()
        val top = size.height - navBarHeight - bar - (layer?.travelPx ?: 0f) * progress
        val t = if (layer?.library == false) ((progress - .12f) / .40f).coerceIn(0f, 1f) else 0f
        painter.drawRear(drawContext.canvas.nativeCanvas, size.width.toInt(), bar, top, size.height,
            progress, t * t * (3f - 2f * t))
    }
}

@Composable
internal fun MainNavigation(nav: WaveNavigation, buttons: HomeSideButtons, destination: @Composable () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = Kiwami.colors
    val offline = nav.offline
    val current = nav.current
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value == Lifecycle.State.RESUMED
    val painter = remember(context, density, rtl, colors) {
        WavePainter(context, rtl).apply { prepare(current); update(offline, 900f) }
    }
    var tick by remember { mutableFloatStateOf(900f) }
    val motion = resumed && ValueAnimator.areAnimatorsEnabled()
    val glow = remember { Animatable(0f) }
    LaunchedEffect(painter, nav.pulse, offline, motion) {
        painter.prepare(current)
        if (motion) {
            val duration = if (offline) 490 else 895
            animate(0f, duration.toFloat(), animationSpec = tween(duration, easing = LinearEasing)) { t, _ ->
                painter.update(offline, t)
                tick = t
            }
        } else {
            painter.update(offline, 900f)
            tick = 900f
        }
    }
    LaunchedEffect(offline, motion) {
        glow.snapTo(0f)
        if (offline && motion) glow.animateTo(1f, infiniteRepeatable(tween(1450), RepeatMode.Reverse))
    }
    val fraction = animateFloatAsState(buttons.percent.coerceIn(0, 100) / 100f,
        if (motion && buttons.percent >= 0) tween(340) else snap(), label = "Download progress")
    val inset = with(density) { navBarHeight.toDp() }
    val fade = remember(colors, density) {
        Brush.verticalGradient(List(16) {
            val t = it / 15f
            colors.background.copy(alpha = t * t * (3f - 2f * t))
        }, endY = with(density) { 90.dp.toPx() })
    }
    SideEffect { nav.height = with(density) { 89.dp.roundToPx() } }
    val elevation = animateFloatAsState(if (nav.atEnd) 0f else 4f, label = "Bar elevation")
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().height(180.dp + inset).graphicsLayer {
            alpha = 1f - (nav.layer?.progress ?: 0f)
        }.background(fade))
        val media = nav.layer?.library == false
        if (!media) RearSurface(nav, painter)
        destination()
        if (media) RearSurface(nav, painter)
        Box(Modifier.fillMaxWidth().height(89.dp + inset).graphicsLayer {
            translationY = (nav.layer?.front ?: 0f) * size.height
        }) {
            Box(Modifier.fillMaxSize()
                .graphicsLayer { shadowElevation = elevation.value }
                .pointerInput(offline, rtl) {
                    if (!offline) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                if (kotlin.math.abs(drag) > 30.dp.toPx()) {
                                    nav.selectTabAt(nav.current + if ((drag < 0f) != rtl) 1 else -1)
                                }
                            }
                        ) { change, dx -> change.consume(); drag += dx }
                    }
                }) {
                ComposeCanvas(Modifier.matchParentSize()) {
                    tick
                    painter.glow = glow.value
                    painter.progress = fraction.value
                    painter.draw(drawContext.canvas.nativeCanvas, size.width.toInt(), 89.dp.roundToPx(), size.height)
                }
                Row(Modifier.fillMaxSize().padding(top = 15.dp, bottom = inset), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = buttons::openCalendar),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_nav_calendar), stringResource(R.string.release_calendar),
                            Modifier.size(26.dp), tint = colors.onSurfaceVariant)
                    }
                    if (offline) {
                        val online = nav.recovered
                        val scale = remember { Animatable(1f) }
                        LaunchedEffect(online) {
                            if (online && motion) {
                                scale.animateTo(1.07f, tween(180))
                                scale.animateTo(1f, tween(240))
                            }
                        }
                        Row(Modifier.weight(3f).fillMaxHeight().graphicsLayer {
                            tick
                            alpha = (painter.expanded * 2f - 1f).coerceIn(0f, 1f)
                            scaleX = scale.value
                            scaleY = scale.value
                        }.semantics { liveRegion = LiveRegionMode.Polite }
                            .clickable(enabled = nav.retryEnabled, onClickLabel = stringResource(R.string.wave_retry)) {
                                nav.retry?.invoke()
                            }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(if (online) R.drawable.ic_source_check_24 else R.drawable.ic_wifi_off_24),
                                null, Modifier.size(20.dp), colors.primary)
                            Text(stringResource(if (online) R.string.wave_online else R.string.offline_title),
                                Modifier.padding(start = 8.dp), color = colors.primary, fontFamily = cardSemi,
                                fontSize = 15.sp, maxLines = 1)
                        }
                    } else {
                        listOf(R.string.anime, R.string.home, R.string.manga).forEachIndexed { index, id ->
                            val label = stringResource(id)
                            Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = label }
                                .selectable(index == current, role = Role.Tab) { nav.selectTabAt(index) })
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = buttons::onDownloadsClick),
                        contentAlignment = Alignment.Center) {
                        DownloadArrow(buttons, motion)
                    }
                }
            }
        }
    }
    buttons.Prompt()
}

@Composable
private fun DownloadArrow(buttons: HomeSideButtons, motion: Boolean) {
    val colors = Kiwami.colors
    val sweep = remember { Animatable(-10f) }
    LaunchedEffect(buttons.downloading, motion) {
        sweep.snapTo(-10f)
        if (buttons.downloading && motion) {
            sweep.animateTo(24f, infiniteRepeatable(tween(1100, easing = LinearEasing)))
        }
    }
    val alpha = if (buttons.unlocked) 1f else .4f
    val label = stringResource(R.string.downloads)
    if (!buttons.downloading) {
        Icon(painterResource(R.drawable.ic_nav_download), label, Modifier.size(26.dp),
            colors.onSurfaceVariant.copy(alpha = alpha))
    } else {
        val arrow = remember(colors) { ArrowPainter(colors.primary.toArgb(), colors.onSurface.toArgb()) }
        ComposeCanvas(Modifier.size(26.dp).graphicsLayer { this.alpha = alpha }
            .semantics { contentDescription = label }) {
            arrow.draw(drawContext.canvas.nativeCanvas, size.width, sweep.value)
        }
    }
}

private class ArrowPainter(private val accent: Int, private val ink: Int) {
    private val highlight = LinearGradient(0f, 0f, 0f, 10f,
        intArrayOf(accent, ColorUtils.blendARGB(accent, ink, 0.85f), accent),
        null, Shader.TileMode.CLAMP)
    private val shift = Matrix()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = accent
    }
    private val arrow = Path().apply {
        moveTo(12f, 4f)
        lineTo(12f, 20f)
        moveTo(5f, 13f)
        lineTo(12f, 20f)
        lineTo(19f, 13f)
    }

    fun draw(canvas: Canvas, width: Float, y: Float) {
        shift.setTranslate(0f, y)
        highlight.setLocalMatrix(shift)
        stroke.shader = highlight
        canvas.save()
        canvas.scale(width / 24f, width / 24f)
        canvas.drawPath(arrow, stroke)
        canvas.restore()
    }
}
