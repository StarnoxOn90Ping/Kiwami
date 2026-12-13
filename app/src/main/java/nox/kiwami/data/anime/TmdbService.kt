package nox.kiwami.data.anime

import nox.kiwami.FileUrl
import nox.kiwami.client
import nox.kiwami.media.anime.Episode
import nox.kiwami.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

data class TmdbArtwork(val poster: String?, val backdrop: String?)

object TmdbService {
    private const val TAG = "TmdbService"
    private const val API_KEY = "926bf284e333aa31eba7658bca87200a"
    private const val BASE_URL = "https://api.themoviedb.org/3"
    private const val IMAGE_BASE_ORIGINAL = "https://image.tmdb.org/t/p/original"
    private const val IMAGE_BASE_W500 = "https://image.tmdb.org/t/p/w500"
    private const val IMAGE_BASE_W1280 = "https://image.tmdb.org/t/p/w1280"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    suspend fun getClearLogo(tmdbId: Int, isMovie: Boolean = false): String? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext null
        val type = if (isMovie) "movie" else "tv"
        val url = "$BASE_URL/$type/$tmdbId/images?api_key=$API_KEY"

        try {
            val response = client.get(url)
            val text = response.text
            if (text.isBlank()) return@withContext null
            val root = json.parseToJsonElement(text).jsonObject
            val logos = root["logos"]?.jsonArray ?: return@withContext null

            var bestLogoPath: String? = null
            for (item in logos) {
                val obj = item.jsonObject
                val path = obj["file_path"]?.jsonPrimitive?.contentOrNull ?: continue
                val lang = obj["iso_639_1"]?.jsonPrimitive?.contentOrNull
                if (lang.equals("en", ignoreCase = true)) {
                    bestLogoPath = path
                    break
                }
                if (bestLogoPath == null) {
                    bestLogoPath = path
                }
            }

            if (bestLogoPath != null) {
                val fullUrl = "$IMAGE_BASE_ORIGINAL$bestLogoPath"
                "https://wsrv.nl/?url=$fullUrl"
            } else {
                null
            }
        } catch (e: Exception) {
            Logger.log("$TAG: getClearLogo failed for $url: ${e.message}")
            null
        }
    }

    suspend fun getArtwork(tmdbId: Int, isMovie: Boolean = false): TmdbArtwork? =
        withContext(Dispatchers.IO) {
            if (tmdbId <= 0) return@withContext null
            val type = if (isMovie) "movie" else "tv"
            val url = "$BASE_URL/$type/$tmdbId/images?api_key=$API_KEY&include_image_language=en,null"
            try {
                val text = client.get(url).text
                if (text.isBlank()) return@withContext null
                val root = json.parseToJsonElement(text).jsonObject
                val backdrop = firstPath(root["backdrops"]?.jsonArray, preferTextless = true)
                val poster = firstPath(root["posters"]?.jsonArray, preferTextless = false)
                TmdbArtwork(
                    poster = poster?.let { "$IMAGE_BASE_W500$it" },
                    backdrop = backdrop?.let { "$IMAGE_BASE_W1280$it" }
                )
            } catch (e: Exception) {
                Logger.log("$TAG: getArtwork failed for $url: ${e.message}")
                null
            }
        }

    private fun firstPath(images: JsonArray?, preferTextless: Boolean): String? {
        if (images.isNullOrEmpty()) return null
        val wanted = if (preferTextless) null else "en"
        val match = images.firstOrNull {
            it.jsonObject["iso_639_1"]?.jsonPrimitive?.contentOrNull == wanted
        } ?: images.first()
        return match.jsonObject["file_path"]?.jsonPrimitive?.contentOrNull
    }

    suspend fun getEpisodeDetails(tmdbId: Int, season: Int = 1): Map<String, Episode>? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext null
        val url = "$BASE_URL/tv/$tmdbId/season/$season?api_key=$API_KEY"

        try {
            val response = client.get(url)
            val text = response.text
            if (text.isBlank()) return@withContext null
            val root = json.parseToJsonElement(text).jsonObject
            val episodesArray = root["episodes"]?.jsonArray ?: return@withContext null

            val result = mutableMapOf<String, Episode>()
            for (item in episodesArray) {
                val epObj = item.jsonObject
                val epNum = epObj["episode_number"]?.jsonPrimitive?.intOrNull ?: continue
                val name = epObj["name"]?.jsonPrimitive?.contentOrNull
                val overview = epObj["overview"]?.jsonPrimitive?.contentOrNull
                val stillPath = epObj["still_path"]?.jsonPrimitive?.contentOrNull
                val thumbUrl = if (!stillPath.isNullOrBlank()) "$IMAGE_BASE_W500$stillPath" else null

                val key = epNum.toString()
                result[key] = Episode(
                    number = key,
                    title = name,
                    desc = overview,
                    thumb = thumbUrl?.let { FileUrl[it] },
                    extra = buildMap {
                        epObj["air_date"]?.jsonPrimitive?.contentOrNull?.let { put("airDate", it) }
                        put("season", season.toString())
                        put("episode", key)
                    }
                )
            }

            if (result.isNotEmpty()) result else null
        } catch (e: Exception) {
            Logger.log("$TAG: getEpisodeDetails failed for $url: ${e.message}")
            null
        }
    }
}
