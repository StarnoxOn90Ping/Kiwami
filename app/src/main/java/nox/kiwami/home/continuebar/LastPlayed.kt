package nox.kiwami.home.continuebar

import nox.kiwami.media.LocalProgress
import nox.kiwami.media.Media
import nox.kiwami.media.anime.Anime
import nox.kiwami.media.manga.Manga
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.Logger
import org.json.JSONObject

object LastPlayed {
    private const val KEY = "continueLastPlayedSnapshot"
    private const val LEGACY_KEY = "continueLastPlayed"
    private const val MANGA_THRESHOLD = 0.8f

    data class Entry(
        val anime: Boolean,
        val mediaId: Int,
        val number: Float?,
        val key: String?,
        val last: Int?,
        val novel: Boolean,
        val name: String,
        val cover: String?,
        val cinematicCover: String? = null,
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
            cinematicCover = cinematicCover,
            banner = banner,
            isAdult = adult,
            cameFromContinue = true
        )

        fun shownNumber(): Int? {
            val base = number?.toInt() ?: return null
            val fraction = key?.let { LocalProgress.fraction(mediaId, it) } ?: return base
            val threshold = if (anime) {
                PrefManager.getVal<Float>(PrefName.WatchPercentage)
            } else {
                MANGA_THRESHOLD
            }
            if (fraction <= threshold) return base
            return if (last == null || base < last) base + 1 else base
        }
    }

    private data class Legacy(val anime: Boolean, val id: Int, val number: Float?)

    fun record(media: Media, anime: Boolean, number: Float?, key: String?) {
        if (media.id <= 0) return
        val last = if (anime) {
            media.anime?.let { it.nextAiringEpisode?.minus(1) ?: it.totalEpisodes }
        } else {
            media.manga?.totalChapters
        }
        val json = JSONObject()
            .put("anime", anime)
            .put("id", media.id)
            .put("name", media.mainName())
            .put("cover", media.cover ?: "")
            .put("cinematicCover", media.cinematicCover ?: "")
            .put("banner", media.banner ?: "")
            .put("adult", media.isAdult)
            .put("novel", media.format?.contains("NOVEL", ignoreCase = true) == true)
            .put("at", System.currentTimeMillis())
        if (number != null) json.put("number", number.toDouble())
        if (key != null) json.put("key", key)
        if (last != null) json.put("last", last)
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
                key = json.optString("key").takeIf { it.isNotEmpty() },
                last = if (json.has("last")) json.getInt("last") else null,
                novel = json.optBoolean("novel"),
                name = json.getString("name"),
                cinematicCover = json.optString("cinematicCover").takeIf { it.isNotBlank() },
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

    fun backfill(anime: List<Media>?, manga: List<Media>?): Entry? {
        val old = legacy()
        val rows = if (old?.anime == true) anime else manga
        val matched = old?.let { l -> rows?.firstOrNull { it.id == l.id } }
        val media: Media
        val isAnime: Boolean
        val number: Float?
        if (matched != null && old != null) {
            media = matched
            isAnime = old.anime
            number = old.number
        } else {
            val a = anime?.firstOrNull()
            val m = manga?.firstOrNull()
            val useAnime = a != null && (m == null || (a.userUpdatedAt ?: 0L) >= (m.userUpdatedAt ?: 0L))
            media = (if (useAnime) a else m) ?: return null
            isAnime = useAnime
            number = ((media.userProgress ?: 0) + 1).toFloat()
        }
        record(media, isAnime, number, null)
        return get()
    }

    private fun legacy(): Legacy? {
        val parts = PrefManager.getCustomVal(LEGACY_KEY, "").split("|")
        if (parts.size != 4) return null
        val id = parts[1].toIntOrNull() ?: return null
        return Legacy(parts[0] == "A", id, parts[2].toFloatOrNull())
    }
}
