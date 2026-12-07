package nox.kiwami.parsers

import android.content.Context
import nox.kiwami.FileUrl
import nox.kiwami.currContext
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.snackString
import nox.kiwami.util.Logger
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster.Companion.NO_HOSTER_LIST
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.copyFrom
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.network.interceptor.CloudflareBypassException
import eu.kanade.tachiyomi.source.anime.getPreferenceKey
import eu.kanade.tachiyomi.source.model.copyFrom
import eu.kanade.tachiyomi.util.lang.awaitSingle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class DynamicAnimeParser(extension: AnimeExtension.Installed) : AnimeParser() {
    val extension: AnimeExtension.Installed
    var sourceLanguage = 0
        set(value) {
            field = if (extension.sources.isNotEmpty()) {
                value.coerceIn(0, extension.sources.size - 1)
            } else {
                0
            }
        }

    init {
        this.extension = extension
    }

    override val name = extension.name
    override val saveName = extension.name
    override val hostUrl =
        (extension.sources.firstOrNull() as? AnimeHttpSource)?.baseUrl ?: extension.sources.firstOrNull()?.name ?: ""
    override val isNSFW = extension.isNsfw
    override val icon = extension.icon

    private var userSelectDub: Boolean? = null

    override var selectDub: Boolean
        get() = userSelectDub ?: getDub()
        set(value) {
            userSelectDub = value
            setDub(value)
        }

    private val isDubAvailableCache = mutableMapOf<Int, Boolean>()

    private fun getDub(): Boolean {
        val configurableSource = extension.sources.getOrNull(sourceLanguage) as? ConfigurableAnimeSource
            ?: return false
        currContext()?.let { context ->
            val sharedPreferences =
                context.getSharedPreferences(
                    configurableSource.getPreferenceKey(),
                    Context.MODE_PRIVATE
                )
            sharedPreferences.all.filterValues { MediaNameAdapter.getSubDub(it.toString()) != MediaNameAdapter.SubDubType.NULL }
                .forEach { value ->
                    return when (MediaNameAdapter.getSubDub(value.value.toString())) {
                        MediaNameAdapter.SubDubType.SUB -> false
                        MediaNameAdapter.SubDubType.DUB -> true
                        MediaNameAdapter.SubDubType.NULL -> false
                    }
                }
        }
        return false
    }

    // Sources that publish dubs as separate entries are handled by remapping which
    // entry backs the title; ones that keep every dub inside a single entry can only
    // be steered through their own preference. setSubDub is anchored, so only whole
    // "sub"/"dub" values match and every other preference is left alone.
    private fun setDub(setDub: Boolean) {
        val configurableSource = extension.sources.getOrNull(sourceLanguage) as? ConfigurableAnimeSource
            ?: return
        val context = currContext() ?: return
        val target = if (setDub) MediaNameAdapter.SubDubType.DUB else MediaNameAdapter.SubDubType.SUB
        val preferences = context.getSharedPreferences(
            configurableSource.getPreferenceKey(),
            Context.MODE_PRIVATE
        )
        isDubAvailableCache.clear()
        preferences.all.forEach { (key, value) ->
            if (value !is String) return@forEach
            val replacement = MediaNameAdapter.setSubDub(value, target) ?: return@forEach
            if (replacement == value) return@forEach
            preferences.edit().putString(key, replacement).apply()
            Logger.log("setDub: $key -> $replacement")
        }
    }

    override fun isDubAvailableSeparately(sourceLang: Int?): Boolean {
        val targetLang = (sourceLang ?: sourceLanguage).coerceAtLeast(0)
        isDubAvailableCache[targetLang]?.let { return it }
        val configurableSource = extension.sources.getOrNull(targetLang) as? ConfigurableAnimeSource
            ?: return false
        currContext()?.let { context ->
            val sharedPreferences =
                context.getSharedPreferences(
                    configurableSource.getPreferenceKey(),
                    Context.MODE_PRIVATE
                )
            val available = sharedPreferences.all.any { (_, value) ->
                MediaNameAdapter.setSubDub(
                    value.toString(),
                    MediaNameAdapter.SubDubType.NULL
                ) != null
            }
            isDubAvailableCache[targetLang] = available
            return available
        }
        return false
    }


    override suspend fun loadEpisodes(
        animeLink: String,
        extra: Map<String, String>?,
        sAnime: SAnime
    ): List<Episode> = withContext(Dispatchers.IO) {
        val source = (extension.sources.getOrNull(sourceLanguage)
            ?: extension.sources.firstOrNull()) as? AnimeSource
            ?: return@withContext emptyList()
        try {
            val networkAnime = runCatching {
                source.getAnimeDetails(sAnime)
            }.getOrNull()
            if (networkAnime != null) {
                runCatching {
                    sAnime.copyFrom(networkAnime)
                }
            }
            val seasons = runCatching {
                source.getSeasonListCompat(sAnime)
            }.getOrNull()

            val res = if (!seasons.isNullOrEmpty()) {
                val semaphore = Semaphore(3)
                val allEpisodes = coroutineScope {
                    seasons.map { season ->
                        async {
                            semaphore.withPermit {
                                val seasonAnime = runCatching {
                                    if (source is AnimeHttpSource) source.getAnimeDetails(season) else season
                                }.getOrDefault(season)
                                val seasonEpisodes = runCatching {
                                    source.getEpisodeListCompat(seasonAnime)
                                }.getOrDefault(emptyList())
                                seasonEpisodes.forEach { ep ->
                                    if (ep.scanlator.isNullOrBlank()) {
                                        ep.scanlator = seasonAnime.title.ifBlank { null } ?: season.title
                                    }
                                }
                                seasonEpisodes
                            }
                        }
                    }.awaitAll().flatten()
                }
                if (allEpisodes.isEmpty()) {
                    source.getEpisodeListCompat(sAnime)
                } else {
                    allEpisodes
                }
            } else {
                source.getEpisodeListCompat(sAnime)
            }



            if (res.isEmpty()) return@withContext emptyList()

            res.forEach { ep ->
                val normalizedName = ep.name.replace('\\', '/')
                if (normalizedName.contains('/')) {
                    val parts = normalizedName.split('/').filter { it.isNotBlank() }
                    if (parts.size > 1) {
                        if (ep.scanlator.isNullOrBlank()) {
                            ep.scanlator = parts.dropLast(1).joinToString(" / ")
                        }
                        ep.name = parts.last()
                    }
                }
                val detected = MediaNameAdapter.findEpisodeNumber(ep.name)
                    ?: MediaNameAdapter.findEpisodeNumber(ep.url)
                if (detected != null && (ep.episode_number <= 0f || ep.episode_number == -1f)) {
                    ep.episode_number = detected
                }
            }

            val sortedEpisodes = if (res.all { it.episode_number > 0f }) {
                res.sortedBy { it.episode_number }
            } else if (res[0].episode_number == -1f) {
                val sortedByStringNumber = res.sortedBy {
                    val number = it.episode_number.takeIf { n -> n > 0f }
                        ?: MediaNameAdapter.findEpisodeNumber(it.name)
                        ?: MediaNameAdapter.findEpisodeNumber(it.url)
                        ?: Float.MAX_VALUE
                    it.episode_number = number
                    number
                }
                var incrementingNumber = 1f
                sortedByStringNumber.map {
                    if (it.episode_number == Float.MAX_VALUE) {
                        it.episode_number = incrementingNumber++
                    }
                    it
                }
            } else if (episodesAreIncrementing(res)) {
                res.sortedBy { it.episode_number }
            } else {
                var episodeCounter = 1f
                val seasonGroups = res.groupBy { MediaNameAdapter.findSeasonNumber(it.name) ?: 0 }
                seasonGroups.keys.sortedBy { it }.flatMap { season ->
                    seasonGroups[season]?.sortedBy { it.episode_number }?.map { episode ->
                        if (episode.episode_number <= 0f) {
                            val potentialNumber = MediaNameAdapter.findEpisodeNumber(episode.name)
                                ?: MediaNameAdapter.findEpisodeNumber(episode.url)
                            if (potentialNumber != null) {
                                episode.episode_number = potentialNumber
                            } else {
                                episode.episode_number = episodeCounter
                            }
                            episodeCounter++
                        }
                        episode
                    } ?: emptyList()
                }
            }
            return@withContext sortedEpisodes.map { sEpisodeToEpisode(it) }
        } catch (e: Exception) {
            Logger.log("Exception: $e")
        }
        return@withContext emptyList()
    }

    private fun episodesAreIncrementing(episodes: List<SEpisode>): Boolean {
        val sortedEpisodes = episodes.sortedBy { it.episode_number }
        val takenNumbers = mutableListOf<Float>()
        sortedEpisodes.forEach {
            if (it.episode_number !in takenNumbers) {
                takenNumbers.add(it.episode_number)
            } else {
                return false
            }
        }
        return true
    }
    override suspend fun loadVideoServers(
        episodeLink: String,
        extra: Map<String, String>?,
        sEpisode: SEpisode
    ): List<VideoServer> = withContext(Dispatchers.IO) {
        val source = (extension.sources.getOrNull(sourceLanguage)
            ?: extension.sources.firstOrNull()) as? AnimeSource ?: return@withContext emptyList()

        return@withContext try {
            val videos = getVideoList(source, sEpisode)

            videos.map { videoToVideoServer(it) }
        } catch (e: Exception) {
            Logger.log("Exception occurred: ${e.message}")
            emptyList()
        }
    }
    suspend fun getVideoList(
        source: AnimeSource,
        episode: SEpisode
    ): List<Video> = withContext(Dispatchers.IO) {
        val hosters = runCatching {
            source.getHosterList(episode)
        }.getOrElse { emptyList() }

        // If hosters exist (lib 16), don't call deprecated getVideoList(episode) which throws
        val directVideos = if (hosters.isEmpty()) {
            runCatching {
                source.getVideoList(episode)
            }.getOrElse { emptyList() }
        } else {
            emptyList()
        }

        val sortedHosters = runCatching {
            if (source is AnimeHttpSource) source.run { hosters.sortHosters() } else hosters
        }.getOrElse { hosters }

        // Filter out lazy hosters from initial extraction; if all are lazy, prioritize the first (preferred) hoster
        val activeHosters = sortedHosters.filterNot { it.lazy }
        val hostersToFetch = if (activeHosters.isEmpty() && sortedHosters.isNotEmpty()) {
            listOf(sortedHosters.first())
        } else {
            activeHosters
        }

        val hosterVideos = if (hostersToFetch.isNotEmpty()) {
            coroutineScope {
                hostersToFetch.map { hoster ->
                    async(Dispatchers.IO) {
                        val videos = when {
                            !hoster.videoList.isNullOrEmpty() -> hoster.videoList
                            else -> runCatching {
                                source.getVideoList(hoster)
                            }.getOrElse { emptyList() }
                        }

                        videos.map { video ->
                            val resolved = resolveVideo(source, video)
                            val title = if (
                                hoster.hosterName.isBlank() ||
                                hoster.hosterName == NO_HOSTER_LIST
                            ) {
                                resolved.videoTitle
                            } else {
                                "${hoster.hosterName} - ${resolved.videoTitle}"
                            }

                            resolved.copy(
                                videoTitle = title,
                                initialized = true
                            )
                        }
                    }
                }.awaitAll().flatten()
            }
        } else {
            emptyList()
        }

        val resolvedDirect = if (directVideos.isNotEmpty()) {
            coroutineScope {
                directVideos.map {
                    async(Dispatchers.IO) {
                        resolveVideo(source, it)
                    }
                }.awaitAll()
            }
        } else {
            emptyList()
        }

        val allVideos = (resolvedDirect + hosterVideos)
            .distinctBy {
                if (it.videoUrl.isNotBlank() && it.videoUrl != "null") it.videoUrl
                else if (it.url.isNotBlank() && it.url != "null") it.url
                else it.videoTitle
            }
            .filter { (it.videoUrl.isNotBlank() && it.videoUrl != "null") || (it.url.isNotBlank() && it.url != "null") }

        return@withContext runCatching {
            if (source is AnimeHttpSource) source.run { allVideos.sortVideos() } else allVideos
        }.getOrElse { allVideos }
    }

    private suspend fun resolveVideo(
        source: AnimeSource,
        video: Video
    ): Video = withContext(Dispatchers.IO) {
        if (video.initialized && video.videoUrl.isNotEmpty() && video.videoUrl != "null") {
            return@withContext video
        }

        // 1. Modern lib 16 API: call resolveVideo directly (avoids throwing UnsupportedOperationException from getVideoUrl)
        val resolved = runCatching {
            if (source is AnimeHttpSource) source.resolveVideo(video) else null
        }.getOrNull()

        if (resolved != null && resolved.videoUrl.isNotBlank() && resolved.videoUrl != "null") {
            return@withContext resolved
        }

        // 2. Legacy fallback for old sources: only call getVideoUrl if resolveVideo returned null and url is blank
        if (video.videoUrl == "null" || video.videoUrl.isEmpty()) {
            val newUrl = runCatching {
                if (source is AnimeHttpSource) source.getVideoUrl(video) else null
            }.getOrNull()

            if (!newUrl.isNullOrEmpty() && newUrl != "null") {
                return@withContext video.copy(videoUrl = newUrl, initialized = true)
            }
        }

        return@withContext video
    }


    override suspend fun getVideoExtractor(server: VideoServer): VideoExtractor {
        return VideoServerPassthrough(server)
    }

    override suspend fun search(query: String): List<ShowResponse> {
        val source = (extension.sources.getOrNull(sourceLanguage)
            ?: extension.sources.firstOrNull()) as? AnimeCatalogueSource
            ?: return emptyList()
        return try {
            val res = try {
                source.getSearchAnime(1, query, source.getFilterList())
            } catch (e: UnsupportedOperationException) {
                source.fetchSearchAnime(1, query, source.getFilterList()).awaitSingle()
            } catch (e: NoSuchMethodError) {
                source.fetchSearchAnime(1, query, source.getFilterList()).awaitSingle()
            }

            Logger.log("query: $query")
            convertAnimesPageToShowResponse(res)
        } catch (e: CloudflareBypassException) {
            Logger.log("Exception in search: $e")
            Logger.log(e)
            withContext(Dispatchers.Main) {
                snackString("Failed to bypass Cloudflare")
            }
            emptyList()
        } catch (e: Exception) {
            Logger.log("General exception in search: $e")
            Logger.log(e)
            emptyList()
        }
    }


    private fun convertAnimesPageToShowResponse(animesPage: AnimesPage): List<ShowResponse> {
        return animesPage.animes.map { sAnime ->
            val name = sAnime.title
            val link = sAnime.url
            val coverUrl = sAnime.thumbnail_url ?: ""

            ShowResponse(name, link, coverUrl, sAnime)
        }
    }

    private fun sEpisodeToEpisode(sEpisode: SEpisode): Episode {
        val episodeNumberInt =
            if (sEpisode.episode_number % 1 == 0f) {
                sEpisode.episode_number.toInt()
            } else {
                sEpisode.episode_number
            }
        return Episode(
            if (episodeNumberInt.toInt() != -1) {
                if (sEpisode.episode_number % 1 == 0f) {
                    episodeNumberInt.toInt().toString()
                } else {
                    sEpisode.episode_number.toString()
                }
            } else {
                sEpisode.name
            },
            sEpisode.url,
            sEpisode.name,
            null,
            null,
            false,
            null,
            sEpisode
        )
    }

    private fun videoToVideoServer(video: Video): VideoServer {
        val targetUrl = video.videoUrl.takeIf { it.isNotBlank() && it != "null" }
            ?: video.url.takeIf { it.isNotBlank() && it != "null" }
            ?: ""
        val headersMap = video.headers?.toMultimap()?.mapValues { it.value.joinToString() } ?: mapOf()
        return VideoServer(
            video.videoTitle.ifBlank { video.quality },
            FileUrl(targetUrl, headersMap),
            null,
            video
        )
    }
}

