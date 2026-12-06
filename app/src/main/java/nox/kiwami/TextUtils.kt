package nox.kiwami

import nox.kiwami.parsers.ShowResponse
import nox.kiwami.util.Logger
import java.util.Locale
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.min

fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
    if (lhs == rhs) {
        return 0
    }
    if (lhs.isEmpty()) {
        return rhs.length
    }
    if (rhs.isEmpty()) {
        return lhs.length
    }

    val lhsLength = lhs.length + 1
    val rhsLength = rhs.length + 1

    var cost = IntArray(lhsLength) { it }
    var newCost = IntArray(lhsLength)

    for (i in 1 until rhsLength) {
        newCost[0] = i
        val rhsChar = rhs[i - 1]

        for (j in 1 until lhsLength) {
            val match = if (lhs[j - 1] == rhsChar) 0 else 1

            val costReplace = cost[j - 1] + match
            val costInsert = cost[j] + 1
            val costDelete = newCost[j - 1] + 1

            newCost[j] = min(min(costInsert, costDelete), costReplace)
        }

        val swap = cost
        cost = newCost
        newCost = swap
    }

    return cost[lhsLength - 1]
}

fun List<ShowResponse>.sortByTitle(string: String): List<ShowResponse> {
    val list = ArrayList(this)
    list.sortByTitle(string)
    return list
}

fun MutableList<ShowResponse>.sortByTitle(string: String) {
    if (isEmpty()) return
    val targetLower = string.lowercase()
    val scored = Array(size) { i ->
        i to levenshtein(targetLower, get(i).name.lowercase())
    }
    scored.sortBy { it.second }
    val maxCount = min(size, 25)
    val original = ArrayList(this)
    clear()
    for (i in 0 until maxCount) {
        val entry = scored[i]
        if (entry.second <= 18) {
            add(original[entry.first])
        }
    }
}

fun String.findBetween(a: String, b: String): String? {
    val string = substringAfter(a, "").substringBefore(b, "")
    return string.ifEmpty { null }
}

fun getYoutubeId(url: String): String {
    val regex =
        """(?:youtube\.com/(?:[^/]+/.+/|(?:v|e(?:mbed)?)/|.*[?&]v=)|(?:youtu\.be|youtube\.com)/)([^"&?/\s]{11})|youtube\.com/""".toRegex()
    val matchResult = regex.find(url)
    return matchResult?.groupValues?.getOrNull(1) ?: ""
}

fun getLanguageCode(language: String): CharSequence {
    val locales = Locale.getAvailableLocales()
    for (locale in locales) {
        if (locale.displayLanguage.equals(language, ignoreCase = true)) {
            val lang: CharSequence = locale.language
            return lang

        }
    }
    val out: CharSequence = "null"
    return out
}

fun getLanguageName(language: String): String? {
    val locales = Locale.getAvailableLocales()
    for (locale in locales) {
        if (locale.language.equals(language, ignoreCase = true)) {
            return locale.displayLanguage
        }
    }
    return null
}

@OptIn(ExperimentalEncodingApi::class)
fun String.decodeBase64ToString(): String {
    return try {
        String(Base64.decode(this), Charsets.UTF_8)
    } catch (e: Exception) {
        Logger.log(e)
        ""
    }
}
