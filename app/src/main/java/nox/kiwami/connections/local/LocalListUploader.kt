package nox.kiwami.connections.local

import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.tracking.TrackerHub

object LocalListUploader {
    suspend fun upload(): Int {
        val entries = LinkDatabase.get().localList().getAll()
        entries.forEach { entry ->
            TrackerHub.saveEntry(
                mediaID = entry.anilistId,
                progress = entry.progress,
                progressVolumes = entry.progressVolumes,
                score = entry.score,
                repeat = entry.repeat,
                status = entry.status,
                startedAt = MalMapper.dateFromMal(entry.startedAt),
                completedAt = MalMapper.dateFromMal(entry.completedAt),
                isAnime = entry.isAnime
            )
        }
        return entries.size
    }
}
