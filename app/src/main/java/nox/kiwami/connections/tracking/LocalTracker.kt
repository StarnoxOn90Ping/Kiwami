package nox.kiwami.connections.tracking

import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.connections.links.LinkSubjectLoader
import nox.kiwami.connections.local.LocalListEntry
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.util.Logger

object LocalTracker : Tracker {
    override val id = "local"

    override suspend fun saveEntry(update: ListUpdate) {
        if (!TrackerAccounts.localActive) return
        try {
            val dao = LinkDatabase.get().localList()
            val existing = dao.get(update.mediaId)
            val isAnime = update.isAnime
                ?: existing?.isAnime
                ?: LinkSubjectLoader.load(update.mediaId)?.isAnime
                ?: return
            dao.upsert(
                LocalListEntry(
                    anilistId = update.mediaId,
                    isAnime = isAnime,
                    status = update.status ?: existing?.status,
                    progress = update.progress ?: existing?.progress,
                    progressVolumes = update.progressVolumes ?: existing?.progressVolumes,
                    score = update.scoreRaw ?: existing?.score,
                    repeat = update.repeat ?: existing?.repeat,
                    startedAt = if (update.startedAt != null) MalMapper.dateToMal(update.startedAt) else existing?.startedAt,
                    completedAt = if (update.completedAt != null) MalMapper.dateToMal(update.completedAt) else existing?.completedAt,
                    updatedAt = System.currentTimeMillis() / 1000
                )
            )
        } catch (e: Exception) {
            Logger.log(e)
        }
    }
}
