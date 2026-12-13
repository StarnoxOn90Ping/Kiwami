package nox.kiwami.connections.links

data class LinkSubject(
    val anilistId: Int,
    val isAnime: Boolean,
    val idMal: Int?,
    val format: String?,
    val year: Int?,
    val count: Int?,
    val titles: List<String>,
    val cover: String? = null
)

data class LinkCandidate(
    val remoteId: Int,
    val title: String,
    val altTitles: List<String>,
    val mediaType: String?,
    val year: Int?,
    val count: Int?,
    val cover: String? = null
)

data class MatchScore(
    val score: Int,
    val yearConflict: Boolean
)
