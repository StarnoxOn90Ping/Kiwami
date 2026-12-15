package nox.kiwami.media.images

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import nox.kiwami.client
import nox.kiwami.connections.links.LinkState
import nox.kiwami.connections.links.TrackerLinks
import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalResult
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.data.anime.IdMappers
import nox.kiwami.data.anime.TmdbService
import nox.kiwami.util.Logger

object ImageSourceResolver {
    private const val TTL_MS = 30L * 24 * 60 * 60 * 1000

    private val json = Json { ignoreUnknownKeys = true }

    private data class Fetched(val cover: String?, val banner: String?)

    suspend fun ensureResolved(
        anilistId: Int,
        isAnime: Boolean,
        format: String?,
        baseCover: String?,
        baseBanner: String?,
        malId: Int? = null
    ) {
        if (!ImageSources.isEnabled() || anilistId <= 0) return
        val wanted = LinkedHashSet<ImageSource>()
        collect(CustomMediaImages.Kind.COVER, baseCover.isNullOrBlank(), wanted)
        collect(CustomMediaImages.Kind.BANNER, baseBanner.isNullOrBlank(), wanted)
        val now = System.currentTimeMillis()
        for (source in wanted) {
            val existing = ImageSources.cached(anilistId, source)
            if (existing != null && now - existing.fetchedAt < TTL_MS) continue
            val fetched = fetch(source, anilistId, isAnime, format, malId) ?: continue
            ImageSources.store(
                MediaImage(anilistId, source, fetched.cover, fetched.banner, now)
            )
        }
    }

    private fun collect(
        kind: CustomMediaImages.Kind,
        baseMissing: Boolean,
        into: MutableSet<ImageSource>
    ) {
        for (source in ImageSources.order(kind)) {
            if (source == ImageSource.AniList) {
                if (!baseMissing) return
                continue
            }
            into += source
        }
    }

    private suspend fun fetch(
        source: ImageSource,
        anilistId: Int,
        isAnime: Boolean,
        format: String?,
        malId: Int?
    ): Fetched? = try {
        when (source) {
            ImageSource.AniList -> null
            ImageSource.Mal -> fetchMal(anilistId, isAnime, malId)
            ImageSource.Kitsu -> fetchKitsu(anilistId, isAnime)
            ImageSource.Tmdb -> fetchTmdb(anilistId, isAnime, format)
        }
    } catch (e: Exception) {
        Logger.log(e)
        null
    }

    private suspend fun fetchMal(anilistId: Int, isAnime: Boolean, malId: Int?): Fetched? {
        malId?.takeIf { it > 0 }?.let { id ->
            fetchJikan(id, isAnime)?.let { return it }
        }
        if (!MalAuth.isLoggedIn) return null
        val link = TrackerLinks.get(MalTracker.id, anilistId) ?: return null
        val remoteId = link.remoteId
        if (link.state != LinkState.Matched || remoteId == null) return null
        return when (val result = MalApi.getMedia(remoteId, isAnime)) {
            is MalResult.Success -> {
                val picture = result.value.mainPicture
                Fetched(picture?.large ?: picture?.medium, null)
            }

            is MalResult.Failure -> null
        }
    }

    private suspend fun fetchJikan(malId: Int, isAnime: Boolean): Fetched? =
        withContext(Dispatchers.IO) {
            val kind = if (isAnime) "anime" else "manga"
            val text = client.get("https://api.jikan.moe/v4/$kind/$malId").text
            if (text.isBlank()) return@withContext null
            val jpg = json.parseToJsonElement(text).jsonObject["data"]?.jsonObject
                ?.get("images")?.jsonObject?.get("jpg")?.jsonObject
            val cover = jpg?.get("large_image_url")?.jsonPrimitive?.contentOrNull
                ?: jpg?.get("image_url")?.jsonPrimitive?.contentOrNull
            cover?.takeIf { it.isNotBlank() }?.let { Fetched(it, null) }
        }

    private suspend fun fetchKitsu(anilistId: Int, isAnime: Boolean): Fetched? =
        withContext(Dispatchers.IO) {
            val site = if (isAnime) "anilist/anime" else "anilist/manga"
            val url = "https://kitsu.io/api/edge/mappings?filter%5BexternalSite%5D=$site" +
                "&filter%5BexternalId%5D=$anilistId&include=item"
            val text = client.get(url).text
            if (text.isBlank()) return@withContext null
            val root = json.parseToJsonElement(text).jsonObject
            val attributes = root["included"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("attributes")?.jsonObject
                ?: return@withContext Fetched(null, null)
            Fetched(
                cover = attributes["posterImage"]?.jsonObject?.get("large")
                    ?.jsonPrimitive?.contentOrNull,
                banner = attributes["coverImage"]?.jsonObject?.get("large")
                    ?.jsonPrimitive?.contentOrNull
            )
        }

    private suspend fun fetchTmdb(anilistId: Int, isAnime: Boolean, format: String?): Fetched? {
        if (!isAnime) return Fetched(null, null)
        val tmdbId = IdMappers.getIds(anilistId)?.tmdbId ?: return Fetched(null, null)
        val artwork = TmdbService.getArtwork(tmdbId, format == "MOVIE") ?: return null
        return Fetched(artwork.poster, artwork.backdrop)
    }
}
