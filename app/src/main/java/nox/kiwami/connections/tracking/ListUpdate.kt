package nox.kiwami.connections.tracking

import nox.kiwami.connections.anilist.api.FuzzyDate

data class ListUpdate(
    val mediaId: Int,
    val progress: Int? = null,
    val progressVolumes: Int? = null,
    val scoreRaw: Int? = null,
    val repeat: Int? = null,
    val notes: String? = null,
    val status: String? = null,
    val isPrivate: Boolean? = null,
    val priority: Int? = null,
    val hiddenFromStatusLists: Boolean? = null,
    val startedAt: FuzzyDate? = null,
    val completedAt: FuzzyDate? = null,
    val customList: List<String>? = null,
    val advancedScores: List<Double>? = null,
    val isAnime: Boolean? = null
)
