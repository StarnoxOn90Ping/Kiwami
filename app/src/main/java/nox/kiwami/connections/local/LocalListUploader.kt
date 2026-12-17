package nox.kiwami.connections.local

import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.links.LinkSubjectLoader
import nox.kiwami.connections.links.TrackerLinks
import nox.kiwami.connections.listimport.AnilistListLoader
import nox.kiwami.connections.listimport.ListEntry
import nox.kiwami.connections.listimport.MalListLoader
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.mal.MalResult
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.connections.tracking.TrackerHub

object LocalListUploader {
    suspend fun upload(): Int? {
        val entries = LinkDatabase.get().localList().getAll()
        val kinds = entries.map { it.isAnime }.distinct()
        val anilist = if (TrackerAccounts.anilistConnected) {
            kinds.associateWith { kind ->
                AnilistListLoader.load(kind)?.associateBy { it.anilistId } ?: return null
            }
        } else {
            null
        }
        val mal = if (TrackerAccounts.malConnected) {
            kinds.associateWith { kind ->
                val result = MalListLoader.load(kind) as? MalResult.Success ?: return null
                result.value.associateBy { it.malId }
            }
        } else {
            null
        }

        var uploaded = 0
        entries.forEach { entry ->
            var sent = false
            if (anilist != null) {
                val remote = anilist[entry.isAnime]?.get(entry.anilistId)
                sent = push(entry, remote, "anilist")
            }
            if (mal != null) {
                val remoteId = malIdOf(entry)
                if (remoteId != null) {
                    val remote = mal[entry.isAnime]?.get(remoteId)
                    if (push(entry, remote, MalTracker.id)) sent = true
                }
            }
            if (sent) uploaded++
        }
        return uploaded
    }

    private suspend fun malIdOf(entry: LocalListEntry): Int? {
        val link = TrackerLinks.get(MalTracker.id, entry.anilistId)
            ?: LinkSubjectLoader.load(entry.anilistId)?.let { TrackerLinks.resolve(MalTracker.id, it) }
        return link?.remoteId
    }

    private suspend fun push(entry: LocalListEntry, remote: ListEntry?, tracker: String): Boolean {
        if (remote != null && (entry.progress ?: 0) <= remote.progress) return false
        TrackerHub.saveEntry(
            mediaID = entry.anilistId,
            progress = entry.progress,
            progressVolumes = entry.progressVolumes?.takeIf { it > (remote?.volumes ?: 0) },
            score = entry.score?.takeIf { remote == null || remote.scoreRaw == 0 },
            repeat = entry.repeat?.takeIf { it > (remote?.repeat ?: 0) },
            status = entry.status,
            startedAt = MalMapper.dateFromMal(entry.startedAt)
                ?.takeIf { remote?.startedAt?.year == null },
            completedAt = MalMapper.dateFromMal(entry.completedAt)
                ?.takeIf { remote?.completedAt?.year == null },
            isAnime = entry.isAnime,
            only = tracker
        )
        return true
    }
}
