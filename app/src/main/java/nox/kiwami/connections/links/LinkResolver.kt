package nox.kiwami.connections.links

data class ResolvedLink(
    val state: LinkState,
    val source: LinkSource,
    val remoteId: Int?,
    val remoteTitle: String?,
    val confidence: Int,
    val remoteCover: String? = null
)

sealed interface LinkResolution {
    data class Found(val link: ResolvedLink) : LinkResolution
    data class Unavailable(val code: Int? = null) : LinkResolution
}

interface LinkResolver {
    val trackerId: String

    suspend fun resolve(subject: LinkSubject): LinkResolution

    suspend fun describe(subject: LinkSubject, remoteId: Int): LinkResolution

    suspend fun candidates(query: String, isAnime: Boolean): List<LinkCandidate>?

    fun parseRemoteId(input: String): Int?

    fun pageUrl(remoteId: Int, isAnime: Boolean): String
}
