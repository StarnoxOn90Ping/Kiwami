package nox.kiwami.media.comments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import nox.kiwami.R
import nox.kiwami.connections.TrackerProgressDialog
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.comments.Comment
import nox.kiwami.connections.comments.CommentsAPI
import nox.kiwami.home.HomeImage
import nox.kiwami.home.rememberHomeBitmap
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.media.MediaDetailsViewModel
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.TrackerList
import nox.kiwami.media.anime.getEpisode
import nox.kiwami.media.cardBold
import nox.kiwami.setBaseline
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.ui.theme.KiwamiTheme

class CommentsFragment : Fragment() {
    private val host get() = requireActivity() as MediaDetailsActivity
    private val model: MediaDetailsViewModel by activityViewModels()
    private var mediaId = -1
    private var mediaName = ""
    private var isAnime = true
    private var progress by mutableStateOf(0)
    private var total: Int? = null
    private var consent by mutableIntStateOf(0)
    private var filterTag by mutableStateOf<Int?>(null)
    private var sort by mutableStateOf("newest")
    private var loading by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var login by mutableStateOf(false)
    private var ready by mutableStateOf(false)
    private var page by mutableIntStateOf(0)
    private var pages by mutableIntStateOf(1)
    private var request: Job? = null
    private var thread by mutableIntStateOf(-1)
    private val roots = mutableStateListOf<Comment>()
    private val replies = mutableStateMapOf<Int, List<Comment>>()
    private val expanded = mutableStateMapOf<Int, Boolean>()
    private val pending = mutableStateMapOf<Int, Boolean>()
    private val replyPages = mutableStateMapOf<Int, Int>()
    private val moreReplies = mutableStateMapOf<Int, Boolean>()
    private var target by mutableStateOf<Comment?>(null)
    private var editing by mutableStateOf(false)
    private var draft by mutableStateOf("")
    private var spoiler by mutableStateOf(false)
    private var posting by mutableStateOf(false)
    private var prompt by mutableStateOf("")
    private var number by mutableStateOf("")
    private var confirm by mutableStateOf<Pair<Int, Comment>?>(null)
    private lateinit var cards: MediaAdaptor

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?) =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!host.bindingReady) return
        val root = view as ComposeView
        val bar = host.binding.mediaBottomBarContainer
        root.setBaseline(bar ?: host.binding.commentMessageContainer, includeSystemNavBar = bar == null)
        cards = MediaAdaptor(0, null, host)
        mediaId = arguments?.getInt("mediaId") ?: -1
        mediaName = arguments?.getString("mediaName") ?: "unknown"
        thread = arguments?.getInt("commentId", -1) ?: -1
        sort = PrefManager.getVal(PrefName.CommentSortOrder, "newest")
        model.getMedia().observe(viewLifecycleOwner) { media ->
            if (media == null) return@observe
            isAnime = media.anime != null
            progress = media.userProgress ?: 0
            total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
            if (mediaId != media.id) {
                mediaId = media.id
                if (isResumed && consent == 1) load()
            }
        }
        root.setContent { KiwamiTheme { Screen() } }
    }

    override fun onResume() {
        super.onResume()
        consent = PrefManager.getVal(PrefName.CommentsEnabled)
        if (consent == 1 && (!ready || login) && !loading) load()
        if (consent == 0) prompt = "consent"
    }

    override fun onDestroyView() {
        request?.cancel()
        request = null
        ready = false
        pending.clear()
        loading = false
        posting = false
        super.onDestroyView()
    }

    private fun load(append: Boolean = false) {
        if (!CommentsAPI.commentsEnabled || mediaId <= 0) return
        if (append && (loading || page >= pages)) return
        val id = mediaId
        request?.cancel()
        request = viewLifecycleOwner.lifecycleScope.launch {
            loading = true
            error = null
            login = false
            if (!append) {
                roots.clear()
                replies.clear()
                expanded.clear()
                replyPages.clear()
                moreReplies.clear()
                page = 0
            }
            try {
                if (!nox.kiwami.isOnline(host)) {
                    error = getString(R.string.media_comments_offline)
                    return@launch
                }
                val context = host
                if (CommentsAPI.authToken == null && CommentsAPI.commentsEnabled)
                    withContext(Dispatchers.IO) { CommentsAPI.fetchAuthToken(context, null, 1) }
                ready = CommentsAPI.authToken != null && CommentsAPI.commentsEnabled
                if (!ready) {
                    login = PrefManager.getVal(PrefName.AnilistToken, null as String?) == null
                    error = if (login) getString(R.string.comments_connect_subtitle)
                        else CommentsAPI.lastError ?: getString(R.string.media_comments_failed)
                    return@launch
                }
                if (thread > 0) {
                    val chain = mutableListOf<Comment>()
                    var next: Int? = thread
                    while (next != null && chain.size < 24 && CommentsAPI.commentsEnabled) {
                        val key = next
                        val entry = withContext(Dispatchers.IO) { CommentsAPI.getSingleComment(key) } ?: break
                        if (entry.mediaId != id || chain.any { it.commentId == entry.commentId }) break
                        chain.add(0, entry)
                        next = entry.parentCommentId
                    }
                    chain.firstOrNull()?.let { roots.add(it) }
                    chain.zipWithNext().forEach { (parent, child) ->
                        replies[parent.commentId] = listOf(child)
                        expanded[parent.commentId] = true
                        moreReplies[parent.commentId] = true
                    }
                    pages = 1
                    page = 1
                    return@launch
                }
                val next = page + 1
                val result = withContext(Dispatchers.IO) { CommentsAPI.getCommentsForId(id, next, filterTag, sort) }
                if (result == null) {
                    error = CommentsAPI.lastError ?: getString(R.string.media_comments_failed)
                } else {
                    roots.addAll(result.comments.filter { c -> roots.none { it.commentId == c.commentId } }.distinctBy { it.commentId })
                    pages = result.totalPages
                    page = next
                }
            } finally {
                if (isActive) loading = false
            }
        }
    }

    private fun perform(comment: Comment, block: suspend () -> Unit) {
        val id = comment.commentId
        if (!CommentsAPI.commentsEnabled || pending[id] == true) return
        pending[id] = true
        viewLifecycleOwner.lifecycleScope.launch {
            try { block() } finally { pending.remove(id) }
        }
    }

    private fun fetchReplies(comment: Comment) = perform(comment) {
        val id = comment.commentId
        val next = (replyPages[id] ?: 0) + 1
        val result = withContext(Dispatchers.IO) { CommentsAPI.getRepliesFromId(id, next) }
        if (result != null) {
            replies[id] = (replies[id].orEmpty() + result.comments).distinctBy { it.commentId }
            replyPages[id] = next
            moreReplies[id] = next < result.totalPages
            expanded[id] = true
        } else snackString(getString(R.string.media_comments_failed))
    }

    private fun replace(comment: Comment) {
        val index = roots.indexOfFirst { it.commentId == comment.commentId }
        if (index >= 0) roots[index] = comment
        val parent = comment.parentCommentId ?: return
        replies[parent] = replies[parent].orEmpty().map { if (it.commentId == comment.commentId) comment else it }
    }

    private fun vote(comment: Comment, value: Int) = perform(comment) {
        val old = comment.userVoteType
        val new = if (old == value) 0 else value
        if (withContext(Dispatchers.IO) { CommentsAPI.vote(comment.commentId, new) }) {
            replace(comment.copy(userVoteType = new,
                upvotes = comment.upvotes + (if (new == 1) 1 else 0) - (if (old == 1) 1 else 0),
                downvotes = comment.downvotes + (if (new == -1) 1 else 0) - (if (old == -1) 1 else 0)))
        } else snackString(getString(R.string.media_comments_failed))
    }

    private fun moderate(action: Int, comment: Comment) = perform(comment) {
        val success = withContext(Dispatchers.IO) {
            when (action) {
                R.string.delete_comment -> CommentsAPI.deleteComment(comment.commentId)
                R.string.ban_user -> CommentsAPI.banUser(comment.userId)
                else -> CommentsAPI.reportComment(comment.commentId, comment.username, mediaName, comment.userId)
            }
        }
        if (!success) snackString(getString(R.string.media_comments_failed))
        else if (action == R.string.delete_comment) replace(comment.copy(deleted = true, content = ""))
        else snackString(getString(if (action == R.string.report_comment) R.string.comment_reported else R.string.ok))
    }

    @Composable
    private fun Screen() {
        val list = rememberLazyListState()
        Column(Modifier.fillMaxSize().background(Kiwami.colors.surface)) {
            if (ready && consent == 1) Header()
            LazyColumn(Modifier.weight(1f).fillMaxWidth().nestedScroll(rememberNestedScrollInteropConnection()),
                state = list, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                roots.forEach { branch(it, 0, emptySet()) }
                item("end") {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (loading) CircularProgressIndicator()
                        else if (error != null) {
                            Text(error.orEmpty(), color = Kiwami.colors.onSurface)
                            TextButton(onClick = { if (login) Anilist.loginIntent(requireActivity()) else load(page > 0) }) {
                                Text(stringResource(if (login) R.string.comments_connect_action else R.string.comments_try_again))
                            }
                        } else if (consent != 1) Text(stringResource(R.string.comments_off_title))
                        else if (page < pages && ready) {
                            LaunchedEffect(page) { load(true) }
                        } else if (roots.isEmpty()) Text(stringResource(R.string.media_comments_empty))
                    }
                }
            }
            if (ready && consent == 1) Composer()
        }
        Prompts()
    }

    @Composable
    private fun Header() {
        var show by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val orders = mapOf("newest" to R.string.newest, "oldest" to R.string.oldest,
                "highest_rated" to R.string.highest_rated, "lowest_rated" to R.string.lowest_rated)
            Text(stringResource(R.string.comments), fontFamily = cardBold, fontSize = 18.sp, color = Kiwami.colors.onSurface)
            Box {
                TextButton(onClick = { show = true }) { Text(stringResource(orders[sort] ?: R.string.newest)) }
                DropdownMenu(expanded = show, onDismissRequest = { show = false }) {
                    orders.forEach { (key, label) ->
                        DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                            show = false
                            sort = key
                            PrefManager.setVal(PrefName.CommentSortOrder, key)
                            thread = -1
                            load()
                        })
                    }
                }
            }
            TextButton(onClick = { number = filterTag?.toString().orEmpty(); prompt = "filter" }) {
                Text(stringResource(R.string.filter) + (filterTag?.let { " #$it" } ?: ""))
            }
            if (progress > 0) TextButton(onClick = {
                filterTag = if (filterTag == progress) null else progress
                thread = -1
                load()
            }) { Text("#$progress") }
            TextButton(onClick = { thread = -1; load() }) { Text(stringResource(R.string.refresh)) }
        }
    }

    private fun LazyListScope.branch(comment: Comment, depth: Int, ancestors: Set<Int>) {
        val id = comment.commentId
        if (id in ancestors || depth > 40) return
        item("comment$id") { CommentRow(comment, depth) }
        if (expanded[id] == true) {
            replies[id].orEmpty().forEach { branch(it, depth + 1, ancestors + id) }
            if (moreReplies[id] == true) item("more$id") {
                TextButton(onClick = { fetchReplies(comment) }) { Text(stringResource(R.string.media_more_replies)) }
            }
        }
    }

    @Composable
    private fun CommentRow(comment: Comment, depth: Int) {
        val id = comment.commentId
        val mine = comment.userId == CommentsAPI.userId
        val mod = CommentsAPI.isAdmin || CommentsAPI.isMod
        var menu by remember { mutableStateOf(false) }
        val colors = Kiwami.colors
        Column(Modifier.fillMaxWidth().padding(start = (depth.coerceAtMost(3) * 14).dp)
            .background(if (thread == id) colors.primary.copy(alpha = .12f) else colors.background,
                RoundedCornerShape(16.dp)).padding(12.dp)) {
            if (comment.deleted == true) Text(stringResource(R.string.comment_deleted), color = colors.onSurfaceVariant)
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HomeImage(rememberHomeBitmap(cards, comment.profilePictureUrl, 34.dp, 34.dp),
                        Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape))
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        val badge = when {
                            comment.isAdmin == true -> "  Admin"
                            comment.isMod == true -> "  Mod"
                            else -> ""
                        }
                        Text(comment.username + badge, fontFamily = cardBold, color = colors.onSurface, fontSize = 13.sp)
                        Text(comment.timestamp.take(16).replace('T', ' '), color = colors.onSurfaceVariant, fontSize = 11.sp)
                    }
                    comment.tag?.let { tag -> TextButton(onClick = { onTagClicked(tag.toString()) }) { Text("#$tag") } }
                    Box {
                        TextButton(onClick = { menu = true }) { Text("\u2022\u2022\u2022") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (mine) DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = {
                                menu = false
                                target = comment
                                editing = true
                                draft = comment.content
                                spoiler = false
                            })
                            val actions = buildList {
                                if (mine || mod) add(R.string.delete_comment)
                                if (!mine) add(R.string.report_comment)
                                if (mod && !mine) add(R.string.ban_user)
                            }
                            actions.forEach { action ->
                                DropdownMenuItem(text = { Text(stringResource(action)) }, onClick = {
                                    menu = false
                                    confirm = action to comment
                                })
                            }
                        }
                    }
                }
                CommentBody(comment.content) { onTimestampClicked(comment.tag?.toString() ?: episodeTag(comment.content), it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (direction in listOf(1, -1)) {
                        IconButton(onClick = { vote(comment, direction) }, enabled = pending[id] != true) {
                            Icon(painterResource(if (comment.userVoteType == direction) R.drawable.ic_round_upvote_active_24
                                else R.drawable.ic_round_upvote_inactive_24),
                                stringResource(if (direction == 1) R.string.media_vote_up else R.string.media_vote_down),
                                Modifier.rotate(if (direction == 1) 0f else 180f), tint = colors.primary)
                        }
                        if (direction == 1) Text((comment.upvotes - comment.downvotes).toString(), color = colors.onSurface)
                    }
                    TextButton(onClick = { target = comment; editing = false }) { Text(stringResource(R.string.reply)) }
                }
            }
            val count = maxOf(comment.replyCount ?: 0, replies[id].orEmpty().size)
            if (count > 0) TextButton(onClick = {
                if (replies[id] == null) fetchReplies(comment) else expanded[id] = expanded[id] != true
            }) { Text((if (expanded[id] == true) "\u2212 " else "+ ") + stringResource(R.string.media_replies, count)) }
        }
    }

    private val rules = "🚨 BREAK ANY RULE = YOU'RE GONE\n\n" +
                            "1. NO RACISM, DISCRIMINATION, OR HATE SPEECH\n" +
                            "2. NO SPAMMING OR SELF-PROMOTION\n" +
                            "3. ABSOLUTELY NO NSFW CONTENT\n" +
                            "4. ENGLISH ONLY – NO EXCEPTIONS\n" +
                            "5. NO IMPERSONATION, HARASSMENT, OR ABUSE\n" +
                            "6. NO ILLEGAL CONTENT OR EXTREME DISRESPECT TOWARDS ANY FANDOM\n" +
                            "7. DO NOT REQUEST OR SHARE REPOSITORIES/EXTENSIONS\n" +
                            "8. SPOILERS ALLOWED ONLY WITH SPOILER TAGS AND A WARNING\n" +
                            "9. NO SEXUALIZING OR INAPPROPRIATE COMMENTS ABOUT MINOR CHARACTERS\n" +
                            "10. IF IT'S WRONG, DON'T POST IT!\n\n"

    fun onTimestampClicked(tag: String?, timestampMs: Long) {
        val targetTag = tag ?: filterTag?.toString()
        if (targetTag == null) {
            snackString("No episode tagged in this comment")
            return
        }
        val model: MediaDetailsViewModel by activityViewModels()
        val currentMedia = model.getMedia().value ?: return

        if (TrackerList.isActive()) {
            TrackerProgressDialog.show(requireActivity(), currentMedia, targetTag) {}
            return
        }

        if (isAnime) {
            val ep = currentMedia.anime?.episodes?.getEpisode(targetTag)
            if (ep != null) {
                val cleanEp = MediaNameAdapter.findEpisodeNumber(targetTag)?.let {
                    if (it % 1 == 0f) it.toInt().toString() else it.toString()
                }
                PrefManager.setCustomVal("${currentMedia.id}_$targetTag", timestampMs)
                if (cleanEp != null) {
                    PrefManager.setCustomVal("${currentMedia.id}_$cleanEp", timestampMs)
                }
                nox.kiwami.media.anime.ExoplayerView.targetStartPosition = timestampMs
                model.onEpisodeClick(currentMedia, targetTag, childFragmentManager, true)
            } else {
                snackString("Episode $targetTag not found for this provider")
            }
        } else {
            onTagClicked(targetTag)
        }
    }

    fun onTagClicked(tag: String) {
        val model: MediaDetailsViewModel by activityViewModels()
        val currentMedia = model.getMedia().value ?: return

        if (TrackerList.isActive()) {
            TrackerProgressDialog.show(requireActivity(), currentMedia, tag) {}
            return
        }

        if (isAnime) {
            val ep = currentMedia.anime?.episodes?.getEpisode(tag)
            if (ep != null) {
                model.onEpisodeClick(currentMedia, tag, childFragmentManager, true)
            } else {
                snackString("Episode $tag not found for this provider")
            }
        } else {
            val selected = currentMedia.selected
            if (selected?.sourceIndex == null) {
                snackString("Please select an extension first")
                return
            }
            val sourceIndex = selected.sourceIndex

            val isNovel = currentMedia.format == "NOVEL"
            if (isNovel) {
                val chapters = model.getNovelChapters().value?.get(sourceIndex)
                val chpResponse = chapters?.find { it.extra?.get("chapterNumber") == tag }
                if (chpResponse != null) {
                    lifecycleScope.launch {
                        model.loadBook(chpResponse, sourceIndex)
                        val intent = android.content.Intent(activity, nox.kiwami.media.novel.novelreader.NovelReaderActivity::class.java)
                        startActivity(intent)
                    }
                } else {
                    snackString("Novel chapter $tag not found")
                }
            } else {
                val manga = currentMedia.manga ?: run {
                    snackString("Manga not available")
                    return
                }
                val cachedChapters = model.getMangaChapters().value?.get(sourceIndex)
                if (manga.chapters.isNullOrEmpty() && cachedChapters != null) {
                    manga.chapters = cachedChapters
                }

                val chp = manga.chapters?.values?.find { chapterMatchesTag(it.number, tag) }
                if (chp != null) {
                    model.continueMedia = false
                    manga.selectedChapter = chp
                    model.saveSelected(currentMedia.id, selected)

                    nox.kiwami.media.manga.mangareader.ChapterLoaderDialog.newInstance(chp, true)
                        .show(childFragmentManager, "dialog")
                } else {
                    lifecycleScope.launch {
                        snackString("Loading chapter for tag...")
                        model.loadMangaChapters(currentMedia, sourceIndex)
                        val refreshedChapters = model.getMangaChapters().value?.get(sourceIndex)
                        if (refreshedChapters != null) {
                            manga.chapters = refreshedChapters
                        }
                        val foundChp =
                            manga.chapters?.values?.find { chapterMatchesTag(it.number, tag) }
                        if (foundChp != null) {
                            model.continueMedia = false
                            manga.selectedChapter = foundChp
                            model.saveSelected(currentMedia.id, selected)
                            nox.kiwami.media.manga.mangareader.ChapterLoaderDialog.newInstance(foundChp, true)
                                .show(childFragmentManager, "dialog")
                        } else {
                            snackString("Chapter $tag not found for this provider")
                        }
                    }
                }
            }
        }
    }

    private fun chapterMatchesTag(chapterNumber: String, tag: String): Boolean {
        if (chapterNumber == tag) return true

        val chapterValue = MediaNameAdapter.findChapterNumber(chapterNumber)
        val tagValue = MediaNameAdapter.findChapterNumber(tag)
        return chapterValue != null && tagValue != null && chapterValue == tagValue
    }

    private fun episodeTag(text: String): String? {
        val regex = Regex("""(?:\bep(?:isode)?|\be)\.?\s*(\d+)""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.groupValues?.getOrNull(1)
    }


    @Composable
    private fun Composer() {
        val colors = Kiwami.colors
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            target?.let { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (editing) stringResource(R.string.edit) else stringResource(R.string.replying_to, item.username),
                        Modifier.weight(1f), color = colors.primary)
                    TextButton(onClick = {
                        if (editing) draft = ""
                        editing = false
                        target = null
                    }) { Text(stringResource(R.string.cancel)) }
                }
                Text(item.content.replace(Regex("\\|\\|[\\s\\S]*?\\|\\|"), stringResource(R.string.spoiler_tag_placeholder)),
                    color = colors.onSurfaceVariant, maxLines = 1)
            }
            OutlinedTextField(draft, { if (it.length <= 300) draft = it }, modifier = Modifier.fillMaxWidth(),
                enabled = !posting, maxLines = 4, shape = RoundedCornerShape(22.dp),
                placeholder = { Text(stringResource(R.string.reply_hint)) },
                leadingIcon = {
                    HomeImage(rememberHomeBitmap(cards, Anilist.avatar, 32.dp, 32.dp),
                        Modifier.size(32.dp).clip(RoundedCornerShape(50)))
                }, trailingIcon = {
                    IconButton(onClick = {
                        if (CommentsAPI.isBanned) snackString(getString(R.string.media_banned))
                        else if (PrefManager.getVal<Boolean>(PrefName.FirstComment)) prompt = "rules"
                        else askTag()
                    }, enabled = draft.isNotBlank() && draft.length <= 300 && !posting) {
                        Icon(painterResource(R.drawable.ic_round_send_24), stringResource(R.string.media_send))
                    }
                })
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { spoiler = !spoiler }) {
                    Icon(painterResource(if (spoiler) R.drawable.format_spoiler_24 else R.drawable.ic_round_remove_red_eye_24),
                        stringResource(R.string.spoiler_tag_placeholder), tint = if (spoiler) colors.primary else colors.onSurfaceVariant)
                }
                IconButton(onClick = {
                    val picker = GifPickerBottomDialog.newInstance()
                    picker.setOnGifSelectedListener { url ->
                        val message = listOf(draft, "![gif]($url)").filter { it.isNotBlank() }.joinToString("\n")
                        if (message.length <= 300) draft = message else snackString(getString(R.string.media_too_long))
                    }
                    picker.show(childFragmentManager, "gifPicker")
                }) { Icon(painterResource(R.drawable.ic_round_gif_24), "GIF") }
                Spacer(Modifier.weight(1f))
                Text("${draft.length}/300", color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }

    private fun askTag() {
        if (editing) send(null)
        else {
            number = progress.takeIf { it > 0 }?.toString().orEmpty()
            prompt = "tag"
        }
    }

    private fun send(tag: Int?) {
        if (posting || draft.isBlank() || CommentsAPI.isBanned || !CommentsAPI.commentsEnabled) return
        val message = if (spoiler) "||$draft||" else draft
        val parent = target
        val edit = editing
        val id = mediaId
        posting = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    if (edit && parent != null) {
                        if (CommentsAPI.editComment(parent.commentId, message)) parent.copy(content = message) else null
                    } else CommentsAPI.comment(id, parent?.commentId, message, tag)
                }
                if (result == null) snackString(getString(R.string.media_comments_failed))
                else {
                    if (edit) replace(result)
                    else if (parent != null) {
                        val key = parent.commentId
                        if (replies[key] == null && (parent.replyCount ?: 0) > 0) moreReplies[key] = true
                        replies[key] = (listOf(result) + replies[key].orEmpty()).distinctBy { it.commentId }
                        expanded[key] = true
                    } else if (roots.none { it.commentId == result.commentId }) roots.add(0, result)
                    draft = ""
                    target = null
                    editing = false
                    spoiler = false
                }
            } finally { posting = false }
        }
    }

    @Composable
    private fun Prompts() {
        confirm?.let { (action, comment) ->
            val message = when (action) {
                R.string.delete_comment -> R.string.delete_comment_confirm
                R.string.ban_user -> R.string.ban_user_confirm
                else -> R.string.report_comment_confirm
            }
            AlertDialog(onDismissRequest = { confirm = null },
                title = { Text(stringResource(action)) }, text = { Text(stringResource(message)) },
                confirmButton = { TextButton(onClick = { confirm = null; moderate(action, comment) }) { Text(stringResource(action)) } },
                dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } })
        }
        when (prompt) {
            "consent" -> AlertDialog(onDismissRequest = { prompt = ""; host.leaveCommentsTab() },
                title = { Text(stringResource(R.string.comments_consent_title)) },
                text = { Text(stringResource(R.string.comments_consent_message), Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = {
                    TextButton(onClick = {
                        PrefManager.setVal(PrefName.CommentsEnabled, 1)
                        consent = 1
                        prompt = ""
                        load()
                    }) { Text(stringResource(R.string.comments_consent_accept)) }
                }, dismissButton = {
                    TextButton(onClick = {
                        PrefManager.setVal(PrefName.CommentsEnabled, 2)
                        consent = 2
                        prompt = ""
                        host.removeCommentsTab()
                    }) { Text(stringResource(R.string.comments_consent_decline)) }
                })
            "rules" -> AlertDialog(onDismissRequest = { prompt = "" },
                title = { Text(stringResource(R.string.media_comment_rules)) },
                text = { Text(rules, Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = {
                    TextButton(onClick = {
                        prompt = ""
                        PrefManager.setVal(PrefName.FirstComment, false)
                        askTag()
                    }) { Text(stringResource(R.string.media_understand)) }
                }, dismissButton = { TextButton(onClick = { prompt = "" }) { Text(stringResource(R.string.cancel)) } })
            "filter", "tag" -> {
                val filtering = prompt == "filter"
                val value = number.toIntOrNull()
                val valid = number.isEmpty() || value != null && value > 0 && (total == null || total!! <= 0 || value <= total!!)
                AlertDialog(onDismissRequest = { prompt = "" },
                    title = { Text(stringResource(if (filtering) R.string.filter else R.string.media_optional_tag)) },
                    text = {
                        OutlinedTextField(value = number, onValueChange = { number = it.filter(Char::isDigit) },
                            isError = !valid, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text(stringResource(if (isAnime) R.string.details_episodes else R.string.details_chapters) +
                                (total?.let { " (1\u2013$it)" } ?: "")) })
                    }, confirmButton = {
                        TextButton(enabled = valid, onClick = {
                            prompt = ""
                            if (filtering) {
                                filterTag = value
                                thread = -1
                                load()
                            } else send(value)
                        }) { Text(stringResource(if (filtering) R.string.ok else R.string.media_send)) }
                    }, dismissButton = {
                        Row {
                            if (!filtering) TextButton(onClick = { prompt = ""; send(null) }) { Text(stringResource(R.string.media_no_tag)) }
                            TextButton(onClick = { prompt = "" }) { Text(stringResource(R.string.cancel)) }
                        }
                    })
            }
        }
    }
}
