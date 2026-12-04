package nox.kiwami.home.continuebar

import nox.kiwami.media.Media
import nox.kiwami.settings.saving.PrefManager

object ContinueTracker {
    fun stampAnime(media: Media, number: Float?, key: String?) {
        LastPlayed.record(media, true, number, key)
    }

    fun stampManga(media: Media, number: Float?, key: String?) {
        LastPlayed.record(media, false, number, key)
    }

    fun markNovel(media: Media) {
        @Suppress("UNCHECKED_CAST")
        val list = (PrefManager.getNullableCustomVal(
            "continueMangaList",
            listOf<Int>(),
            List::class.java
        ) as List<Int>).toMutableList()
        list.remove(media.id)
        list.add(media.id)
        PrefManager.setCustomVal("continueMangaList", list)
        stampManga(media, null, null)
    }
}
