package nox.kiwami.connections.links

data class ResolvedLink(
    val state: LinkState,
    val source: LinkSource,
    val remoteId: Int?,
    val remoteTitle: String?,
    val confidence: Int
)

sealed interface LinkResolution {
    data class Found(val link: ResolvedLink) : LinkResolution
    data object Unavailable : LinkResolution
}

interface LinkResolver {
    val trackerId: String

    suspend fun resolve(subject: LinkSubject): LinkResolution

    suspend fun describe(subject: LinkSubject, remoteId: Int): LinkResolution
}
