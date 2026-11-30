package nox.kiwami.media

import nox.kiwami.FileUrl
import nox.kiwami.media.anime.getEpisode
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

data class ReferenceEpisode(
    val number: Int,
    val title: String?,
    val thumb: FileUrl?,
    val airDate: String?,
    val airingAt: Long?,
    val released: Boolean
)

object EpisodeReference {
    private const val MAX_EPISODES = 5000

    fun build(media: Media): List<ReferenceEpisode> {
        val anime = media.anime ?: return emptyList()
        val status = media.status?.uppercase()
        val lastReleased = anime.nextAiringEpisode
        val nextNumber = lastReleased?.plus(1)
        val metadataMax = listOf(anime.anifyEpisodes, anime.kitsuEpisodes)
            .flatMap { it?.keys.orEmpty() }
            .mapNotNull { it.toIntOrNull() }
            .maxOrNull() ?: 0

        val releasedCount = when {
            lastReleased != null -> lastReleased
            status == "NOT_YET_RELEASED" -> 0
            else -> anime.totalEpisodes ?: metadataMax
        }
        val lastNumber = (anime.totalEpisodes ?: nextNumber ?: releasedCount)
            .coerceAtLeast(releasedCount)
            .coerceAtMost(MAX_EPISODES)
        if (lastNumber <= 0) return emptyList()

        val anifyFirst = PrefManager.getVal<Int>(PrefName.EpisodeMetadataSource) == 0
        val cover = FileUrl[media.cover]

        return (1..lastNumber).map { number ->
            val key = number.toString()
            val anify = anime.anifyEpisodes?.getEpisode(key)
            val kitsu = anime.kitsuEpisodes?.getEpisode(key)
            val jikan = anime.fillerEpisodes?.getEpisode(key)
            val ordered = if (anifyFirst) listOf(anify, kitsu) else listOf(kitsu, anify)

            val title = (listOf(anify, kitsu, jikan))
                .firstNotNullOfOrNull { it?.title?.trim()?.takeIf { t -> t.isNotEmpty() } }
            val thumb = ordered.firstNotNullOfOrNull { it?.thumb } ?: cover
            val airDate = anify?.extra?.get("airDate")?.substringBefore("T")?.takeIf { it.isNotBlank() }
                ?: jikan?.date

            ReferenceEpisode(
                number = number,
                title = title,
                thumb = thumb,
                airDate = airDate,
                airingAt = if (number == nextNumber) anime.nextAiringEpisodeTime else null,
                released = number <= releasedCount
            )
        }
    }
}
