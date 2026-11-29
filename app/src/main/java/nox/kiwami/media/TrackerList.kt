package nox.kiwami.media

import eu.kanade.tachiyomi.source.model.SChapter
import nox.kiwami.media.anime.Episode
import nox.kiwami.media.manga.MangaChapter
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object TrackerList {
    private const val UNKNOWN_CHAPTER_BUFFER = 10

    fun isActive(): Boolean = !PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)

    fun animeEpisodes(media: Media): MutableMap<String, Episode> {
        val anime = media.anime
        val known = anime?.totalEpisodes
            ?: anime?.nextAiringEpisode?.minus(1)
            ?: maxOf(anime?.kitsuEpisodes?.size ?: 0, anime?.anifyEpisodes?.size ?: 0)
        val count = maxOf(known, media.userProgress ?: 0)
        val episodes = LinkedHashMap<String, Episode>()
        for (number in 1..count) {
            episodes[number.toString()] = Episode(number = number.toString())
        }
        return episodes
    }

    fun mangaChapters(media: Media): MutableMap<String, MangaChapter> {
        val progress = media.userProgress ?: 0
        val count = maxOf(media.manga?.totalChapters ?: (progress + UNKNOWN_CHAPTER_BUFFER), progress)
        val chapters = LinkedHashMap<String, MangaChapter>()
        for (number in 1..count) {
            val chapter = MangaChapter(
                number = number.toString(),
                link = number.toString(),
                sChapter = SChapter.create()
            )
            chapters[chapter.uniqueNumber()] = chapter
        }
        return chapters
    }
}