private suspend fun AnimeSource.getEpisodeListCompat(anime: SAnime): List<SEpisode> {
    return try {
        getAnimeEpisodeUpdate(anime, emptyList(), fetchDetails = false, fetchEpisodes = true).episodes
    } catch (e: UnsupportedOperationException) {
        runCatching { getEpisodeList(anime) }.getOrDefault(emptyList())
    } catch (e: NoSuchMethodError) {
        runCatching { getEpisodeList(anime) }.getOrDefault(emptyList())
    } catch (e: AbstractMethodError) {
        runCatching { getEpisodeList(anime) }.getOrDefault(emptyList())
    } catch (e: NotImplementedError) {
        runCatching { getEpisodeList(anime) }.getOrDefault(emptyList())
    } catch (_: Throwable) {
        runCatching { getEpisodeList(anime) }.getOrDefault(emptyList())
    }
}

private suspend fun AnimeSource.getSeasonListCompat(anime: SAnime): List<SAnime> {
    return try {
        getAnimeSeasonUpdate(anime, emptyList(), fetchDetails = false, fetchSeasons = true).seasons
    } catch (e: UnsupportedOperationException) {
        runCatching { getSeasonList(anime) }.getOrDefault(emptyList())
    } catch (e: NoSuchMethodError) {
        runCatching { getSeasonList(anime) }.getOrDefault(emptyList())
    } catch (e: AbstractMethodError) {
        runCatching { getSeasonList(anime) }.getOrDefault(emptyList())
    } catch (e: NotImplementedError) {
        runCatching { getSeasonList(anime) }.getOrDefault(emptyList())
    } catch (_: Throwable) {
        runCatching { getSeasonList(anime) }.getOrDefault(emptyList())
    }
}
