package nox.kiwami.media

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.addons.download.DownloaderGate
import nox.kiwami.home.HomeImage
import nox.kiwami.home.rememberHomeBitmap
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.ui.theme.KiwamiTheme

internal class CatalogState {
    var revision by mutableIntStateOf(0)
    var top by mutableIntStateOf(0)
    var ready by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var refreshing by mutableStateOf(false)
    var selected by mutableIntStateOf(0)
    val observer = object : RecyclerView.AdapterDataObserver() {
        override fun onChanged() { revision++ }
        override fun onItemRangeChanged(positionStart: Int, itemCount: Int) { revision++ }
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) { revision++ }
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) { revision++ }
    }
}

open class CatalogHeader {
    var dialog by mutableStateOf("")
    var choices by mutableStateOf<List<SourcePicker.Item>>(emptyList())
    var recents = ""
    var onPickSource: (Int) -> Unit = {}
    var styles = listOf<Int>()
    var style: () -> Int = { 0 }
    var reversed: () -> Boolean = { false }
    var applyLayout: (Int, Boolean) -> Unit = { _, _ -> }
    var batch: (Int) -> Unit = {}
    var resetAction: () -> Unit = {}
    var metadata: ((Int) -> Unit)? = null
    var web: (() -> Unit)? = null
    var local = false
    var refreshAfterWeb: (() -> Unit)? = null
    fun picker(items: List<SourcePicker.Item>, key: String, onPick: (Int) -> Unit) {
        choices = items
        recents = key
        onPickSource = onPick
        dialog = "picker"
    }

    var busy by mutableStateOf(true)
    var name by mutableStateOf("")
    var status by mutableStateOf("")
    var options by mutableStateOf<List<String>>(emptyList())
    var hiddenScanlators by mutableStateOf<MutableList<String>>(mutableListOf())
    var languages by mutableStateOf<List<String>>(emptyList())
    var language by mutableIntStateOf(0)
    var dub by mutableStateOf<Boolean?>(null)
    var manual by mutableStateOf(false)
    var choose: (() -> Unit)? = null
    var search: (() -> Unit)? = null
    var configure by mutableStateOf<(() -> Unit)?>(null)
    var onLanguage: (Int) -> Unit = {}
    var onScan: (List<String>) -> Unit = {}
    var onDub: (Boolean) -> Unit = {}
    var onManual: () -> Unit = {}
    var onPage: (Int, Int, Int) -> Unit = { _, _, _ -> }
    var filter: () -> Unit = {}
    var reset: (() -> Unit)? = null
    var faq: () -> Unit = {}
    var youtube: (() -> Unit)? = null
    var resume by mutableStateOf<String?>(null)
    var resumeImage by mutableStateOf<String?>(null)
    var onResume: () -> Unit = {}
    var query by mutableStateOf<String?>(null)
    var onQuery: (String) -> Unit = {}
    var pages by mutableStateOf<List<String>>(emptyList())
    var activePage by mutableIntStateOf(0)
    var limit = 1
    var total by mutableIntStateOf(0)
    fun clearChips() { pages = emptyList() }
    fun updateChips(limit: Int, names: Array<String>, arr: Array<Int>, selected: Int = 0) {
        this.limit = limit
        pages = arr.indices.filter { it * limit in names.indices }.map { i ->
            names[i * limit] + " \u2013 " + names[minOf(names.lastIndex, (i + 1) * limit - 1)]
        }
        activePage = selected
    }
    fun updateManualProgress(show: Boolean) { manual = show }
    fun startLoading() { busy = true; resume = null }
    fun handleSourceNotFound(isEmpty: Boolean) { busy = false; if (isEmpty) total = 0 }
}

internal class CatalogActions(
    val close: () -> Unit,
    val all: () -> Unit,
    val info: () -> Unit,
    val download: () -> Unit,
    val delete: () -> Unit,
    val read: (() -> Unit)? = null,
    val unread: (() -> Unit)? = null
)

