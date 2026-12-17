package nox.kiwami.connections.listimport

import nox.kiwami.connections.links.LinkMatcher
import nox.kiwami.connections.links.LinkSource
import nox.kiwami.connections.links.LinkSubject
import nox.kiwami.connections.links.ResolvedLink
import nox.kiwami.connections.sync.SyncPayload

enum class ConflictPolicy { NewestWins, AniListWins, Skip }

enum class PushReason { Missing, AnilistNewer, AnilistWins }

data class ImportOptions(
    val policy: ConflictPolicy = ConflictPolicy.NewestWins,
    val addMissing: Boolean = true,
    val limit: Int? = null
)

data class PlannedLink(val subject: LinkSubject, val resolved: ResolvedLink)

data class PlannedPush(val entry: ListEntry, val reason: PushReason) {
    val payload: SyncPayload
        get() = SyncPayload(
            progress = entry.progress,
            progressVolumes = entry.volumes,
            scoreRaw = entry.scoreRaw,
            repeat = entry.repeat,
            status = entry.status,
            startedAt = entry.startedAt?.takeIf { it.year != null },
            completedAt = entry.completedAt?.takeIf { it.year != null },
            isAnime = entry.isAnime
        )
}

data class ImportPlan(
    val links: List<PlannedLink>,
    val pushes: List<PlannedPush>,
    val skippedMalNewer: Int,
    val skippedUnknownTime: Int,
    val trimmed: Int
)

object ListImportPlanner {
    fun build(comparison: ListComparison, options: ImportOptions): ImportPlan {
        val links = (comparison.same + comparison.differing).mapNotNull { pair ->
            val subject = pair.anilist.subject ?: return@mapNotNull null
            val candidate = pair.mal.candidate ?: return@mapNotNull null
            val match = LinkMatcher.score(subject, candidate)
            PlannedLink(
                subject,
                ResolvedLink(
                    state = LinkMatcher.stateForIdMal(match),
                    source = LinkSource.IdMal,
                    remoteId = candidate.remoteId,
                    remoteTitle = candidate.title,
                    confidence = match.score
                )
            )
        }

        val pushes = ArrayList<PlannedPush>()
        var skippedMalNewer = 0
        var skippedUnknownTime = 0
        comparison.differing.forEach { pair ->
            when (options.policy) {
                ConflictPolicy.Skip -> Unit
                ConflictPolicy.AniListWins ->
                    pushes += PlannedPush(pair.anilist, PushReason.AnilistWins)

                ConflictPolicy.NewestWins -> when (pair.newer) {
                    Newer.AniList -> pushes += PlannedPush(pair.anilist, PushReason.AnilistNewer)
                    Newer.Mal -> skippedMalNewer++
                    Newer.Unknown -> skippedUnknownTime++
                }
            }
        }
        if (options.addMissing) {
            comparison.onlyAnilist.forEach { pushes += PlannedPush(it, PushReason.Missing) }
        }

        val limit = options.limit
        val taken = if (limit != null) pushes.take(limit) else pushes
        return ImportPlan(
            links = links,
            pushes = taken,
            skippedMalNewer = skippedMalNewer,
            skippedUnknownTime = skippedUnknownTime,
            trimmed = pushes.size - taken.size
        )
    }
}
