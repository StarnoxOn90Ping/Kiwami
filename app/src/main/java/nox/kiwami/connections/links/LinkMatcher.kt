package nox.kiwami.connections.links

import kotlin.math.abs

object LinkMatcher {
    private const val MATCH_THRESHOLD = 60
    private const val SEARCH_THRESHOLD = 50

    private val formatFamilies = mapOf(
        "TV" to setOf("tv"),
        "TV_SHORT" to setOf("tv"),
        "MOVIE" to setOf("movie"),
        "SPECIAL" to setOf("special", "tv_special"),
        "OVA" to setOf("ova"),
        "ONA" to setOf("ona"),
        "MUSIC" to setOf("music"),
        "MANGA" to setOf("manga", "manhwa", "manhua", "oel", "doujinshi"),
        "NOVEL" to setOf("novel", "light_novel"),
        "ONE_SHOT" to setOf("one_shot")
    )

    fun score(subject: LinkSubject, candidate: LinkCandidate): MatchScore {
        var total = formatPoints(subject.format, candidate.mediaType)
        val yearDiff = if (subject.year != null && candidate.year != null) {
            abs(subject.year - candidate.year)
        } else {
            null
        }
        total += when (yearDiff) {
            null -> 0
            0 -> 25
            1 -> 10
            else -> 0
        }
        total += countPoints(subject.count, candidate.count)
        total += titlePoints(subject.titles, listOf(candidate.title) + candidate.altTitles)
        return MatchScore(total.coerceIn(0, 100), yearDiff != null && yearDiff > 1)
    }

    fun stateForIdMal(match: MatchScore): LinkState =
        if (match.score >= MATCH_THRESHOLD && !match.yearConflict) {
            LinkState.Matched
        } else {
            LinkState.Doubtful
        }

    fun isSearchAcceptable(match: MatchScore): Boolean =
        match.score >= SEARCH_THRESHOLD && !match.yearConflict

    fun normalize(title: String): String {
        val cleaned = StringBuilder(title.length)
        title.lowercase().forEach { cleaned.append(if (it.isLetterOrDigit()) it else ' ') }
        return cleaned.toString().trim().replace(Regex("\\s+"), " ")
    }

    private fun formatPoints(format: String?, mediaType: String?): Int {
        if (format == null || mediaType == null) return 0
        val family = formatFamilies[format] ?: return 0
        return if (mediaType.lowercase() in family) 30 else 0
    }

    private fun countPoints(first: Int?, second: Int?): Int {
        if (first == null || second == null || first <= 0 || second <= 0) return 0
        return if (first == second) 20 else -10
    }

    private fun titlePoints(subjectTitles: List<String>, candidateTitles: List<String>): Int {
        val subjectNormalized = subjectTitles.map(::normalize).filter { it.isNotEmpty() }
        val candidateNormalized = candidateTitles.map(::normalize).filter { it.isNotEmpty() }
        var best = 0
        for (a in subjectNormalized) {
            for (b in candidateNormalized) {
                if (a == b) return 25
                val similarity = tokenSimilarity(a, b)
                val points = when {
                    similarity >= 0.8 -> 15
                    similarity >= 0.5 -> 8
                    else -> 0
                }
                if (points > best) best = points
            }
        }
        return best
    }

    private fun tokenSimilarity(a: String, b: String): Double {
        val first = a.split(" ").toSet()
        val second = b.split(" ").toSet()
        val union = first.union(second).size
        if (union == 0) return 0.0
        return first.intersect(second).size.toDouble() / union
    }
}
