package nox.kiwami.connections.listimport

import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.connections.links.LinkSubject

object AnilistListLoader {
    private const val MAX_CHUNKS = 20

    suspend fun load(isAnime: Boolean): List<ListEntry>? {
        val userId = Anilist.userid ?: return null
        val type = if (isAnime) "ANIME" else "MANGA"
        val seen = HashSet<Int>()
        val entries = ArrayList<ListEntry>()
        var chunk = 1
        while (chunk <= MAX_CHUNKS) {
            val response = Anilist.executeQuery<Query.MediaListCollection>(
                "{MediaListCollection(userId:$userId,type:$type,chunk:$chunk,perChunk:500)" +
                    "{hasNextChunk lists{entries{status progress progressVolumes " +
                    "score(format:POINT_100) repeat updatedAt " +
                    "startedAt{year month day} completedAt{year month day} " +
                    "media{id idMal type format episodes chapters seasonYear " +
                    "startDate{year month day} title{english romaji userPreferred} synonyms}}}}}",
                force = true
            ) ?: return null
            val collection = response.data?.mediaListCollection ?: return null
            collection.lists?.forEach { group ->
                group.entries?.forEach { entry ->
                    val media = entry.media ?: return@forEach
                    if (!seen.add(media.id)) return@forEach
                    val count = if (isAnime) media.episodes else media.chapters
                    val titles = (listOfNotNull(media.title?.romaji, media.title?.english) +
                        media.synonyms.orEmpty())
                        .filter { it.isNotBlank() }
                        .distinct()
                    entries += ListEntry(
                        isAnime = isAnime,
                        anilistId = media.id,
                        malId = media.idMal,
                        title = media.title?.userPreferred ?: titles.firstOrNull().orEmpty(),
                        status = entry.status?.name,
                        progress = entry.progress ?: 0,
                        volumes = entry.progressVolumes ?: 0,
                        scoreRaw = entry.score?.toInt() ?: 0,
                        repeat = entry.repeat ?: 0,
                        startedAt = entry.startedAt,
                        completedAt = entry.completedAt,
                        updatedAt = entry.updatedAt?.toLong(),
                        subject = LinkSubject(
                            anilistId = media.id,
                            isAnime = isAnime,
                            idMal = media.idMal,
                            format = media.format?.name,
                            year = media.startDate?.year ?: media.seasonYear,
                            count = count?.takeIf { it > 0 },
                            titles = titles
                        )
                    )
                }
            }
            if (collection.hasNextChunk != true) break
            chunk++
        }
        return entries
    }
}
