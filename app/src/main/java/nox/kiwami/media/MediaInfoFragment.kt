package nox.kiwami.media

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import java.io.Serializable
import java.util.Locale
import kotlinx.coroutines.*
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.copyToClipboard
import nox.kiwami.data.anime.ThemeSong
import nox.kiwami.data.anime.ThemeSongs
import nox.kiwami.home.HomeEntry
import nox.kiwami.home.HomeImage
import nox.kiwami.home.HomeTile
import nox.kiwami.home.rememberHomeBitmap
import nox.kiwami.profile.ProfileActivity
import nox.kiwami.profile.User
import nox.kiwami.setBaseline
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.ui.theme.KiwamiTheme

class MediaInfoFragment : Fragment() {
    private val model: MediaDetailsViewModel by activityViewModels()
    private var tts: TextToSpeech? = null
    private var speaking by mutableStateOf(false)
    private var currentSong by mutableStateOf<ThemeSong?>(null)
    private var playback by mutableStateOf(ThemeSongPlayer.State.IDLE)
    private var fraction by mutableFloatStateOf(0f)
    private val player = ThemeSongPlayer({ song, state, progress ->
        currentSong = song
        playback = state
        fraction = progress
    }, { if (isAdded) snackString(getString(R.string.themes_cant_play)) })
    private var trailer: WebView? = null

    override fun onPause() {
        player.stop()
        trailer?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        trailer?.onResume()
    }

