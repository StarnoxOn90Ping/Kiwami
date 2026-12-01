package nox.kiwami.media.anime

import android.content.Context
import nox.kiwami.R
import nox.kiwami.media.EpisodeReference
import nox.kiwami.media.Media
import nox.kiwami.media.MediaNameAdapter
import nox.kiwami.media.ReferenceEpisode
import nox.kiwami.media.TrackerList
import nox.kiwami.util.Logger
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EpisodePlaceholders {
    const val KEY = "availability"
    const val MISSING = "missing"
    const val UNRELEASED = "unreleased"

    fun Episode.availability(): String? = extra?.get(KEY)

    fun Episode.isPlaceholder(): Boolean = availability() != null

    fun Episode.isUnreleased(): Boolean = availability() == UNRELEASED

    fun merge(
        context: Context,
        media: Media,
        sourceEpisodes: Collection<Episode>,
        page: List<Episode>,
        firstPage: Boolean,
        lastPage: Boolean
    ): List<Episode> {
        if (page.isEmpty()) return page

        val reference = EpisodeReference.build(media)
        if (reference.isEmpty()) return page

        if (TrackerList.isActive()) return markUnreleased(context, page, reference)
        if (sourceEpisodes.isEmpty()) return page

        val fromSource = sourceEpisodes.mapNotNull { wholeNumber(it.number) }.toSet()
        if (fromSource.isEmpty()) return page
        val referenceLast = reference.last().number
        val inRange = fromSource.count { it in 1..referenceLast }
        if (inRange * 2 < fromSource.size) return page

        val pageNumbers = page.map { numberOf(it.number) }
        if (pageNumbers.any { it == null }) return page
        val numbers = pageNumbers.map { it!! }
        if (numbers.zipWithNext().any { (a, b) -> b < a }) return page

        Logger.log(
            "Episodes : source=${sourceEpisodes.map { it.number }} " +
                "visible=${page.map { it.number }} reference=1..$referenceLast"
        )

        val visible = page.mapNotNull { wholeNumber(it.number) }.toSet()
        val low = if (firstPage) 1f else numbers.first()
        val high = if (lastPage) Float.MAX_VALUE else numbers.last()

        val added = reference
            .filter { it.number.toFloat() in low..high && it.number !in visible }
            .map { placeholder(context, it) }
        if (added.isEmpty()) return page

        return (page + added).sortedBy { numberOf(it.number) ?: Float.MAX_VALUE }
    }

    private fun markUnreleased(
        context: Context,
        page: List<Episode>,
        reference: List<ReferenceEpisode>
    ): List<Episode> {
        val upcoming = reference.filterNot { it.released }.associateBy { it.number }
        if (upcoming.isEmpty()) return page
        return page.map { episode ->
            val ref = wholeNumber(episode.number)?.let { upcoming[it] }
            if (ref == null) episode else placeholder(context, ref)
        }
    }

    private fun placeholder(context: Context, ref: ReferenceEpisode): Episode = Episode(
        number = ref.number.toString(),
        title = ref.title,
        desc = noteFor(context, ref.released, ref.airingAt, ref.airDate),
        thumb = ref.thumb,
        date = if (ref.released) ref.airDate else null,
        extra = mapOf(KEY to if (ref.released) MISSING else UNRELEASED)
    )

    fun noteFor(context: Context, released: Boolean, airingAt: Long?, airDate: String?): String {
        if (released) return context.getString(R.string.episode_missing_note)
        val format = DateFormat.getDateInstance(DateFormat.MEDIUM)
        val date = when {
            airingAt != null -> format.format(Date(airingAt * 1000))
            !airDate.isNullOrBlank() -> parseDay(airDate)?.let { format.format(it) }
            else -> null
        }
        return if (date != null) {
            context.getString(R.string.episode_airs_note, date)
        } else {
            context.getString(R.string.episode_unreleased_note)
        }
    }

    private fun parseDay(value: String): Date? = try {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value.take(10))
    } catch (e: Exception) {
        null
    }

    private fun numberOf(value: String): Float? =
        MediaNameAdapter.findEpisodeNumber(value) ?: value.toFloatOrNull()

    private fun wholeNumber(value: String): Int? =
        numberOf(value)?.takeIf { it % 1f == 0f }?.toInt()
}
