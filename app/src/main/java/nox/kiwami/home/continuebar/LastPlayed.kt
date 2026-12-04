package nox.kiwami.home.continuebar

import nox.kiwami.media.Media
import nox.kiwami.media.anime.Anime
import nox.kiwami.media.manga.Manga
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.util.Logger
import org.json.JSONObject

object LastPlayed {
    private const val KEY = "continueLastPlayedSnapshot"

    data class Entry(
        val anime: Boolean,
        val mediaId: Int,
        val number: Float?,
        val name: String,
        val cover: String?,
        val banner: String?,
        val adult: Boolean,
        val at: Long
    ) {
        fun toMedia() = Media(
            anime = if (anime) Anime() else null,
            manga = if (anime) null else Manga(),
            id = mediaId,
            name = name,
            nameRomaji = name,
            userPreferredName = name,
            cover = cover,
            banner = banner,
            isAdult = adult,
            cameFromContinue = true
        )
    }

    fun record(media: Media, anime: Boolean, number: Float?) {
        if (media.id <= 0) return
        val json = JSONObject()
            .put("anime", anime)
            .put("id", media.id)
            .put("name", media.mainName())
            .put("cover", media.cover ?: "")
            .put("banner", media.banner ?: "")
            .put("adult", media.isAdult)
            .put("at", System.currentTimeMillis())
        if (number != null) json.put("number", number.toDouble())
        PrefManager.setCustomVal(KEY, json.toString())
    }

    fun get(): Entry? {
        val raw = PrefManager.getCustomVal(KEY, "")
        if (raw.isEmpty()) return null
        return try {
            val json = JSONObject(raw)
            Entry(
                anime = json.getBoolean("anime"),
                mediaId = json.getInt("id"),
                number = if (json.has("number")) json.getDouble("number").toFloat() else null,
                name = json.getString("name"),
                cover = json.optString("cover").takeIf { it.isNotEmpty() },
                banner = json.optString("banner").takeIf { it.isNotEmpty() },
                adult = json.optBoolean("adult"),
                at = json.getLong("at")
            )
        } catch (e: Exception) {
            Logger.log(e)
            null
        }
    }
}
