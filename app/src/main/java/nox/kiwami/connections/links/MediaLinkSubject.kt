package nox.kiwami.connections.links

import nox.kiwami.media.Media

fun Media.toLinkSubject(): LinkSubject {
    val isAnime = anime != null
    val count = if (isAnime) anime?.totalEpisodes else manga?.totalChapters
    return LinkSubject(
        anilistId = id,
        isAnime = isAnime,
        idMal = idMAL,
        format = format,
        year = startDate?.year ?: anime?.seasonYear,
        count = count?.takeIf { it > 0 },
        titles = (listOfNotNull(nameRomaji, name) + synonyms)
            .filter { it.isNotBlank() }
            .distinct()
    )
}
