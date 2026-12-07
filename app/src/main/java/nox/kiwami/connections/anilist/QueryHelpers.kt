package nox.kiwami.connections.anilist

import android.util.Base64
import nox.kiwami.connections.anilist.api.Page
import nox.kiwami.media.Media
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

internal fun mediaList(media1: Page?): ArrayList<Media> {
    val combinedList = arrayListOf<Media>()
    media1?.media?.mapTo(combinedList) { Media(it) }
    return combinedList
}

internal fun getPreference(pref: PrefName): Boolean = PrefManager.getVal(pref)

internal fun buildQueryString(
    sort: String,
    type: String,
    format: String? = null,
    country: String? = null
): String {
    val includeList = when {
        type == "ANIME" && !getPreference(PrefName.IncludeAnimeList) -> "onList:false"
        type == "MANGA" && !getPreference(PrefName.IncludeMangaList) -> "onList:false"
        else -> ""
    }
    val isAdult = if (getPreference(PrefName.AdultOnly)) "isAdult:true" else ""
    val formatFilter = format?.let { "format:$it, " } ?: ""
    val countryFilter = country?.let { "countryOfOrigin:$it, " } ?: ""

    return buildString {
        append("""Page(page:1,perPage:50){$standardPageInformation media(sort:$sort, type:$type, $formatFilter $countryFilter $includeList $isAdult){id idMal status chapters episodes nextAiringEpisode{episode} isAdult type meanScore isFavourite format bannerImage countryOfOrigin coverImage{large} title{english romaji userPreferred} description genres tags { name isMediaSpoiler } mediaListEntry{progress private score(format:POINT_100) status}}}""")
    }
}

internal fun <K, V : Serializable> saveSerializableMap(prefKey: String, map: Map<K, V>) {
    val byteStream = ByteArrayOutputStream()

    ObjectOutputStream(byteStream).use { outputStream ->
        outputStream.writeObject(map)
    }
    val serializedMap = Base64.encodeToString(byteStream.toByteArray(), Base64.DEFAULT)
    PrefManager.setCustomVal(prefKey, serializedMap)
}

@Suppress("UNCHECKED_CAST")
internal fun <K, V : Serializable> loadSerializableMap(prefKey: String): Map<K, V>? {
    try {
        val serializedMap = PrefManager.getCustomVal(prefKey, "")
        if (serializedMap.isEmpty()) return null

        val bytes = Base64.decode(serializedMap, Base64.DEFAULT)
        val byteArrayStream = ByteArrayInputStream(bytes)

        return ObjectInputStream(byteArrayStream).use { inputStream ->
            inputStream.readObject() as? Map<K, V>
        }
    } catch (e: Exception) {
        return null
    }
}

internal fun favMediaQuery(anime: Boolean, page: Int, id: Int? = Anilist.userid): String {
    return """User(id:${id}){id favourites{${if (anime) "anime" else "manga"}(page:$page){$standardPageInformation edges{favouriteOrder node{id idMal isAdult mediaListEntry{ progress private score(format:POINT_100) status } chapters isFavourite format episodes nextAiringEpisode{episode}meanScore isFavourite format startDate{year month day} title{english romaji userPreferred}type status(version:2)bannerImage coverImage{large}}}}}}"""
}

internal const val ITEMS_PER_PAGE = 25
