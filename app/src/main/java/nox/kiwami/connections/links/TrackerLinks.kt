package nox.kiwami.connections.links

object TrackerLinks {
    private const val TTL_MATCHED_MS = 30L * 24 * 60 * 60 * 1000
    private const val TTL_UNSETTLED_MS = 24L * 60 * 60 * 1000

    private val resolvers: Map<String, LinkResolver> =
        listOf<LinkResolver>(MalLinkResolver).associateBy { it.trackerId }

    private val dao get() = LinkDatabase.get().links()

    suspend fun get(trackerId: String, anilistId: Int): TrackerLink? =
        dao.get(trackerId, anilistId)

    fun observe(trackerId: String, anilistId: Int) = dao.observe(trackerId, anilistId)

    suspend fun resolve(
        trackerId: String,
        subject: LinkSubject,
        force: Boolean = false
    ): TrackerLink? {
        val existing = dao.get(trackerId, subject.anilistId)
        if (existing != null && isPinned(existing)) return existing
        if (existing != null && !force && !isStale(existing)) return existing
        val resolver = resolvers[trackerId] ?: return existing
        return when (val resolution = resolver.resolve(subject)) {
            LinkResolution.Unavailable -> existing
            is LinkResolution.Found -> fromResolved(trackerId, subject, resolution.link)
                .also { dao.upsert(it) }
        }
    }

    suspend fun needsCheck(trackerId: String, anilistId: Int): Boolean {
        val existing = dao.get(trackerId, anilistId) ?: return true
        return !isPinned(existing) && isStale(existing)
    }

    suspend fun candidates(trackerId: String, query: String, isAnime: Boolean): List<LinkCandidate>? =
        resolvers[trackerId]?.candidates(query, isAnime)

    fun parseRemoteId(trackerId: String, input: String): Int? =
        resolvers[trackerId]?.parseRemoteId(input)

    fun pageUrl(trackerId: String, remoteId: Int, isAnime: Boolean): String? =
        resolvers[trackerId]?.pageUrl(remoteId, isAnime)

    suspend fun linkManually(
        trackerId: String,
        subject: LinkSubject,
        remoteId: Int
    ): TrackerLink? {
        val resolver = resolvers[trackerId] ?: return null
        val resolution = resolver.describe(subject, remoteId)
        if (resolution !is LinkResolution.Found) return null
        return fromResolved(trackerId, subject, resolution.link)
            .copy(confirmed = true, syncEnabled = true)
            .also { dao.upsert(it) }
    }

    suspend fun confirm(trackerId: String, anilistId: Int): TrackerLink? {
        val existing = dao.get(trackerId, anilistId) ?: return null
        if (existing.remoteId == null) return null
        return existing.copy(state = LinkState.Matched, confirmed = true, syncEnabled = true)
            .also { dao.upsert(it) }
    }

    suspend fun skip(trackerId: String, anilistId: Int, isAnime: Boolean) {
        dao.upsert(
            TrackerLink(
                trackerId = trackerId,
                anilistId = anilistId,
                isAnime = isAnime,
                remoteId = null,
                remoteTitle = null,
                state = LinkState.Skipped,
                source = LinkSource.Manual,
                confidence = 0,
                syncEnabled = false,
                confirmed = true,
                checkedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setSyncEnabled(trackerId: String, anilistId: Int, enabled: Boolean) {
        val existing = dao.get(trackerId, anilistId) ?: return
        dao.upsert(existing.copy(syncEnabled = enabled))
    }

    suspend fun unlink(trackerId: String, anilistId: Int) = dao.delete(trackerId, anilistId)

    private fun isPinned(link: TrackerLink): Boolean =
        link.confirmed || link.source == LinkSource.Manual || link.state == LinkState.Skipped

    private fun isStale(link: TrackerLink): Boolean {
        val ttl = if (link.state == LinkState.Matched) TTL_MATCHED_MS else TTL_UNSETTLED_MS
        return System.currentTimeMillis() - link.checkedAt > ttl
    }

    private fun fromResolved(
        trackerId: String,
        subject: LinkSubject,
        resolved: ResolvedLink
    ): TrackerLink = TrackerLink(
        trackerId = trackerId,
        anilistId = subject.anilistId,
        isAnime = subject.isAnime,
        remoteId = resolved.remoteId,
        remoteTitle = resolved.remoteTitle,
        state = resolved.state,
        source = resolved.source,
        confidence = resolved.confidence,
        syncEnabled = resolved.state == LinkState.Matched ||
            (resolved.state == LinkState.Doubtful && resolved.source == LinkSource.IdMal),
        confirmed = false,
        checkedAt = System.currentTimeMillis()
    )
}
