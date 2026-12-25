package nox.kiwami.media

import nox.kiwami.client
import nox.kiwami.data.anime.IdMappers
import nox.kiwami.data.anime.TmdbService
import nox.kiwami.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import android.util.LruCache
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object CarouselLogoResolver {
    private const val NO_LOGO = ""
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val cache = LruCache<String, String>(256)
    private val locks = Array(32) { Mutex() }

    fun clearCache() = cache.evictAll()

    suspend fun resolve(media: Media): String? = withContext(Dispatchers.IO) {
        val cacheKey = "${media.id}:${media.idMAL}"
        val lock = locks[cacheKey.hashCode() and (locks.size - 1)]
        lock.withLock {
            cache.get(cacheKey)?.let { return@withLock it.takeUnless { url -> url == NO_LOGO } }
            val logo = lookup(media)
            currentCoroutineContext().ensureActive()
            cache.put(cacheKey, logo ?: NO_LOGO)
            logo
        }
    }

    private suspend fun lookup(media: Media): String? {
        var logo: String? = null
        if (media.id > 0) {
            logo = fromAniZip("anilist_id", media.id.toString())
                ?: fromAniZip("anilistId", media.id.toString())
        }

        if (logo == null && media.idMAL != null && media.idMAL!! > 0) {
            logo = fromAniZip("mal_id", media.idMAL.toString())
                ?: fromAniZip("malId", media.idMAL.toString())
        }

        if (logo == null && media.id > 0) {
            val ids = runCatching { IdMappers.getIds(media.id) }.getOrNull()
            if (ids?.malId != null && ids.malId != media.idMAL) {
                logo = fromAniZip("mal_id", ids.malId.toString())
                    ?: fromAniZip("malId", ids.malId.toString())
            }
        }

        if (logo == null && media.id > 0) {
            val tmdbId = media.idTMDB?.toIntOrNull()
                ?: runCatching { IdMappers.getIds(media.id)?.tmdbId }.getOrNull()
            if (tmdbId != null && tmdbId > 0) {
                val isMovie = media.anime?.totalEpisodes == 1
                logo = TmdbService.getClearLogo(tmdbId, isMovie)
            }
        }

        return logo
    }

    suspend fun preload(items: List<Media>) = withContext(Dispatchers.IO) {
        coroutineScope {
            items.take(4).filter { it.clearLogo.isNullOrBlank() }.chunked(2).forEach { batch ->
                batch.map { media ->
                    async { resolve(media) }
                }.awaitAll()
            }
        }
    }

    private suspend fun fromAniZip(key: String, id: String): String? {
        if (id.isBlank() || id == "0") return null
        val endpoints = listOf(
            "https://api.ani.zip/mappings?$key=$id"
        )
        for (url in endpoints) {
            val jsonElement = getJson(url) ?: continue
            val logo = extractLogoUrl(jsonElement)
            if (!logo.isNullOrBlank()) {
                return if (logo.startsWith("http://") || logo.startsWith("https://")) {
                    "https://wsrv.nl/?url=$logo"
                } else {
                    logo
                }
            }
        }
        return null
    }

    private fun extractLogoUrl(element: JsonElement): String? {
        return when (element) {
            is JsonObject -> {
                val logoKeys = listOf("clearlogo", "clearLogo", "logo", "logoImage")
                val direct = logoKeys.firstNotNullOfOrNull { key ->
                    (element[key] as? JsonPrimitive)?.contentOrNull?.takeIf { isLogoUrl(it) }
                }
                if (direct != null) return direct

                val imagesArray = element["images"] as? JsonArray
                imagesArray?.filterIsInstance<JsonObject>()
                    ?.firstOrNull { img ->
                        (img["coverType"] as? JsonPrimitive)?.contentOrNull
                            ?.equals("Clearlogo", ignoreCase = true) == true
                    }
                    ?.let { (it["url"] as? JsonPrimitive)?.contentOrNull?.takeIf { u -> isLogoUrl(u) } }
            }
            is JsonArray -> element.filterIsInstance<JsonObject>().firstNotNullOfOrNull { extractLogoUrl(it) }
            else -> null
        }
    }

    private fun isLogoUrl(value: String): Boolean =
        (value.startsWith("http://") || value.startsWith("https://")) &&
                (value.contains(".png", ignoreCase = true) || value.contains(".svg", ignoreCase = true) ||
                        value.contains(".webp", ignoreCase = true))

    private suspend fun getJson(url: String): JsonElement? = withContext(Dispatchers.IO) {
        runCatching {
            val response = client.get(url)
            val text = response.text
            if (text.isBlank()) return@runCatching null
            json.parseToJsonElement(text)
        }.onFailure {
            Logger.log("CarouselLogoResolver error fetching $url: ${it.message}")
        }.getOrNull()
    }
}
