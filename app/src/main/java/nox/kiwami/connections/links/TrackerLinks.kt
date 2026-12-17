package nox.kiwami.connections.links

import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object TrackerLinks {
    private const val TTL_MATCHED_MS = 30L * 24 * 60 * 60 * 1000
    private const val DAY_MS = 24L * 60 * 60 * 1000

    private val resolvers: Map<String, LinkResolver> =
        listOf<LinkResolver>(MalLinkResolver).associateBy { it.trackerId }

    private val dao get() = LinkDatabase.get().links()

    suspend fun get(trackerId: String, anilistId: Int): TrackerLink? =
        dao.get(trackerId, anilistId)

    suspend fun remoteIdFor(trackerId: String, anilistId: Int, fallback: Int?): Int? {
        val link = dao.get(trackerId, anilistId) ?: return fallback
        if (link.state == LinkState.Skipped || link.state == LinkState.Mismatch) return null
        return link.remoteId
    }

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
            is LinkResolution.Unavailable -> {
                LinkCheckFailures.set(subject.anilistId, LinkCheckFailures.forCode(resolution.code))
                existing
            }

            is LinkResolution.Found -> {
                LinkCheckFailures.clear(subject.anilistId)
                fromResolved(trackerId, subject, resolution.link).also { dao.upsert(it) }
            }
        }
    }

    fun observeAll(trackerId: String) = dao.observeAll(trackerId)

    suspend fun confirmAllIdBacked(trackerId: String): Int = dao.confirmAllIdBacked(trackerId)

    suspend fun unsettled(trackerId: String): List<TrackerLink> =
        dao.getAll(trackerId).filter {
            (it.state == LinkState.Doubtful || it.state == LinkState.Mismatch) &&
                !it.confirmed && it.source != LinkSource.Manual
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

    suspend fun skip(trackerId: String, anilistId: Int, isAnime: Boolean, title: String? = null) {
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
                checkedAt = System.currentTimeMillis(),
                anilistTitle = title
            )
        )
    }

    suspend fun saveResolved(trackerId: String, subject: LinkSubject, resolved: ResolvedLink) {
        val existing = dao.get(trackerId, subject.anilistId)
        if (existing != null && isPinned(existing)) return
        dao.upsert(fromResolved(trackerId, subject, resolved))
    }

    suspend fun fillTitle(trackerId: String, anilistId: Int, title: String) {
        if (title.isBlank()) return
        val existing = dao.get(trackerId, anilistId) ?: return
        if (!existing.anilistTitle.isNullOrBlank()) return
        dao.upsert(existing.copy(anilistTitle = title))
    }

    suspend fun fillCover(trackerId: String, anilistId: Int) {
        val existing = dao.get(trackerId, anilistId) ?: return
        val remoteId = existing.remoteId ?: return
        if (existing.remoteCover != null) return
        val resolver = resolvers[trackerId] ?: return
        val subject = LinkSubject(
            anilistId, existing.isAnime, null, null, null, null,
            listOfNotNull(existing.anilistTitle)
        )
        val found = resolver.describe(subject, remoteId) as? LinkResolution.Found ?: return
        dao.upsert(existing.copy(remoteCover = found.link.remoteCover.orEmpty()))
    }

    suspend fun setSyncEnabled(trackerId: String, anilistId: Int, enabled: Boolean) {
        val existing = dao.get(trackerId, anilistId) ?: return
        dao.upsert(existing.copy(syncEnabled = enabled))
    }

    suspend fun unlink(trackerId: String, anilistId: Int) = dao.delete(trackerId, anilistId)

    suspend fun resetAll(trackerId: String) = dao.deleteAllFor(trackerId)

    private fun isPinned(link: TrackerLink): Boolean =
        link.confirmed || link.source == LinkSource.Manual || link.state == LinkState.Skipped

    private fun isStale(link: TrackerLink): Boolean {
        val ttl = if (link.state == LinkState.Matched) {
            TTL_MATCHED_MS
        } else {
            PrefManager.getVal<Int>(PrefName.MalRecheckDays) * DAY_MS
        }
        return System.currentTimeMillis() - link.checkedAt > ttl
    }

    private fun syncsAutomatically(resolved: ResolvedLink): Boolean {
        if (resolved.state == LinkState.Matched) return true
        if (resolved.state != LinkState.Doubtful) return false
        return when (PrefManager.getVal<Int>(PrefName.MalLinkStrictness)) {
            0 -> false
            2 -> true
            else -> resolved.source == LinkSource.IdMal
        }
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
        syncEnabled = syncsAutomatically(resolved),
        confirmed = false,
        checkedAt = System.currentTimeMillis(),
        anilistTitle = subject.titles.firstOrNull(),
        remoteCover = resolved.remoteCover
    )
}
