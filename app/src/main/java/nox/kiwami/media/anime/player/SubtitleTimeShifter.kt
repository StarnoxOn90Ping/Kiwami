package nox.kiwami.media.anime.player

import java.util.Locale

internal object SubtitleTimeShifter {
    private val srtVttRegex = Regex("""^(\d{1,2}:\d{2}:\d{2}[,\.]\d{3}|\d{2}:\d{2}[,\.]\d{3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[,\.]\d{3}|\d{2}:\d{2}[,\.]\d{3})(.*)$""")
    private val assDialogueRegex = Regex("""^(Dialogue:\s*[^,]+,)(\d+:\d{2}:\d{2}\.\d{2}),(\d+:\d{2}:\d{2}\.\d{2})(,.*)$""", RegexOption.IGNORE_CASE)

    fun shift(content: String, format: String, delayMs: Long): String {
        if (delayMs == 0L) return content

        fun shiftSrtVttTime(timeStr: String): String {
            val isComma = timeStr.contains(",")
            val delimiter = if (isComma) "," else "."
            val cleanStr = timeStr.trim().replace(",", ".")
            val parts = cleanStr.split(":", ".")
            val hours: Long
            val mins: Long
            val secs: Long
            val millis: Long
            if (parts.size == 4) {
                hours = parts[0].toLongOrNull() ?: 0L
                mins = parts[1].toLongOrNull() ?: 0L
                secs = parts[2].toLongOrNull() ?: 0L
                millis = parts[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            } else if (parts.size == 3) {
                hours = 0L
                mins = parts[0].toLongOrNull() ?: 0L
                secs = parts[1].toLongOrNull() ?: 0L
                millis = parts[2].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            } else return timeStr

            val totalMs = (hours * 3600000L) + (mins * 60000L) + (secs * 1000L) + millis
            val newTotalMs = (totalMs + delayMs).coerceAtLeast(0L)

            val newHours = newTotalMs / 3600000L
            val newMins = (newTotalMs % 3600000L) / 60000L
            val newSecs = (newTotalMs % 60000L) / 1000L
            val newMillis = newTotalMs % 1000L

            return "%02d:%02d:%02d%s%03d".format(newHours, newMins, newSecs, delimiter, newMillis)
        }

        fun shiftAssTime(timeStr: String): String {
            val parts = timeStr.trim().split(":", ".")
            if (parts.size != 4) return timeStr
            val hours = parts[0].toLongOrNull() ?: 0L
            val mins = parts[1].toLongOrNull() ?: 0L
            val secs = parts[2].toLongOrNull() ?: 0L
            val centis = parts[3].padEnd(2, '0').take(2).toLongOrNull() ?: 0L

            val totalMs = (hours * 3600000L) + (mins * 60000L) + (secs * 1000L) + (centis * 10L)
            val newTotalMs = (totalMs + delayMs).coerceAtLeast(0L)

            val newHours = newTotalMs / 3600000L
            val newMins = (newTotalMs % 3600000L) / 60000L
            val newSecs = (newTotalMs % 60000L) / 1000L
            val newCentis = (newTotalMs % 1000L) / 10L

            return "%d:%02d:%02d.%02d".format(newHours, newMins, newSecs, newCentis)
        }

        return when (format.uppercase(Locale.ROOT)) {
            "ASS", "SSA" -> {
                content.lines().joinToString("\n") { line ->
                    val match = assDialogueRegex.find(line.trim())
                    if (match != null) {
                        val prefix = match.groupValues[1]
                        val start = shiftAssTime(match.groupValues[2])
                        val end = shiftAssTime(match.groupValues[3])
                        val suffix = match.groupValues[4]
                        "$prefix$start,$end$suffix"
                    } else {
                        line
                    }
                }
            }
            else -> {
                content.lines().joinToString("\n") { line ->
                    val trimmed = line.trim()
                    val match = srtVttRegex.find(trimmed)
                    if (match != null) {
                        val start = shiftSrtVttTime(match.groupValues[1])
                        val end = shiftSrtVttTime(match.groupValues[2])
                        val extra = match.groupValues[3]
                        "$start --> $end$extra"
                    } else {
                        line
                    }
                }
            }
        }
    }
}
