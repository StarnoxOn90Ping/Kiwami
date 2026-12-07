package nox.kiwami.media.manga

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import nox.kiwami.Mapper
import nox.kiwami.client
import nox.kiwami.media.MangaChapterCache
import nox.kiwami.media.Media
import nox.kiwami.media.mangaupdates.MangaAnimeUtil
import nox.kiwami.util.Logger
import java.io.Serializable
import java.net.URLEncoder

data class ChapterData(
    val count: Int?,
    val titles: Map<Int, String>
) : Serializable

object MangaChapterSources {
    private const val MANGADEX = "https://api.mangadex.org"
    private const val KITSU_GRAPHQL = "https://kitsu.io/api/graphql"
    private const val MU_API = "https://api.mangaupdates.com/v1/series"
    private const val JIKAN = "https://api.jikan.moe/v4/manga"
    private const val FEED_PAGE = 500
    private const val MAX_FEED_PAGES = 10
    private const val RATINGS =
        "contentRating[]=safe&contentRating[]=suggestive&contentRating[]=erotica&contentRating[]=pornographic"

    private class Found(val titles: Map<Int, String>, val count: Int?)

    suspend fun load(media: Media): ChapterData = withContext(Dispatchers.IO) {
        MangaChapterCache.read(media)?.let { return@withContext it }

        val data = coroutineScope {
            val dex = async { attempt("MangaDex") { mangaDex(media) } }
            val updates = async { attempt("MangaUpdates") { mangaUpdatesCount(media) } }
            val kitsu = async { attempt("Kitsu") { kitsu(media) } }
            val jikan = async { attempt("Jikan") { jikanCount(media) } }

            val dexFound = dex.await()
            val kitsuFound = kitsu.await()
            val updatesCount = updates.await()
            val jikanCount = jikan.await()
            val anilistCount = media.manga?.totalChapters
            val finished = media.status.equals("FINISHED", ignoreCase = true)

            val count = when {
                finished && anilistCount != null -> anilistCount
                updatesCount != null -> updatesCount
                else -> listOfNotNull(kitsuFound?.count, jikanCount, anilistCount, dexFound?.count)
                    .maxOrNull()
            }
            val titles = LinkedHashMap<Int, String>()
            kitsuFound?.titles?.let { titles.putAll(it) }
            dexFound?.titles?.let { titles.putAll(it) }
            ChapterData(count, titles)
        }

        if (data.count != null || data.titles.isNotEmpty()) MangaChapterCache.write(media, data)
        data
    }

    private suspend fun <T> attempt(name: String, block: suspend () -> T?): T? = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.log("$name : chapter lookup failed: ${e.message}")
        null
    }

    private suspend fun mangaDex(media: Media): Found? {
        val id = findMangaDexId(media) ?: return null
        val titles = LinkedHashMap<Int, String>()
        var highest = 0
        var offset = 0
        var page = 0
        while (page < MAX_FEED_PAGES) {
            val url = "$MANGADEX/manga/$id/feed?translatedLanguage[]=en&order[chapter]=asc" +
                "&limit=$FEED_PAGE&offset=$offset&$RATINGS"
            val root = Mapper.json.parseToJsonElement(client.get(url).text).jsonObject
            val items = root["data"]?.jsonArray ?: break
            if (items.isEmpty()) break
            for (item in items) {
                val attributes = item.jsonObject["attributes"]?.jsonObject ?: continue
                val number = wholeNumber(attributes["chapter"]) ?: continue
                if (number > highest) highest = number
                val title = attributes["title"]?.textOrNull()
                if (title != null && !titles.containsKey(number)) titles[number] = title
            }
            val total = root["total"]?.jsonPrimitive?.intOrNull ?: 0
            offset += FEED_PAGE
            page++
            if (offset >= total) break
        }
        return if (titles.isEmpty() && highest == 0) null else Found(titles, highest.takeIf { it > 0 })
    }

    private suspend fun findMangaDexId(media: Media): String? {
        val queries = listOf(media.mangaName(), media.mainName(), media.userPreferredName).distinct()
        for (query in queries) {
            val encoded = URLEncoder.encode(query, "utf-8")
            val url = "$MANGADEX/manga?title=$encoded&limit=10&$RATINGS"
            val root = Mapper.json.parseToJsonElement(client.get(url).text).jsonObject
            val results = root["data"]?.jsonArray ?: continue
            for (result in results) {
                val entry = result.jsonObject
                val anilist = entry["attributes"]?.jsonObject
                    ?.get("links")?.let { it as? JsonObject }
                    ?.get("al")?.textOrNull()
                if (anilist == media.id.toString()) return entry["id"]?.textOrNull()
            }
        }
        return null
    }

    private suspend fun mangaUpdatesCount(media: Media): Int? {
        val series = MangaAnimeUtil.getSeriesFromMedia(media)?.firstOrNull() ?: return null
        val slug = series.source?.manga_updates?.id ?: return null
        val numeric = MangaAnimeUtil.resolveNumericMuId(slug)
        val root = Mapper.json.parseToJsonElement(client.get("$MU_API/$numeric").text).jsonObject
        return root["latest_chapter"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
    }

    private suspend fun kitsu(media: Media): Found? {
        val query = """
            query {
              lookupMapping(externalId: ${media.id}, externalSite: ANILIST_MANGA) {
                __typename
                ... on Manga {
                  chapterCount
                  chapters(first: 2000) {
                    nodes {
                      number
                      titles { canonical }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json")
        val text = client.post(KITSU_GRAPHQL, headers, data = mapOf("query" to query)).text
        val mapping = Mapper.json.parseToJsonElement(text).jsonObject["data"]?.jsonObject
            ?.get("lookupMapping") as? JsonObject ?: return null
        val count = mapping["chapterCount"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        val titles = LinkedHashMap<Int, String>()
        val nodes = mapping["chapters"]?.jsonObject?.get("nodes") as? JsonArray
        nodes?.forEach { node ->
            val entry = node as? JsonObject ?: return@forEach
            val number = entry["number"]?.jsonPrimitive?.intOrNull ?: return@forEach
            val title = entry["titles"]?.jsonObject?.get("canonical")?.textOrNull()
            if (title != null && !titles.containsKey(number)) titles[number] = title
        }
        return if (count == null && titles.isEmpty()) null else Found(titles, count)
    }

    private suspend fun jikanCount(media: Media): Int? {
        val malId = media.idMAL?.takeIf { it != 0 } ?: return null
        val root = Mapper.json.parseToJsonElement(client.get("$JIKAN/$malId").text).jsonObject
        return root["data"]?.jsonObject?.get("chapters")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
    }

    private fun JsonElement.textOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    private fun wholeNumber(element: JsonElement?): Int? {
        val value = element?.textOrNull()?.toFloatOrNull() ?: return null
        return if (value % 1f == 0f && value >= 1f) value.toInt() else null
    }
}
