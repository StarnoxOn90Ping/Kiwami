package nox.kiwami.home.streak

import android.content.Context
import nox.kiwami.R
import kotlin.random.Random

internal class StreakLines(private val ctx: Context) {
    private var lastRawLine = ""

    private fun band(count: Int) = when {
        count <= 0 -> 0
        count == 1 -> 1
        count < 7 -> 2
        count < 14 -> 3
        count < 30 -> 4
        count < 60 -> 5
        count < 100 -> 6
        count < 200 -> 7
        count < 365 -> 8
        else -> 9
    }

    fun pickLine(s: StreakManager.Snapshot): String {
        val res = when (s.status) {
            StreakManager.Status.NONE -> R.array.streak_lines_none
            StreakManager.Status.LOST -> R.array.streak_lines_lost
            StreakManager.Status.AT_RISK -> R.array.streak_lines_at_risk
            StreakManager.Status.GRACE -> R.array.streak_lines_grace
            StreakManager.Status.ACTIVE -> when (band(s.count)) {
                1 -> R.array.streak_lines_day1
                2 -> R.array.streak_lines_early
                3 -> R.array.streak_lines_week
                4 -> R.array.streak_lines_fortnight
                5 -> R.array.streak_lines_month
                6 -> R.array.streak_lines_m60
                7 -> R.array.streak_lines_m100
                8 -> R.array.streak_lines_m200
                else -> R.array.streak_lines_m365
            }
        }
        val lines = ctx.resources.getStringArray(res)
        val pool = lines.filter { it != lastRawLine }.ifEmpty { lines.toList() }
        val raw = pool[Random.nextInt(pool.size)]
        lastRawLine = raw
        return raw.replace("{n}", s.count.toString())
    }
}
