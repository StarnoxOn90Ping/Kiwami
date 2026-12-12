package nox.kiwami.connections.listimport

import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.links.LinkCandidate
import nox.kiwami.connections.links.LinkSubject

data class ListEntry(
    val isAnime: Boolean,
    val anilistId: Int?,
    val malId: Int?,
    val title: String,
    val status: String?,
    val progress: Int,
    val volumes: Int,
    val scoreRaw: Int,
    val repeat: Int,
    val startedAt: FuzzyDate?,
    val completedAt: FuzzyDate?,
    val updatedAt: Long?,
    val subject: LinkSubject? = null,
    val candidate: LinkCandidate? = null
)
