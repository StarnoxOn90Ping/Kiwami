package nox.kiwami.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nox.kiwami.R
import nox.kiwami.ui.theme.Kiwami
import java.util.Locale

private fun compact(n: Int?): String = when {
    n == null -> "~"
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0).replace(".0M", "M")
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0).replace(".0K", "K")
    else -> n.toString()
}

private fun duration(minutes: Int?): String = when {
    minutes == null || minutes <= 0 -> "~"
    minutes >= 60 -> "${minutes / 60}h" + (if (minutes % 60 > 0) " ${minutes % 60}m" else "")
    else -> "${minutes}m"
}

private fun remaining(seconds: Long): String {
    val d = seconds / 86400
    val h = seconds % 86400 / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m ${s}s"
    }
}

@Composable
internal fun MediaStats(media: Media) {
    val colors = Kiwami.colors
    val data = buildList {
        add(R.string.stats_score to (media.meanScore?.let { (it / 10.0).toString() } ?: "~"))
        add(R.string.popularity to compact(media.popularity))
        add(R.string.favourites to compact(media.favourites))
        media.anime?.let { add(R.string.stats_duration to duration(it.episodeDuration)) }
    }
    Column(Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(16.dp)).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) {
            data.forEach { (label, value) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, color = colors.onSurface, fontFamily = cardBold, fontSize = 17.sp, maxLines = 1)
                    Text(stringResource(label), color = colors.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
        val episode = media.anime?.nextAiringEpisode
        val time = media.anime?.nextAiringEpisodeTime
        if (episode != null && time != null) {
            var left by remember(time) { mutableLongStateOf(time - System.currentTimeMillis() / 1000) }
            LaunchedEffect(time) {
                while (left > 0) {
                    delay(1000)
                    left = time - System.currentTimeMillis() / 1000
                }
            }
            if (left > 0) Text(stringResource(R.string.stats_airing_in, episode + 1, remaining(left)),
                Modifier.padding(top = 8.dp), color = colors.primary, fontFamily = cardSemi)
        }
    }
}
