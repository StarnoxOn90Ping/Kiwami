package nox.kiwami.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import nox.kiwami.ui.theme.Kiwami

@Composable
fun KiwamiSkeleton(phase: State<Float>?, modifier: Modifier) {
    val colors = Kiwami.colors
    Box(
        modifier.clip(Kiwami.shapes.tile)
            .background(colors.card)
            .kiwamiShimmer(phase, colors.onSurface)
    )
}

@Composable
fun KiwamiLoading(
    label: String,
    motion: KiwamiMotion,
    modifier: Modifier = Modifier,
    rows: Int = 3
) {
    val phase = rememberShimmerPhase(motion)
    val spacing = Kiwami.spacing
    Column(
        modifier = modifier.fillMaxWidth().semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        }.padding(spacing.large),
        verticalArrangement = Arrangement.spacedBy(spacing.large)
    ) {
        repeat(rows.coerceIn(1, 8)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.medium)
            ) {
                KiwamiSkeleton(phase, Modifier.size(40.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                    KiwamiSkeleton(phase, Modifier.fillMaxWidth(0.68f).height(16.dp))
                    KiwamiSkeleton(phase, Modifier.fillMaxWidth(0.9f).height(12.dp))
                }
            }
        }
    }
}

@Composable
fun KiwamiEmpty(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(Kiwami.spacing.extraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Kiwami.spacing.medium)
    ) {
        Text(
            title,
            color = Kiwami.colors.onSurface,
            style = Kiwami.typography.sectionTitle,
            textAlign = TextAlign.Center
        )
        Text(
            message,
            color = Kiwami.colors.onSurfaceVariant,
            style = Kiwami.typography.body,
            textAlign = TextAlign.Center
        )
        action()
    }
}

@Composable
fun KiwamiError(
    title: String,
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    KiwamiEmpty(title, message, modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        KiwamiButton(retryLabel, onRetry)
    }
}