    override fun onDestroyView() {
        player.stop()
        tts?.stop()
        tts?.shutdown()
        tts = null
        speaking = false
        super.onDestroyView()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?) =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val host = requireActivity() as MediaDetailsActivity
        if (!host.bindingReady) return
        val bar = host.binding.mediaBottomBarContainer
        val root = view as ComposeView
        root.setBaseline(bar ?: host.binding.commentMessageContainer, includeSystemNavBar = bar == null)
        val cards = MediaAdaptor(0, null, host)
        var content by mutableStateOf<Media?>(null, neverEqualPolicy())
        var revision by mutableIntStateOf(0)
        var top by mutableIntStateOf(0)
        var adaptation by mutableStateOf("")
        var next by mutableStateOf("")
        model.scrolledToTop.observe(viewLifecycleOwner) { if (it == true) top++ }
        model.adaptation.observe(viewLifecycleOwner) {
            adaptation = if (it?.hasAdaptation == true)
                "Start: ${it.animeStart ?: "Unknown"}\nEnd: ${it.animeEnd ?: "Ongoing"}" else ""
        }
        model.nextRelease.observe(viewLifecycleOwner) {
            val date = it?.nextReleaseDate
            next = if (it != null && it.error == null && date != null) {
                val day = java.text.SimpleDateFormat("d MMMM", Locale.US).format(date)
                "Current: ${it.latestChapter ?: "Unknown"}\n${it.nextChapter ?: "Next chapter"} releases on $day"
            } else ""
        }
        model.getMedia().observe(viewLifecycleOwner) {
            if (it != null) {
                content = it
                revision++
                if (it.manga != null) model.loadMangaExtras(it)
            }
        }
        root.setContent {
            KiwamiTheme {
                SearchPrompt()
                val media = content
                val scroll = rememberLazyListState()
                LaunchedEffect(top) { if (top > 0) scroll.scrollToItem(0) }
                if (media == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Kiwami.colors.primary)
                } else InfoList(media, cards, scroll, revision, adaptation, next)
            }
        }
    }

    @Composable
    private fun InfoList(media: Media, cards: MediaAdaptor, scroll: LazyListState, revision: Int, adaptation: String, next: String) {
        val colors = Kiwami.colors
        var followers by remember(revision) { mutableStateOf<List<User>>(media.users.orEmpty()) }
        var songs by remember(media.id) { mutableStateOf<List<ThemeSong>>(emptyList()) }
        LaunchedEffect(media.id, revision) {
            if (Anilist.token != null && media.id != 0) {
                val loaded = withContext(Dispatchers.IO) { runCatching { Anilist.query.getMediaFollowers(media) }.getOrNull() }
                if (!loaded.isNullOrEmpty()) followers = loaded
            }
        }
        LaunchedEffect(media.id) {
            if (media.anime != null && media.id != 0) songs = withContext(Dispatchers.IO) {
                runCatching { ThemeSongs.loadAnimeThemes(media) }.getOrDefault(emptyList())
            }
        }
        val atTop by remember { derivedStateOf { !scroll.canScrollBackward } }
        LazyColumn(Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection())
            .clip(RoundedCornerShape(topStart = if (atTop) 24.dp else 0.dp, topEnd = if (atTop) 24.dp else 0.dp))
            .background(colors.surface), state = scroll, contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item("stats") { MediaStats(media) }
            item("description") { Synopsis(media) }
            item("details") { Details(media) }
            item("names") {
                Column {
                    Heading(R.string.names)
                    Field(R.string.name, media.name)
                    Field(R.string.name_romaji, media.nameRomaji)
                    Field(R.string.name_preferred, media.userPreferredName.takeIf { it != media.name && it != media.nameRomaji })
                    Field(R.string.next_chapter_prediction, next)
                    Field(R.string.anime_adaptation, adaptation)
                }
            }
            media.anime?.producers?.filter { it.id != "null" }?.takeIf { it.isNotEmpty() }?.let { producers ->
                item("producers") {
                    Chips(R.string.producers) {
                        producers.forEach { studio -> Chip(studio.name.orEmpty()) { open(StudioActivity::class.java, "studio", studio) } }
                    }
                }
            }
            if (media.synonyms.isNotEmpty()) item("synonyms") {
                Chips(R.string.synonyms) { media.synonyms.forEach { Chip(it) { copyToClipboard(it) } } }
            }
            if (followers.isNotEmpty()) item("social") { Social(media, followers, cards) }
            media.trailer?.takeIf { it.matches(Regex("[A-Za-z0-9_-]+")) }?.let { id ->
                item("trailer") { Trailer(id, cards) }
            }
            media.anime?.let { anime ->
                for (opening in listOf(true, false)) {
                    val group = songs.filter { it.isOpening == opening }
                    val legacy = if (opening) anime.op else anime.ed
                    if (group.isNotEmpty() || legacy.isNotEmpty()) item("songs$opening") {
                        SongList(media, opening, group, legacy)
                    }
                }
            }
            if (media.genres.isNotEmpty()) item("genres") {
                Chips(R.string.genres) { media.genres.forEach { Chip(it) { search(media, "genre", it) } } }
            }
            if (media.tags.isNotEmpty()) item("tags") { Tags(media) }
            if (!media.rankings.isNullOrEmpty()) item("rankings") {
                Chips(R.string.media_rankings) {
                    media.rankings.orEmpty().forEach { rank ->
                        val context = rank.context?.takeIf { it.isNotBlank() } ?: when (rank.type) {
                            "POPULAR" -> "Most Popular"
                            "RATED" -> "Highest Rated"
                            else -> ""
                        }
                        val period = if (rank.allTime == true) {
                            if (context.contains("All Time", true)) "" else "All Time"
                        } else listOfNotNull(rank.season?.name?.lowercase()?.replaceFirstChar(Char::titlecase), rank.year).joinToString(" ")
                        Chip("#${rank.rank} $context $period".trim())
                    }
                }
            }
            if (!media.externalLinks.isNullOrEmpty()) item("links") {
                Chips(R.string.external_links) {
                    media.externalLinks.orEmpty().forEach { link ->
                        link.url?.let { url -> Chip(link.site.orEmpty()) { nox.kiwami.openLinkInBrowser(url) } }
                    }
                }
            }
            if (media.prequel != null || media.sequel != null) item("sequels") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    media.prequel?.let { Feature(it.banner ?: it.cover, R.string.prequel, cards) { open(MediaDetailsActivity::class.java, "media", it) } }
                    media.sequel?.let { Feature(it.banner ?: it.cover, R.string.sequel, cards) { open(MediaDetailsActivity::class.java, "media", it) } }
                }
            }
            item("news") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (media.anime != null) Feature(media.banner ?: media.cover, R.string.watch_order, cards) {
                        MediaContentBottomSheet.newWatchOrderInstance(media).show(childFragmentManager, "watch_order")
                    }
                    val art = media.relations?.firstOrNull { it.cover != null && it.cover != media.cover }?.cover
                        ?: media.characters?.firstOrNull()?.image ?: media.cover ?: media.banner
                    Feature(art, R.string.news, cards) {
                        MediaContentBottomSheet.newNewsInstance(media).show(childFragmentManager, "news")
                    }
                }
            }
            if (!media.review.isNullOrEmpty()) item("reviews") {
                Column {
                    Heading(R.string.reviews, Modifier.clickable {
                        startActivity(Intent(requireContext(), ReviewActivity::class.java).putExtra("mediaId", media.id))
                    })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(media.review.orEmpty()) { Review(it, cards) }
                    }
                }
            }
            shelf("relations", R.string.relations, media.relations, cards)
            if (!media.characters.isNullOrEmpty()) item("characters") {
                Column {
                    Heading(R.string.characters)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(media.characters.orEmpty()) {
                            Person(cards, it.image, it.name, it.role.takeUnless { role -> role.equals("null", true) }) {
                                open(CharacterDetailsActivity::class.java, "character", it)
                            }
                        }
                    }
                }
            }
            if (!media.staff.isNullOrEmpty()) item("staff") {
                Column {
                    Heading(R.string.staff)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(media.staff.orEmpty()) {
                            Person(cards, it.image, it.name, it.role) { open(AuthorActivity::class.java, "author", it) }
                        }
                    }
                }
            }
            shelf("recommended", R.string.recommended, media.recommendations, cards)
        }
    }

    private fun LazyListScope.shelf(key: String, title: Int, list: List<Media>?, cards: MediaAdaptor) {
        if (list.isNullOrEmpty()) return
        item(key) {
            Column {
                Heading(title)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(list) { i, entry ->
                        HomeTile(remember(entry.id, i) { HomeEntry(i.toLong(), entry) }, cards, null)
                    }
                }
            }
        }
    }

    private fun open(destination: Class<*>, key: String, value: Serializable) {
        startActivity(Intent(requireContext(), destination).putExtra(key, value))
    }

    @Composable
    private fun Heading(title: Int, modifier: Modifier = Modifier) {
        Text(stringResource(title), modifier.padding(bottom = 6.dp), color = Kiwami.colors.onSurface,
            fontFamily = cardBold, fontSize = 20.sp)
    }

    @Composable
    private fun Field(label: Int, text: String?, modifier: Modifier = Modifier, action: (() -> Unit)? = null) {
        if (text.isNullOrBlank()) return
        Column(modifier.combinedClickable(onLongClick = { copyToClipboard(text) }, onClick = { action?.invoke() })
            .padding(vertical = 5.dp)) {
            Text(stringResource(label), fontSize = 12.sp, color = Kiwami.colors.onSurfaceVariant)
            Text(text, fontSize = 14.sp, fontFamily = cardSemi,
                color = if (action == null) Kiwami.colors.onSurface else Kiwami.colors.primary)
        }
    }

    @Composable
    private fun Details(media: Media) {
        val anime = media.anime
        val studio = anime?.mainStudio
        val author = anime?.author ?: media.manga?.author
        val fields = buildList<Pair<Int, String?>> {
            if (anime == null) add(R.string.details_chapters to (media.manga?.totalChapters ?: "~").toString())
            else {
                val total = (anime.totalEpisodes ?: "~").toString()
                add(R.string.details_episodes to (anime.nextAiringEpisode?.let { "$it | $total" } ?: total))
            }
            add(R.string.format to media.format)
            add(R.string.source to media.source)
            add(R.string.main_studio to studio?.name)
            add(R.string.author to author?.name)
            if (anime != null) add(R.string.season to "${anime.season ?: "??"} ${anime.seasonYear ?: "??"}")
            add(R.string.country to (media.countryOfOrigin ?: "~"))
            add(R.string.aired to (media.startDate?.toString() ?: "~"))
        }.filterNot { it.second.isNullOrBlank() }
        Column {
            Heading(R.string.details)
            fields.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (id, value) ->
                        val action: (() -> Unit)? = when (id) {
                            R.string.main_studio -> ({ if (studio != null) open(StudioActivity::class.java, "studio", studio) })
                            R.string.author -> ({ if (author != null) open(AuthorActivity::class.java, "author", author) })
                            else -> null
                        }
                        Field(id, value, Modifier.weight(1f), action)
                    }
                }
            }
        }
    }

    @Composable
    private fun Synopsis(media: Media) {
        val text = remember(media.description) {
            media.description?.let {
                HtmlCompat.fromHtml(it.replace("\\n", "<br>").replace("\\\"", "\""), HtmlCompat.FROM_HTML_MODE_COMPACT)
                    .toString().trim().takeUnless { value -> value.isEmpty() || value == "null" }
            } ?: getString(R.string.no_description_available)
        }
        var expanded by rememberSaveable(media.id) { mutableStateOf(false) }
        var more by remember(text) { mutableStateOf(false) }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading(R.string.description, Modifier.weight(1f))
                IconButton(onClick = { speak(text) }) {
                    Icon(painterResource(R.drawable.ic_record_voice_over), stringResource(R.string.media_speak),
                        tint = if (speaking) Kiwami.colors.primary else Kiwami.colors.onSurface)
                }
            }
            Text(text, Modifier.animateContentSize().clickable(enabled = more) { expanded = !expanded },
                fontSize = 14.sp, lineHeight = 21.sp, color = Kiwami.colors.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) more = it.hasVisualOverflow })
            if (more) Text(stringResource(if (expanded) R.string.read_less else R.string.read_more),
                Modifier.clickable { expanded = !expanded }.padding(vertical = 6.dp),
                color = Kiwami.colors.primary, fontFamily = cardSemi)
        }
    }

    private fun speak(text: String) {
        val engine = tts
        if (engine == null) {
            tts = TextToSpeech(requireContext().applicationContext) { status ->
                val created = tts ?: return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) {
                    created.language = Locale.getDefault()
                    speak(text)
                } else {
                    created.shutdown()
                    tts = null
                    snackString("TTS is not available")
                }
            }
        } else if (engine.isSpeaking) {
            engine.stop()
            speaking = false
        } else {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { view?.post { speaking = true } }
                override fun onDone(utteranceId: String?) { view?.post { speaking = false } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { view?.post { speaking = false } }
            })
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "synopsis_tts")
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Chips(title: Int, content: @Composable () -> Unit) {
        Column {
            Heading(title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                content()
            }
        }
    }

    @Composable
    private fun Chip(text: String, longPress: (() -> Unit)? = null, click: (() -> Unit)? = null) {
        Text(text, Modifier.clip(RoundedCornerShape(16.dp)).background(Kiwami.colors.primary.copy(alpha = .12f))
            .combinedClickable(onLongClick = longPress ?: { copyToClipboard(text) }, onClick = { click?.invoke() })
            .padding(horizontal = 12.dp, vertical = 7.dp), color = Kiwami.colors.onSurface, fontSize = 13.sp)
    }

    private fun search(media: Media, key: String, value: String) {
        val intent = Intent(requireContext(), SearchActivity::class.java)
            .putExtra("type", if (media.anime != null) "ANIME" else "MANGA")
            .putExtra("sortBy", Anilist.sortBy[2]).putExtra(key, value).putExtra("search", true)
        if (media.isAdult) {
            if (!Anilist.adult) snackString(getString(R.string.content_18))
            intent.putExtra("hentai", true)
        }
        startActivity(intent)
    }

    @Composable
    private fun Tags(media: Media) {
        val hide = remember { PrefManager.getVal<Boolean>(PrefName.HideSpoilerTags) }
        var all by rememberSaveable(media.id) { mutableStateOf(false) }
        Chips(R.string.tags) {
            if (hide && media.tagsIsSpoiler.any { it }) {
                Chip(stringResource(if (all) R.string.hide_spoilers else R.string.show_spoilers)) { all = !all }
            }
            media.tags.forEachIndexed { i, tag ->
                val spoiler = hide && media.tagsIsSpoiler.getOrNull(i) == true
                var revealed by remember(tag, all) { mutableStateOf(!spoiler || all) }
                Chip(if (revealed) tag else stringResource(R.string.spoiler_tag_placeholder),
                    longPress = { if (spoiler) revealed = false else copyToClipboard(tag) }) {
                    if (revealed) search(media, "tag", tag.substringBefore(" :")) else revealed = true
                }
            }
        }
    }

    @Composable
    private fun RowScope.Feature(url: String?, title: Int, cards: MediaAdaptor, action: () -> Unit) {
        Box(Modifier.weight(1f).height(86.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = action),
            contentAlignment = Alignment.Center) {
            HomeImage(rememberHomeBitmap(cards, url, 180.dp, 86.dp), Modifier.fillMaxSize())
            Spacer(Modifier.fillMaxSize().background(Kiwami.colors.background.copy(alpha = .62f)))
            Text(stringResource(title), color = Kiwami.colors.onSurface, fontFamily = cardBold)
        }
    }

    @Composable
    private fun Person(cards: MediaAdaptor, url: String?, name: String?, role: String?, action: () -> Unit) {
        Column(Modifier.width(102.dp).clickable(onClick = action)) {
            HomeImage(rememberHomeBitmap(cards, url, 102.dp, 146.dp),
                Modifier.size(102.dp, 146.dp).clip(RoundedCornerShape(12.dp)))
            Text(name.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontFamily = cardSemi, fontSize = 13.sp, color = Kiwami.colors.onSurface)
            if (!role.isNullOrBlank()) Text(role, maxLines = 2, color = Kiwami.colors.onSurfaceVariant, fontSize = 11.sp)
        }
    }

    @Composable
    private fun Social(media: Media, found: List<User>, cards: MediaAdaptor) {
        val users = found.toMutableList()
        val id = Anilist.userid
        if (Anilist.token != null && id != null && media.userStatus != null) {
            users.add(0, User(id = id, name = getString(R.string.you), pfp = Anilist.avatar, banner = "",
                status = media.userStatus, score = media.userScore.toFloat(), progress = media.userProgress,
                totalEpisodes = media.anime?.totalEpisodes ?: media.manga?.totalChapters,
                nextAiringEpisode = media.anime?.nextAiringEpisode))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(users) { user ->
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Kiwami.colors.background).clickable {
                    startActivity(Intent(requireContext(), ProfileActivity::class.java).putExtra("userId", user.id))
                }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    HomeImage(rememberHomeBitmap(cards, user.pfp, 42.dp, 42.dp),
                        Modifier.size(42.dp).clip(RoundedCornerShape(50)))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(user.name, color = Kiwami.colors.onSurface, fontFamily = cardSemi)
                        Text("${user.progress ?: 0} | ${user.totalEpisodes ?: "~"}    ${user.score ?: "~"}",
                            color = Kiwami.colors.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    @Composable
    private fun Review(review: Query.Review, cards: MediaAdaptor) {
        var rating by remember(review.id) { mutableStateOf(review.rating) }
        var vote by remember(review.id) { mutableStateOf(review.userRating) }
        var pending by remember(review.id) { mutableStateOf(false) }
        fun rate(direction: String) {
            if (pending) return
            pending = true
            val choice = if (vote == direction) "NO_VOTE" else direction
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val result = withContext(Dispatchers.IO) { Anilist.mutation.rateReview(review.id, choice) }
                    if (result != null) {
                        val response = result.data.rateReview
                        review.rating = response.rating
                        review.ratingAmount = response.ratingAmount
                        review.userRating = response.userRating
                        rating = review.rating
                        vote = review.userRating
                    } else snackString(getString(R.string.error_message, "response is null"))
                } finally {
                    pending = false
                }
            }
        }
        Column(Modifier.width(280.dp).clip(RoundedCornerShape(16.dp)).background(Kiwami.colors.background)
            .clickable { startActivity(Intent(requireContext(), ReviewViewActivity::class.java).putExtra("review", review)) }
            .padding(12.dp)) {
            Row(Modifier.clickable {
                startActivity(Intent(requireContext(), ProfileActivity::class.java).putExtra("userId", review.user?.id))
            }, verticalAlignment = Alignment.CenterVertically) {
                HomeImage(rememberHomeBitmap(cards, review.user?.avatar?.medium, 32.dp, 32.dp),
                    Modifier.size(32.dp).clip(RoundedCornerShape(50)))
                Text("  ${review.user?.name.orEmpty()}   [${review.score / 10f}]", color = Kiwami.colors.primary)
            }
            Text(review.summary.orEmpty(), Modifier.padding(vertical = 6.dp), maxLines = 4,
                overflow = TextOverflow.Ellipsis, color = Kiwami.colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (direction in listOf("UP_VOTE", "DOWN_VOTE")) {
                    val up = direction == "UP_VOTE"
                    IconButton(onClick = { rate(direction) }, enabled = !pending) {
                        Icon(painterResource(if (vote == direction) R.drawable.ic_round_upvote_active_24
                            else R.drawable.ic_round_upvote_inactive_24),
                            stringResource(if (up) R.string.media_vote_up else R.string.media_vote_down),
                            Modifier.rotate(if (up) 0f else 180f), tint = Kiwami.colors.primary)
                    }
                    if (up) Text(rating.toString(), color = Kiwami.colors.onSurface)
                }
            }
        }
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun Trailer(id: String, cards: MediaAdaptor) {
        var playing by remember(id) { mutableStateOf(false) }
        Column {
            Heading(R.string.trailer)
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center) {
                if (!playing) {
                    val url = "https://img.youtube.com/vi/$id/"
                    val thumbnail = rememberHomeBitmap(cards, url + "maxresdefault.jpg", 400.dp, 225.dp)
                    val fallback = if (thumbnail.value == null)
                        rememberHomeBitmap(cards, url + "hqdefault.jpg", 400.dp, 225.dp) else thumbnail
                    HomeImage(fallback, Modifier.fillMaxSize().clickable { playing = true })
                    Icon(painterResource(R.drawable.ic_theme_play), stringResource(R.string.play_yt),
                        Modifier.size(52.dp).background(Kiwami.colors.surface, RoundedCornerShape(50)).padding(12.dp),
                        tint = Kiwami.colors.primary)
                } else {
                    AndroidView(factory = { context ->
                        WebView(context).apply {
                            trailer = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webChromeClient = android.webkit.WebChromeClient()
                            val html = """<html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
                                <body style="margin:0"><iframe width="100%" height="100%" frameborder="0"
                                src="https://www.youtube-nocookie.com/embed/$id?autoplay=1&rel=0&controls=1&fs=0"
                                allow="autoplay; encrypted-media; picture-in-picture"></iframe></body></html>"""
                            loadDataWithBaseURL("https://${context.packageName}", html, "text/html", "utf-8", null)
                        }
                    }, modifier = Modifier.fillMaxSize(), onRelease = {
                        if (trailer === it) trailer = null
                        it.stopLoading()
                        it.destroy()
                    })
                }
            }
        }
    }

    @Composable
    private fun SongList(media: Media, opening: Boolean, songs: List<ThemeSong>, legacy: List<String>) {
        var expanded by rememberSaveable(media.id, opening) { mutableStateOf(false) }
        Column {
            Heading(if (opening) R.string.opening else R.string.ending)
            if (songs.isEmpty()) {
                legacy.forEachIndexed { i, title ->
                    Text(title, Modifier.fillMaxWidth().clickable {
                        findSong(media, if (opening) "OP" else "ED", i + 1, title)
                    }.padding(vertical = 8.dp), color = Kiwami.colors.primary)
                }
            } else {
                (if (expanded) songs else songs.take(4)).forEach { song ->
                    Row(Modifier.fillMaxWidth().clickable {
                        player.stop()
                        ThemeVideoActivity.open(requireContext(), song, media.mainName())
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(song.slug.ifEmpty { song.type }, color = Kiwami.colors.primary, fontFamily = cardBold)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(song.title.ifEmpty { song.slug }, color = Kiwami.colors.onSurface, fontFamily = cardSemi)
                            val meta = listOfNotNull(song.artists.joinToString(", ").takeIf { it.isNotBlank() },
                                song.episodes?.let { getString(R.string.themes_episodes, it) }).joinToString(" \u00b7 ")
                            if (meta.isNotBlank()) Text(meta, color = Kiwami.colors.onSurfaceVariant, fontSize = 12.sp)
                        }
                        val state = if (song == currentSong) playback else ThemeSongPlayer.State.IDLE
                        IconButton(onClick = { player.toggle(song) }) {
                            if (state == ThemeSongPlayer.State.LOADING) CircularProgressIndicator(Modifier.size(28.dp))
                            else {
                                if (state != ThemeSongPlayer.State.IDLE)
                                    CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(36.dp))
                                Icon(painterResource(if (state == ThemeSongPlayer.State.PLAYING) R.drawable.ic_theme_pause
                                    else R.drawable.ic_theme_play), song.title, Modifier.size(18.dp), tint = Kiwami.colors.primary)
                            }
                        }
                    }
                }
                if (songs.size > 4) TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.themes_show_less else R.string.themes_show_all))
                }
            }
        }
    }

    private fun findSong(media: Media, type: String, number: Int, title: String) {
        val ctx = requireContext()
        snackString(getString(R.string.themes_finding))
        viewLifecycleOwner.lifecycleScope.launch {
            val songs = withContext(Dispatchers.IO) {
                runCatching { ThemeSongs.loadAnimeThemes(media) }.getOrDefault(emptyList())
            }
            val hit = ThemeSongs.match(songs, type, number, title)
            if (hit != null) {
                player.stop()
                ThemeVideoActivity.open(ctx, hit, media.mainName())
                return@launch
            }
            val word = if (type == "OP") "opening" else "ending"
            val query = "${media.mainName()} $word $title"
            val ytId = withContext(Dispatchers.IO) { runCatching { ThemeSongs.findYoutubeId(query) }.getOrNull() }
            val searchUrl = "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(query, "utf-8")
            if (ytId != null) {
                player.stop()
                ThemeVideoActivity.openYoutube(ctx, ytId, title.ifBlank { word }, media.mainName(), searchUrl)
            } else {
                fallbackSearch = searchUrl
            }
        }
    }

    private var fallbackSearch by mutableStateOf<String?>(null)

    @Composable
    private fun SearchPrompt() {
        val url = fallbackSearch ?: return
        AlertDialog(onDismissRequest = { fallbackSearch = null },
            title = { Text(stringResource(R.string.themes_failed_title)) },
            text = { Text(stringResource(R.string.themes_failed_message, ThemeSongs.lastError?.let { " ($it)" }.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    fallbackSearch = null
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }) { Text(stringResource(R.string.themes_search_youtube)) }
            }, dismissButton = {
                TextButton(onClick = { fallbackSearch = null }) { Text(stringResource(android.R.string.cancel)) }
            })
    }
}