@OptIn(ExperimentalMaterial3Api::class)
internal fun DetailPage.mountCatalog(
    screen: CatalogState, title: Int, actions: CatalogActions,
    refresh: () -> Unit, header: () -> CatalogHeader, columns: () -> Int,
    count: () -> Int, key: (Int) -> String, entry: @Composable (Int, MediaAdaptor, Int) -> Unit
) {
    val host = requireActivity() as MediaDetailsActivity
    val cards = MediaAdaptor(0, null, host)
    content = {
        KiwamiTheme {
            val grid = rememberLazyGridState()
            val scope = rememberCoroutineScope()
            val colors = Kiwami.colors
            var handled by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(screen.top) }
            LaunchedEffect(screen.top) {
                if (screen.top != handled) grid.scrollToItem(0)
                handled = screen.top
            }
            Box(Modifier.fillMaxSize().background(colors.surface)) {
                if (screen.error != null) Text(screen.error.orEmpty(), Modifier.align(Alignment.Center))
                else if (!screen.ready) CircularProgressIndicator(Modifier.align(Alignment.Center))
                else {
                    val revision = screen.revision
                    val controls = header()
                    CatalogDialogs(controls)
                    val cols = columns().coerceAtLeast(1)
                    val size = count()
                    val compact by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
                    PullToRefreshBox(isRefreshing = screen.refreshing, onRefresh = refresh) {
                        LazyVerticalGrid(GridCells.Fixed(cols), state = grid,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 76.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item("source", span = { GridItemSpan(maxLineSpan) }) {
                                CatalogControls(controls, title, cards)
                            }
                            if (controls.busy && size == 0) item("loading", span = { GridItemSpan(maxLineSpan) }) {
                                LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.primary)
                            }
                            items(size, key = { i -> "$i-${key(i)}" }) { i ->
                                if (i < count()) entry(i, cards, revision)
                            }
                        }
                    }
                    if (screen.selected > 0) {
                        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.background)
                            .horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = actions.close) { Text("\u00d7  ${screen.selected}") }
                            TextButton(onClick = actions.all) { Text(stringResource(R.string.media_all)) }
                            TextButton(onClick = actions.info) { Text(stringResource(R.string.info)) }
                            actions.read?.let { TextButton(onClick = it) { Text(stringResource(
                                if (title == R.string.details_episodes) R.string.media_watched else R.string.read)) } }
                            actions.unread?.let { TextButton(onClick = it) { Text(stringResource(
                                if (title == R.string.details_episodes) R.string.media_unwatched else R.string.media_unread)) } }
                            if (DownloaderGate.isEnabled()) TextButton(onClick = actions.download) { Text(stringResource(R.string.media_download)) }
                            TextButton(onClick = actions.delete) { Text(stringResource(R.string.delete)) }
                        }
                    } else if (compact) {
                        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (!TrackerList.isActive() && controls.choose != null)
                                Button(onClick = { controls.choose?.invoke() }, modifier = Modifier.weight(1f, false)) {
                                    Text(controls.name, maxLines = 1)
                                }
                            FilledTonalButton(onClick = { scope.launch { grid.scrollToItem(0) } }) { Text("\u2191") }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogDialogs(h: CatalogHeader) {
    val colors = Kiwami.colors
    when (h.dialog) {
        "picker" -> {
            val key = "kiwami_recent_sources_${h.recents}"
            val recent = remember(key) { PrefManager.getCustomVal(key, "").split("\n").filter(String::isNotBlank) }
            val ordered = remember(h.choices, h.name) {
                val names = h.choices.map { it.name }
                val priority = listOf(h.name) + recent.filter { it in names && it != h.name }.take(3)
                h.choices.indices.sortedBy { i -> priority.indexOf(names[i]).takeIf { it >= 0 } ?: Int.MAX_VALUE }
            }
            var term by remember { mutableStateOf("") }
            val feedback = LocalHapticFeedback.current
            ModalBottomSheet(onDismissRequest = { h.dialog = "" }, containerColor = colors.surface) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(stringResource(R.string.source) + "  " + ordered.size, fontFamily = cardBold,
                        color = colors.onSurface, fontSize = 20.sp)
                    if (ordered.size > 5) OutlinedTextField(term, { term = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.search)) }, singleLine = true)
                    val rows = ordered.filter { h.choices[it].name.contains(term, true) || h.choices[it].subtitle.contains(term, true) }
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                        items(rows.size) { position ->
                            val index = rows[position]
                            val item = h.choices[index]
                            Row(Modifier.fillMaxWidth().clickable {
                                h.dialog = ""
                                feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                PrefManager.setCustomVal(key, (listOf(item.name) + recent).distinct().take(5).joinToString("\n"))
                                if (item.name != h.name) h.onPickSource(index)
                            }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, color = if (item.name == h.name) colors.primary else colors.onSurface,
                                        fontFamily = cardSemi)
                                    if (item.subtitle.isNotBlank()) Text(item.subtitle, color = colors.onSurfaceVariant, fontSize = 12.sp)
                                }
                                if (item.name == h.name) Text("\u2713", color = colors.primary)
                            }
                        }
                    }
                }
            }
        }
        "reset" -> AlertDialog(onDismissRequest = { h.dialog = "" },
            title = { Text(stringResource(R.string.media_clear_progress)) },
            text = { Text(stringResource(R.string.media_clear_confirm)) },
            confirmButton = { TextButton(onClick = { h.dialog = ""; h.resetAction() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { h.dialog = "" }) { Text(stringResource(R.string.cancel)) } })
        "options" -> {
            var style by remember { mutableIntStateOf(h.style()) }
            var reversed by remember { mutableStateOf(h.reversed()) }
            var metadata by remember { mutableIntStateOf(PrefManager.getVal<Int>(PrefName.EpisodeMetadataSource)) }
            var amount by remember { mutableStateOf("") }
            var refresh by remember { mutableStateOf(false) }
            fun close() {
                h.dialog = ""
                if (refresh) h.refreshAfterWeb?.invoke()
            }
            AlertDialog(onDismissRequest = { close() }, title = { Text(stringResource(R.string.filter)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            h.styles.forEachIndexed { i, label ->
                                FilterChip(style == i, { style = i }, label = { Text(stringResource(label)) })
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.media_reverse), Modifier.weight(1f))
                            Switch(reversed, { reversed = it })
                        }
                        if (h.metadata != null) TextButton(onClick = { metadata = if (metadata == 0) 1 else 0 }) {
                            Text(stringResource(R.string.media_metadata) + "  " + if (metadata == 0) "Kitsu" else "AniZip")
                        }
                        if (!h.local && !TrackerList.isActive()) {
                            if (DownloaderGate.isEnabled()) OutlinedTextField(amount, {
                                if (it.isEmpty() || (it.toIntOrNull() ?: 0) in 1..(if (h.metadata != null) 20 else Int.MAX_VALUE)) amount = it
                            }, label = { Text(stringResource(R.string.media_download_count)) },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), singleLine = true)
                            h.web?.let { action -> TextButton(onClick = { action(); refresh = true }) {
                                Text(stringResource(R.string.media_browser))
                            } }
                        }
                        TextButton(onClick = { h.dialog = "reset" }) { Text(stringResource(R.string.media_clear_progress)) }
                    }
                }, confirmButton = {
                    TextButton(onClick = {
                        if (style != h.style() || reversed != h.reversed()) h.applyLayout(style, reversed)
                        if (metadata != PrefManager.getVal<Int>(PrefName.EpisodeMetadataSource)) h.metadata?.invoke(metadata)
                        if (DownloaderGate.isEnabled()) amount.toIntOrNull()?.let { h.batch(it) }
                        close()
                    }) { Text(stringResource(R.string.ok)) }
                }, dismissButton = { TextButton(onClick = { close() }) { Text(stringResource(R.string.cancel)) } })
        }
    }
}

