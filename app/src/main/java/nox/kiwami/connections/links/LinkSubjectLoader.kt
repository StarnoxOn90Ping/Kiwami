package nox.kiwami.connections.links

import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.api.MediaType
import nox.kiwami.connections.anilist.api.Query

object LinkSubjectLoader {
    suspend fun load(anilistId: Int): LinkSubject? {
        val response = Anilist.executeQuery<Query.Media>(
            "{Media(id:$anilistId){id idMal type format episodes chapters seasonYear " +
                "startDate{year month day} title{english romaji userPreferred} synonyms coverImage{large}}}",
            force = true
        )
        val media = response?.data?.media ?: return null
        val isAnime = media.type == MediaType.ANIME
        val count = if (isAnime) media.episodes else media.chapters
        val titles = (listOfNotNull(media.title?.romaji, media.title?.english) +
            media.synonyms.orEmpty())
            .filter { it.isNotBlank() }
            .distinct()
        return LinkSubject(
            anilistId = media.id,
            isAnime = isAnime,
            idMal = media.idMal,
            format = media.format?.name,
            year = media.startDate?.year ?: media.seasonYear,
            count = count?.takeIf { it > 0 },
            titles = titles,
            cover = media.coverImage?.large
        )
    }
}
