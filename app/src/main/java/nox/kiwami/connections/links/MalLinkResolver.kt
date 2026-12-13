package nox.kiwami.connections.links

import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.mal.MalMedia
import nox.kiwami.connections.mal.MalResult
import nox.kiwami.connections.tracking.MalTracker

object MalLinkResolver : LinkResolver {
    private const val MAX_QUERIES = 2
    private const val MIN_QUERY_LENGTH = 3
    private const val MAX_QUERY_LENGTH = 64

    override val trackerId = MalTracker.id

    override suspend fun resolve(subject: LinkSubject): LinkResolution {
        val idMal = subject.idMal
        if (idMal != null) {
            when (val result = MalApi.getMedia(idMal, subject.isAnime)) {
                is MalResult.Success -> {
                    val candidate = result.value.toCandidate(subject.isAnime)
                    val match = LinkMatcher.score(subject, candidate)
                    return LinkResolution.Found(
                        ResolvedLink(
                            state = LinkMatcher.stateForIdMal(match),
                            source = LinkSource.IdMal,
                            remoteId = candidate.remoteId,
                            remoteTitle = candidate.title,
                            confidence = match.score,
                            remoteCover = candidate.cover
                        )
                    )
                }

                is MalResult.Failure ->
                    if (result.code != 404) return LinkResolution.Unavailable(result.code)
            }
        }
        return searchByTitle(subject)
    }

    override suspend fun describe(subject: LinkSubject, remoteId: Int): LinkResolution =
        when (val result = MalApi.getMedia(remoteId, subject.isAnime)) {
            is MalResult.Success -> {
                val candidate = result.value.toCandidate(subject.isAnime)
                LinkResolution.Found(
                    ResolvedLink(
                        state = LinkState.Matched,
                        source = LinkSource.Manual,
                        remoteId = candidate.remoteId,
                        remoteTitle = candidate.title,
                        confidence = LinkMatcher.score(subject, candidate).score,
                        remoteCover = candidate.cover
                    )
                )
            }

            is MalResult.Failure -> LinkResolution.Unavailable(result.code)
        }

    override suspend fun candidates(query: String, isAnime: Boolean): List<LinkCandidate>? {
        val trimmed = query.trim().take(MAX_QUERY_LENGTH)
        if (trimmed.length < MIN_QUERY_LENGTH) return emptyList()
        return when (val result = MalApi.search(trimmed, isAnime, limit = 15)) {
            is MalResult.Success -> result.value.map { it.node.toCandidate(isAnime) }
            is MalResult.Failure -> null
        }
    }

    override fun parseRemoteId(input: String): Int? =
        Regex("myanimelist\\.net/(?:anime|manga)/(\\d+)").find(input)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: input.trim().toIntOrNull()

    override fun pageUrl(remoteId: Int, isAnime: Boolean): String =
        "https://myanimelist.net/${if (isAnime) "anime" else "manga"}/$remoteId"

    private suspend fun searchByTitle(subject: LinkSubject): LinkResolution {
        val queries = subject.titles
            .map { it.trim().take(MAX_QUERY_LENGTH) }
            .filter { it.length >= MIN_QUERY_LENGTH }
            .distinctBy { LinkMatcher.normalize(it) }
            .take(MAX_QUERIES)

        val candidates = LinkedHashMap<Int, LinkCandidate>()
        for (query in queries) {
            when (val result = MalApi.search(query, subject.isAnime)) {
                is MalResult.Success -> result.value.forEach { item ->
                    candidates.putIfAbsent(item.node.id, item.node.toCandidate(subject.isAnime))
                }

                is MalResult.Failure ->
                    if (candidates.isEmpty()) return LinkResolution.Unavailable(result.code)
            }
        }

        val best = candidates.values
            .map { it to LinkMatcher.score(subject, it) }
            .maxByOrNull { it.second.score }

        if (best != null && LinkMatcher.isSearchAcceptable(best.second)) {
            return LinkResolution.Found(
                ResolvedLink(
                    state = LinkState.Doubtful,
                    source = LinkSource.Search,
                    remoteId = best.first.remoteId,
                    remoteTitle = best.first.title,
                    confidence = best.second.score,
                    remoteCover = best.first.cover
                )
            )
        }
        return LinkResolution.Found(
            ResolvedLink(
                state = LinkState.Mismatch,
                source = LinkSource.Search,
                remoteId = null,
                remoteTitle = null,
                confidence = best?.second?.score ?: 0
            )
        )
    }

    fun candidateOf(media: MalMedia, isAnime: Boolean): LinkCandidate = media.toCandidate(isAnime)

    private fun MalMedia.toCandidate(isAnime: Boolean): LinkCandidate = LinkCandidate(
        remoteId = id,
        title = title,
        altTitles = listOfNotNull(alternativeTitles?.en, alternativeTitles?.ja) +
            alternativeTitles?.synonyms.orEmpty(),
        mediaType = mediaType,
        year = startDate?.take(4)?.toIntOrNull(),
        count = (if (isAnime) numEpisodes else numChapters).takeIf { it > 0 },
        cover = mainPicture?.large ?: mainPicture?.medium
    )
}
