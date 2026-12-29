package nox.kiwami.media.user

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.home.HomeEntry
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.Logger

internal class LibraryGroup(val name: String, val entries: List<HomeEntry>)

internal class LibrarySnapshot(
    val groups: List<LibraryGroup>,
    val genres: List<String>,
    val tags: List<String>
)

internal class LibraryCache : ViewModel() {
    private class Record(val user: Int, val sort: String, val time: Long, val data: LibrarySnapshot)
    private val recent = mutableMapOf<Boolean, Record>()

    fun read(anime: Boolean, user: Int, sort: String): LibrarySnapshot? =
        recent[anime]?.takeIf {
            it.user == user && user > 0 && user == Anilist.userid && Anilist.token != null &&
                it.sort == sort && SystemClock.elapsedRealtime() - it.time < 60_000L
        }?.data

    fun keep(anime: Boolean, user: Int, sort: String, data: LibrarySnapshot) {
        if (user > 0 && user == Anilist.userid && Anilist.token != null &&
            data.groups.sumOf { it.entries.size } in 1..3000) {
            recent[anime] = Record(user, sort, SystemClock.elapsedRealtime(), data)
        } else recent.remove(anime)
    }

    fun clearSnapshots() = recent.clear()
}

internal class ListViewModel : ViewModel() {
    var groups by mutableStateOf<List<LibraryGroup>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var genre by mutableStateOf<String?>(null)
        private set
    var tag by mutableStateOf<String?>(null)
        private set
    private var data by mutableStateOf<LibrarySnapshot?>(null)
    val genres get() = data?.genres.orEmpty()
    val tags get() = data?.tags.orEmpty()
    private var request: Job? = null
    private var filtering: Job? = null

    fun refresh(anime: Boolean, user: Int, cache: LibraryCache, order: String? = null) {
        request?.cancel()
        val key = if (anime) PrefName.AnimeListSortOrder else PrefName.MangaListSortOrder
        if (order != null) PrefManager.setVal(key, order)
        val sort = PrefManager.getVal<String>(key)
        if (data == null) cache.read(anime, user, sort)?.let { publish(it) }
        busy = true
        failed = false
        request = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val lists = Anilist.query.getMediaLists(anime, user, sort)
                    ensureActive()
                    val genres = sortedSetOf<String>()
                    val tags = sortedSetOf<String>()
                    val indexed = HashSet<Int>()
                    val rows = lists.map { (name, list) ->
                        ensureActive()
                        val seen = HashMap<Int, Int>()
                        LibraryGroup(name, list.map { media ->
                            if (media.id <= 0 || indexed.add(media.id)) {
                                genres.addAll(media.genres)
                                tags.addAll(media.tags)
                            }
                            val n = seen[media.id] ?: 0
                            seen[media.id] = n + 1
                            HomeEntry((media.id.toLong() shl 32) or n.toLong(), media)
                        })
                    }
                    if (genres.isEmpty()) genres.addAll(PrefManager.getVal<Set<String>>(PrefName.GenresList))
                    LibrarySnapshot(rows, genres.toList(), tags.toList())
                }
                cache.keep(anime, user, sort, result)
                publish(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.log(e)
                failed = true
            } finally {
                if (isActive) busy = false
            }
        }
    }

    private fun publish(snapshot: LibrarySnapshot) {
        data = snapshot
        update()
    }

    fun update(text: String = query, byGenre: String? = genre, byTag: String? = tag) {
        val typing = text != query
        query = text
        genre = byGenre
        tag = byTag
        filtering?.cancel()
        val source = data?.groups ?: return
        if (text.isBlank() && byGenre == null && byTag == null) {
            groups = source
            return
        }
        filtering = viewModelScope.launch {
            if (typing) delay(120)
            groups = withContext(Dispatchers.Default) {
                source.map { group ->
                    ensureActive()
                    LibraryGroup(group.name, group.entries.filter {
                        val m = it.media
                        (byGenre == null || byGenre in m.genres) && (byTag == null || byTag in m.tags) &&
                            (text.isBlank() || m.name?.contains(text, true) == true ||
                                m.nameRomaji.contains(text, true) || m.userPreferredName.contains(text, true) ||
                                m.synonyms.any { alias -> alias.contains(text, true) })
                    })
                }
            }
        }
    }
}
