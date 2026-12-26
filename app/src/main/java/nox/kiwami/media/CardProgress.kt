package nox.kiwami.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.util.EpisodeNumbers

@Composable
internal fun CardProgress(n: EpisodeNumbers, style: Int) {
    val ink = Kiwami.colors.onSurface
    val muted = ink.copy(alpha = .58f)
    val accent = Kiwami.colors.secondary
    val watched = n.watched?.toString() ?: "~"
    val total = n.total?.toString() ?: "?"
    val aired = n.aired?.let { stringResource(R.string.numbers_aired_count, it.toString()) }
    when (style) {
        1, 3 -> {
            val count = n.total ?: ((n.aired ?: n.watched ?: 0) + 3)
            val segments = style == 3 && count in 1..30
            ProgressTrack(n, if (segments) count else 0)
            val rest = if (segments) " " + stringResource(R.string.numbers_of_total, total)
                else " / " + (aired ?: total)
            val left = buildAnnotatedString {
                withStyle(SpanStyle(color = ink, fontWeight = FontWeight.Bold)) { append(watched) }
                append(rest)
            }
            val caption = TextStyle(color = muted, fontSize = 10.5.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false))
            val right = if (segments) aired else if (aired != null) stringResource(R.string.numbers_total_count, total) else null
            Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
                Text(left, Modifier.weight(1f), style = caption, maxLines = 1)
                if (right != null) Text(right, style = caption, maxLines = 1)
            }
        }
        2 -> Row(Modifier.fillMaxWidth().padding(top = 5.dp), Arrangement.spacedBy(5.dp)) {
            val labels = listOfNotNull(
                (if (n.isManga) R.string.numbers_read else R.string.numbers_seen) to watched,
                n.aired?.let { R.string.numbers_aired_label to it.toString() },
                R.string.numbers_total_label to total
            )
            labels.forEachIndexed { i, (label, value) ->
                val tint = if (i == 0) accent else ink
                Column(Modifier.weight(1f).background(tint.copy(alpha = if (i == 0) .18f else .08f),
                    RoundedCornerShape(9.dp)).padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(label), color = muted, fontSize = 8.5.sp, maxLines = 1)
                    Text(value, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        4 -> {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (n.isManga) R.string.numbers_chapter else R.string.numbers_episode, watched),
                    color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                val tail = if (n.total == null && aired != null) stringResource(R.string.numbers_ongoing)
                    else stringResource(R.string.numbers_of_total, total)
                Text(" $tail", color = muted, fontSize = 11.sp, maxLines = 1)
            }
            Row(Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(aired.orEmpty(), Modifier.weight(1f), color = muted, fontSize = 10.5.sp, maxLines = 1)
                val reach = n.aired ?: n.total
                if (reach != null && n.watched != null) {
                    val gap = reach - n.watched
                    val label = if (gap > 0) stringResource(if (aired != null) R.string.numbers_behind else R.string.numbers_left, gap)
                        else stringResource(if (aired != null) R.string.numbers_caught_up else R.string.numbers_done)
                    val tint = if (gap > 0) accent else Kiwami.colors.tertiary
                    Text(label, Modifier.background(tint.copy(alpha = .16f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp), color = tint, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        else -> Row {
            Text(watched, color = accent, fontSize = with(LocalDensity.current) { 14.dp.toSp() })
            Text(" | " + (n.aired?.let { "$it | " } ?: "") + (n.total ?: "~"), color = muted, fontSize = with(LocalDensity.current) { 14.dp.toSp() })
        }
    }
}

@Composable
private fun ProgressTrack(n: EpisodeNumbers, count: Int) {
    val ink = Kiwami.colors.onSurface
    val accent = Kiwami.colors.secondary
    Canvas(Modifier.fillMaxWidth().padding(top = 5.dp).height(if (count == 0) 5.dp else 7.dp)) {
        val watched = (n.watched ?: 0).coerceAtLeast(0)
        val aired = (n.aired ?: 0).coerceAtLeast(0)
        val reach = maxOf(watched, aired)
        val radius = CornerRadius(if (count == 0) size.height / 2 else 2.dp.toPx().toInt().toFloat())
        if (count > 0) {
            val gap = 2.dp.toPx().toInt().toFloat()
            val w = ((size.width - gap * (count - 1)) / count).coerceAtLeast(0f)
            val stroke = Stroke(1.dp.toPx().toInt().coerceAtLeast(1).toFloat())
            repeat(count) { i ->
                val start = Offset(i * (w + gap), 0f)
                val cell = Size(w, size.height)
                if (i < reach) {
                    drawRoundRect(if (i < watched) accent else ink.copy(alpha = .3f), start, cell, radius)
                } else {
                    val fade = if (n.total == null) (.9f - (i - reach) * .28f).coerceAtLeast(.1f) else 1f
                    val inset = stroke.width / 2
                    drawRoundRect(ink.copy(alpha = .3f * fade), start + Offset(inset, inset),
                        Size((w - stroke.width).coerceAtLeast(0f), size.height - stroke.width), radius, style = stroke)
                }
            }
        } else {
            val base = maxOf(reach, 1).toFloat()
            val span = n.total?.let { maxOf(it.toFloat(), base) } ?: (base + maxOf(3f, base / 4))
            val edge = if (n.total == null) size.width * base / span else size.width
            drawRoundRect(ink.copy(alpha = .1f), size = Size(edge, size.height), cornerRadius = radius)
            val dash = 4.dp.toPx()
            var x = edge + dash
            while (x < size.width) {
                drawRect(ink.copy(alpha = .18f * (size.width - x) / (size.width - edge)),
                    Offset(x, 0f), Size(minOf(dash, size.width - x), size.height))
                x += dash * 2
            }
            drawRoundRect(ink.copy(alpha = .28f), size = Size(size.width * aired / span, size.height), cornerRadius = radius)
            drawRoundRect(accent, size = Size(size.width * watched / span, size.height), cornerRadius = radius)
        }
    }
}