@Composable
private fun CatalogControls(h: CatalogHeader, title: Int, cards: MediaAdaptor) {
    val colors = Kiwami.colors
    var dialog by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!TrackerList.isActive() && h.choose != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.background)
                .clickable { h.choose?.invoke() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(h.name + "  \u2304", fontFamily = cardBold, color = colors.onSurface, maxLines = 1)
                    if (h.status.isNotBlank()) Text(h.status, color = colors.onSurfaceVariant, fontSize = 12.sp, maxLines = 2)
                }
                h.search?.let { TextButton(onClick = it) { Text(stringResource(R.string.search)) } }
                h.configure?.let { TextButton(onClick = it) { Text(stringResource(R.string.settings)) } }
            }
            h.query?.let { query ->
                OutlinedTextField(query, { h.query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    trailingIcon = { TextButton(onClick = { h.onQuery(query) }) { Text(stringResource(R.string.search)) } })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                if (h.languages.size > 1) TextButton(onClick = { dialog = "language" }) {
                    Text(h.languages.getOrNull(h.language).orEmpty())
                }
                if (h.options.size > 1) TextButton(onClick = { dialog = "groups" }) {
                    Text(stringResource(R.string.media_groups))
                }
                h.dub?.let {
                    Text(stringResource(R.string.media_dub), color = colors.onSurface)
                    Switch(it, onCheckedChange = h.onDub)
                }
                h.youtube?.let { TextButton(onClick = it) { Text(stringResource(R.string.play_yt)) } }
            }
            if (h.total == 0 && !h.busy) TextButton(onClick = h.faq) { Text(stringResource(R.string.media_no_source)) }
        }
        h.resume?.let { label ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.background)
                .clickable { h.onResume() }, verticalAlignment = Alignment.CenterVertically) {
                HomeImage(rememberHomeBitmap(cards, h.resumeImage, 106.dp, 72.dp), Modifier.size(106.dp, 72.dp))
                Text(label, Modifier.padding(12.dp), color = colors.onSurface, fontFamily = cardSemi, maxLines = 3)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title) + "  " + h.total, Modifier.weight(1f)
                .combinedClickable(onClick = {}, onLongClick = h.reset),
                fontFamily = cardBold, fontSize = 18.sp, color = colors.onSurface)
            if (h.manual) TextButton(onClick = h.onManual) { Text(stringResource(R.string.update_progress)) }
            TextButton(onClick = h.filter) { Text(stringResource(R.string.filter)) }
        }
        if (h.pages.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(h.pages.size) { i ->
                FilterChip(selected = h.activePage == i, onClick = {
                    h.activePage = i
                    h.onPage(i, i * h.limit, ((i + 1) * h.limit - 1).coerceAtMost(h.total - 1))
                }, label = { Text(h.pages[i]) })
            }
        }
    }
    if (dialog.isNotEmpty()) {
        val groups = dialog == "groups"
        val choices = if (groups) h.options else h.languages
        AlertDialog(onDismissRequest = { dialog = "" }, title = { Text(stringResource(R.string.filter)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    choices.forEachIndexed { i, option ->
                        val checked = if (groups) option !in h.hiddenScanlators else i == h.language
                        Row(Modifier.fillMaxWidth().clickable {
                            if (groups) {
                                val hidden = h.hiddenScanlators.toMutableList()
                                if (!hidden.remove(option)) hidden.add(option)
                                h.hiddenScanlators = hidden
                                h.onScan(hidden)
                            } else {
                                h.onLanguage(i)
                                dialog = ""
                            }
                        }.padding(12.dp)) {
                            Text(if (checked) "\u2713  $option" else option)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { dialog = "" }) { Text(stringResource(R.string.ok)) } })
    }
}

@Composable
internal fun CatalogTile(
    cards: MediaAdaptor, columns: Int, number: String, title: String?, detail: String?, url: String?,
    progress: Float?, selected: Boolean, watched: Boolean, downloaded: Boolean, downloading: Boolean,
    status: String?, open: () -> Unit, select: () -> Unit, download: (() -> Unit)?, repair: (() -> Unit)? = null
) {
    val colors = Kiwami.colors
    val shape = RoundedCornerShape(14.dp)
    var confirm by remember { mutableStateOf(false) }
    val background = when {
        selected -> colors.primary.copy(alpha = .28f)
        watched -> colors.onSurface.copy(alpha = .055f)
        else -> colors.background
    }
    val foreground = if (watched && !selected) colors.onSurfaceVariant else colors.onSurface
    Column(Modifier.fillMaxWidth().clip(shape).background(background)
        .combinedClickable(onClick = open, onLongClick = select)) {
        if (url != null && columns in 2..3) HomeImage(rememberHomeBitmap(cards, url, 172.dp, 96.dp),
            Modifier.fillMaxWidth().aspectRatio(1.78f))
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (columns == 1 && url != null)
                HomeImage(rememberHomeBitmap(cards, url, 104.dp, 68.dp),
                    Modifier.padding(end = 10.dp).size(104.dp, 68.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f)) {
                Text((if (selected || watched) "\u2713 " else "") + number,
                    color = foreground, fontFamily = cardBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (columns < 4 && !title.isNullOrBlank()) Text(title, color = foreground,
                    fontFamily = cardSemi, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (columns == 1 && !detail.isNullOrBlank()) Text(detail, maxLines = 3, color = colors.onSurfaceVariant,
                    fontSize = 12.sp, lineHeight = 16.sp, overflow = TextOverflow.Ellipsis)
                if (!status.isNullOrBlank()) Text(status, color = colors.primary, maxLines = 2, fontSize = 11.sp)
            }
            if (download != null && columns == 1 && (DownloaderGate.isEnabled() || downloaded)) {
                Text(when { downloading -> "\u25a0"; downloaded -> "\u2713"; else -> "\u2193" },
                    Modifier.combinedClickable(onClick = { if (downloaded && !downloading) confirm = true else download() },
                        onLongClick = repair).padding(12.dp), color = colors.primary, fontSize = 20.sp)
            }
        }
        if (progress != null && progress > 0f) LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(), color = colors.primary)
    }
    if (confirm && download != null) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.delete)) }, text = { Text("$number  ${title.orEmpty()}") },
        confirmButton = { TextButton(onClick = { confirm = false; download() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } })
}
