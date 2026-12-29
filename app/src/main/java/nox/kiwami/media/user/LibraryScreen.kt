package nox.kiwami.media.user

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import nox.kiwami.MainActivity
import nox.kiwami.R
import nox.kiwami.home.HomeTile
import nox.kiwami.home.PopularCard
import nox.kiwami.media.MediaCardActions
import nox.kiwami.media.cardBold
import nox.kiwami.media.cardSemi
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.ui.components.KiwamiMotion
import nox.kiwami.ui.components.rememberShimmerPhase
import nox.kiwami.ui.theme.Kiwami

private val categories = listOf("Reading", "Watching", "Completed", "Paused", "Dropped", "Planning",
    "Favourites", "Rewatching", "Rereading", "All")

@Composable
internal fun LibraryScreen(
    host: FragmentActivity, model: ListViewModel, anime: Boolean, owner: String?, reload: (String?) -> Unit
) {
    val embedded = host is MainActivity
    val colors = Kiwami.colors
    val kind = stringResource(if (anime) R.string.anime_list else R.string.manga_list)
    val grid = remember { PrefManager.getVal<Boolean>(PrefName.ListGrid) }
    val cards = remember(host, grid) { MediaCardActions(host, if (grid) 0 else 1) }
    val groups = model.groups
    val pager = rememberPagerState { groups.size }
    val scope = rememberCoroutineScope()
    val padding = with(LocalDensity.current) {
        val immersive = !embedded && PrefManager.getVal<Boolean>(PrefName.ImmersiveMode)
        PaddingValues(top = if (immersive) statusBarHeight.toDp() else 0.dp,
            bottom = if (embedded || immersive) navBarHeight.toDp() else 0.dp)
    }
    val root = if (embedded) Modifier else Modifier.background(colors.surface)
    Column(root.fillMaxSize().padding(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        val appear = remember { Animatable(0f) }
        LaunchedEffect(appear) { appear.animateTo(1f, tween(420)) }
        Text(if (owner == null) kind else stringResource(R.string.list_owner, owner),
            Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp).graphicsLayer {
                alpha = appear.value
                translationY = (appear.value - 1f) * 12.dp.toPx()
            }, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = cardBold, fontSize = 30.sp,
                brush = Brush.horizontalGradient(listOf(colors.primary, colors.tertiary))))
        if (owner != null) Text(kind.uppercase(), Modifier.graphicsLayer {
            alpha = ((appear.value - .25f) / .75f).coerceIn(0f, 1f)
            translationY = (alpha - 1f) * 12.dp.toPx()
        }, fontFamily = cardSemi, fontSize = 13.sp, letterSpacing = 2.sp, color = colors.onSurfaceVariant)
        LibraryActions(model, reload) {
            groups.getOrNull(pager.currentPage)?.entries?.randomOrNull()?.let {
                cards.openBitmapCard(it.media, null)
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (groups.isNotEmpty()) {
                val names = stringArrayResource(R.array.keys)
                val labels = remember(groups, names.toList()) {
                    groups.map { group ->
                        val label = names.getOrNull(categories.indexOf(group.name)) ?: group.name
                        "$label (${group.entries.size})"
                    }
                }
                HorizontalPager(state = pager, key = { groups[it].name },
                    modifier = Modifier.fillMaxSize().padding(bottom = 96.dp)) { page ->
                    val group = groups[page]
                    val pulse = rememberShimmerPhase(KiwamiMotion(page == pager.currentPage, 1.33f))
                        ?: remember { mutableFloatStateOf(0f) }
                    if (group.entries.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.library_empty), color = colors.onSurfaceVariant)
                        }
                    } else {
                        LazyVerticalGrid(if (grid) GridCells.Adaptive(120.dp) else GridCells.Fixed(1),
                            Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                            items(group.entries, key = { it.key }, contentType = { grid }) { entry ->
                                if (grid) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                    HomeTile(entry, cards, pulse)
                                } else PopularCard(entry, cards, pulse, panel = false)
                            }
                        }
                    }
                }
                CategoryStrip(labels, pager.settledPage.coerceIn(labels.indices),
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 16.dp)) {
                    scope.launch { pager.animateScrollToPage(it) }
                }
            }
            if (model.busy) {
                if (groups.isEmpty()) CircularProgressIndicator(color = colors.primary)
                else LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth(), color = colors.primary)
            } else if (model.failed || groups.isEmpty()) {
                TextButton(onClick = { reload(null) }, modifier = Modifier.align(Alignment.TopCenter)
                    .background(colors.surface, CircleShape)) {
                    Text(stringResource(R.string.library_retry), color = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun LibraryActions(model: ListViewModel, reload: (String?) -> Unit, random: () -> Unit) {
    val colors = Kiwami.colors
    var searching by rememberSaveable { mutableStateOf(model.query.isNotEmpty()) }
    var menu by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Action(R.drawable.ic_round_search_24, R.string.search, searching) {
            searching = !searching
            if (!searching) model.update(text = "")
        }
        Action(R.drawable.ic_shuffle_24, R.string.random_selection, false, random)
        Box {
            Action(R.drawable.ic_round_filter_alt_24, R.string.filter, model.tag != null || model.genre != null) {
                menu = "filter"
            }
            DropdownMenu(menu == "filter", { menu = "" }, containerColor = colors.surface) {
                Choice(stringResource(R.string.all)) { model.update(byGenre = null, byTag = null); menu = "" }
                if (model.genres.isNotEmpty()) Choice(stringResource(R.string.genres)) { menu = "genre" }
                if (model.tags.isNotEmpty()) Choice(stringResource(R.string.tags)) { menu = "tag" }
            }
            if (menu == "genre" || menu == "tag") {
                val genre = menu == "genre"
                val values = if (genre) model.genres else model.tags
                Popup(alignment = Alignment.TopCenter, onDismissRequest = { menu = "" },
                    properties = PopupProperties(focusable = true)) {
                    LazyColumn(Modifier.width(252.dp).heightIn(max = 370.dp)
                        .background(colors.surface, Kiwami.shapes.card).border(1.dp, colors.outline, Kiwami.shapes.card)) {
                        items(values, key = { it }) { value ->
                            Choice(value) {
                                model.update(byGenre = value.takeIf { genre }, byTag = value.takeUnless { genre })
                                menu = ""
                            }
                        }
                    }
                }
            }
        }
        Box {
            Action(R.drawable.ic_round_sort_24, R.string.sort_by, false) { menu = "sort" }
            DropdownMenu(menu == "sort", { menu = "" }, containerColor = colors.surface) {
                Choice(stringResource(R.string.sort_by_score)) { menu = ""; reload("score") }
                Choice(stringResource(R.string.sort_by_title)) { menu = ""; reload("title") }
                Choice(stringResource(R.string.sort_by_release_date)) { menu = ""; reload("release") }
                Choice(stringResource(R.string.sort_by_last_updated)) { menu = ""; reload("updatedAt") }
            }
        }
    }
    AnimatedVisibility(searching) {
        OutlinedTextField(value = model.query, onValueChange = { model.update(text = it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).focusRequester(focus),
            singleLine = true, shape = CircleShape, placeholder = { Text(stringResource(R.string.search)) },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = colors.onSurface,
                unfocusedTextColor = colors.onSurface, focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outline, cursorColor = colors.primary))
        LaunchedEffect(searching) { if (searching) focus.requestFocus() }
    }
}

@Composable
private fun Action(icon: Int, label: Int, selected: Boolean, action: () -> Unit) {
    IconButton(onClick = action) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(22.dp),
            tint = if (selected) Kiwami.colors.primary else Kiwami.colors.onSurfaceVariant)
    }
}

@Composable
private fun Choice(text: String, action: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = Kiwami.colors.onSurface) }, onClick = action)
}
