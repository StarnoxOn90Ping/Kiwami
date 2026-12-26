package nox.kiwami.media

import android.content.res.Configuration
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R
import nox.kiwami.ui.theme.Kiwami

@Composable
internal fun DetailsTabs(anime: Boolean, format: String?, comments: Boolean, selected: Int, select: (Int) -> Unit) {
    val rail = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val tabs = buildList {
        add(R.drawable.ic_round_info_24 to R.string.info)
        add(when {
            anime -> R.drawable.ic_round_movie_filter_24 to R.string.watch
            format in listOf("NOVEL", "LOCAL_NOVEL", "LIGHT_NOVEL") -> R.drawable.ic_round_book_24 to R.string.read
            else -> R.drawable.ic_round_import_contacts_24 to R.string.read
        })
        if (comments) add(R.drawable.ic_round_comment_24 to R.string.comments)
    }
    val item: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        val (icon, title) = tabs[index]
        val label = stringResource(title)
        val active = selected == index
        Box(modifier.selectable(active, role = Role.Tab) { select(index) }, contentAlignment = Alignment.Center) {
            if (active) {
                val stripe = if (rail) Modifier.align(Alignment.CenterStart).size(3.dp, 32.dp)
                    else Modifier.align(Alignment.TopCenter).size(32.dp, 3.dp)
                Spacer(stripe.background(Kiwami.colors.primary, CircleShape))
            }
            Crossfade(active, label = "Detail tab") { showLabel ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (showLabel) Text(label, color = Kiwami.colors.primary, fontFamily = cardBold,
                        fontSize = 12.sp, maxLines = 1)
                    else Icon(painterResource(icon), label, Modifier.size(24.dp), tint = Kiwami.colors.onSurfaceVariant)
                }
            }
        }
    }
    if (rail) Column(Modifier.fillMaxSize().background(Kiwami.colors.surface).selectableGroup()) {
        tabs.indices.forEach { item(it, Modifier.weight(1f).fillMaxWidth()) }
    } else Row(Modifier.fillMaxSize().selectableGroup()) {
        tabs.indices.forEach { item(it, Modifier.weight(1f).fillMaxHeight()) }
    }
}
