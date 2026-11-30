package nox.kiwami.media.anime

import android.content.Context
import nox.kiwami.R
import nox.kiwami.media.EpisodeReference
import nox.kiwami.media.Media
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.TrackerList
import java.text.DateFormat
import java.util.Date

object EpisodePlaceholders {
    const val KEY = "availability"
    const val MISSING = "missing"
    const val UNRELEASED = "unreleased"

    fun Episode.availability(): String? = extra?.get(KEY)

    fun Episode.isPlaceholder(): Boolean = availability() != null

    fun merge(
        context: Context,
        media: Media,
        sourceEpisodes: Collection<Episode>,
        page: List<Episode>,
        firstPage: Boolean,
        lastPage: Boolean
    ): List<Episode> {
        if (TrackerList.isActive() || page.isEmpty() || sourceEpisodes.isEmpty()) return page

        val reference = EpisodeReference.build(media)
        if (reference.isEmpty()) return page

        val have = sourceEpisodes.mapNotNull { wholeNumber(it.number) }.toSet()
        if (have.isEmpty()) return page
        val referenceLast = reference.last().number
        val inRange = have.count { it in 1..referenceLast }
        if (inRange * 2 < have.size) return page

        val pageNumbers = page.map { numberOf(it.number) }
        if (pageNumbers.any { it == null }) return page
        val numbers = pageNumbers.map { it!! }
        if (numbers.zipWithNext().any { (a, b) -> b < a }) return page

        val low = if (firstPage) 1f else numbers.first()
        val high = if (lastPage) Float.MAX_VALUE else numbers.last()

        val added = reference
            .filter { it.number.toFloat() in low..high && it.number !in have }
            .map { ref ->
                val state = if (ref.released) MISSING else UNRELEASED
                Episode(
                    number = ref.number.toString(),
                    title = ref.title,
                    desc = noteFor(context, ref.released, ref.airingAt),
                    thumb = ref.thumb,
                    date = ref.airDate,
                    extra = mapOf(KEY to state)
                )
            }
        if (added.isEmpty()) return page

        return (page + added).sortedBy { numberOf(it.number) ?: Float.MAX_VALUE }
    }

    fun noteFor(context: Context, released: Boolean, airingAt: Long?): String = when {
        released -> context.getString(R.string.episode_missing_note)
        airingAt != null -> context.getString(
            R.string.episode_airs_note,
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(airingAt * 1000))
        )
        else -> context.getString(R.string.episode_unreleased_note)
    }

    private fun numberOf(value: String): Float? =
        MediaNameAdapter.findEpisodeNumber(value) ?: value.toFloatOrNull()

    private fun wholeNumber(value: String): Int? =
        numberOf(value)?.takeIf { it % 1f == 0f }?.toInt()
}
