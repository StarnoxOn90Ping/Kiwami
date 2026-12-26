package nox.kiwami.home.pill

import android.content.Intent
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import nox.kiwami.R
import nox.kiwami.calendar.AiringCalendarActivity
import nox.kiwami.calendar.CalendarPrefs
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistGate
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.home.pill.InfoPillStore.AiringItem
import nox.kiwami.isOnline
import nox.kiwami.media.Media
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Serializable
import java.util.Calendar

class InfoPillController(
    private val ctx: Context,
    private val owner: LifecycleOwner,
    private val model: AnilistHomeViewModel
) {

    enum class Action { CALENDAR, DICE }
    data class Page(val text: String, val index: Int, val count: Int, val action: Action?, val suffix: String)
    var page by mutableStateOf<Page?>(null)
        private set

    private sealed interface Card {
        val key: String

        data class UpNext(val item: AiringItem) : Card { override val key = "next" }
        data class AiringToday(val total: Int, val aired: Int) : Card { override val key = "airing" }
        data class TimeToday(val minutes: WatchTimeTracker.Minutes) : Card { override val key = "time" }
        data class Backlog(val total: Int, val stale: Int, val reliable: Boolean) : Card { override val key = "backlog" }
        object Lucky : Card { override val key = "lucky" }
    }

    private var cards: List<Card> = emptyList()
    private var index = 0

    private var cachedAiring: List<AiringItem> = emptyList()
    private var planned: InfoPillStore.PlannedSnapshot? = null
    private var refreshingAiring = false
    private var lastLuckyId = -1

    private var released = false
    private var ticks = 0

    fun start() {
        cachedAiring = InfoPillStore.loadAiring()?.items ?: emptyList()
        planned = InfoPillStore.loadPlanned()

        model.getAnimeContinue().observe(owner) { maybeRefreshAiring(); rebuild() }
        model.getAnimePlanned().observe(owner) { onPlannedChanged(); maybeRefreshAiring(); rebuild() }
        model.getMangaPlanned().observe(owner) { onPlannedChanged(); rebuild() }

        rebuild()
    }

    fun release() {
        released = true
    }

    fun onReturn() {
        if (released) return
        maybeRefreshAiring()
        rebuild()
    }

    private fun updatedSec(m: Media): Long {
        val v = m.userUpdatedAt ?: 0L
        return if (v > 100_000_000_000L) v / 1000 else v
    }

    private fun onPlannedChanged() {
        val a = model.getAnimePlanned().value
        val m = model.getMangaPlanned().value
        if (a == null && m == null) return
        val old = planned ?: InfoPillStore.loadPlanned()
        val snap = InfoPillStore.PlannedSnapshot(
            System.currentTimeMillis(),
            a?.filter { it.id > 0 }?.map { updatedSec(it) } ?: old?.anime ?: emptyList(),
            m?.filter { it.id > 0 }?.map { updatedSec(it) } ?: old?.manga ?: emptyList()
        )
        planned = snap
        InfoPillStore.savePlanned(snap)
    }

    private fun maybeRefreshAiring() {
        if (released || refreshingAiring || !isOnline(ctx)) return
        val ids = (model.getAnimeContinue().value.orEmpty() + model.getAnimePlanned().value.orEmpty())
            .filter {
                if (it.id <= 0) return@filter false
                val st = it.status?.uppercase() ?: return@filter true
                st.contains("RELEASING") || st.contains("NOT")
            }
            .map { it.id }.distinct().sorted()
        if (ids.isEmpty()) return

        val key = ids.hashCode()
        val now = System.currentTimeMillis()
        val cache = InfoPillStore.loadAiring()
        if (cache != null && cache.idsKey == key && now - cache.fetchedAtMs < AIRING_REFRESH_MS) return

        refreshingAiring = true
        owner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val from = startOfToday() / 1000 - 1
                val to = now / 1000 + 7 * 24 * 3600
                val items = AnilistGate.background { Anilist.query.airingScheduleFor(ids, from, to) }
                    .map { (m, ep, at) -> AiringItem(m.id, m.userPreferredName, ep, at) }
                // a failed request comes back empty: do not wipe good data because of it
                val keepOld = items.isEmpty() &&
                        cache?.items?.any { it.airingAtSec * 1000 > now } == true
                if (!keepOld) {
                    InfoPillStore.saveAiring(InfoPillStore.AiringCache(now, key, items))
                    withContext(Dispatchers.Main) {
                        cachedAiring = items
                        rebuild()
                    }
                }
            } catch (e: Exception) {
                Logger.log(e)
            } finally {
                refreshingAiring = false
            }
        }
    }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun luckyPool(): List<Media> {
        val anime = model.getAnimePlanned().value.orEmpty().filter { it.id > 0 }
        return anime.ifEmpty { model.getMangaPlanned().value.orEmpty().filter { it.id > 0 } }
    }

    private fun buildCards(): List<Card> {
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000
        val airing = InfoPillStore.allAiring(cachedAiring)

        val upNext = airing.filter { it.airingAtSec > nowSec }.minByOrNull { it.airingAtSec }
            ?.let { Card.UpNext(it) }
        val soon = upNext != null && upNext.item.airingAtSec - nowSec <= SOON_SECONDS

        val dayStart = startOfToday() / 1000
        val today = airing.filter { it.airingAtSec in dayStart until dayStart + 24 * 3600 }
        val airingToday = if (today.isEmpty()) null
        else Card.AiringToday(today.size, today.count { it.airingAtSec <= nowSec })

        val minutes = WatchTimeTracker.todayMinutes()
        val time = if (minutes.total >= 1) Card.TimeToday(minutes) else null

        val backlog = planned?.let { p ->
            val total = p.anime.size + p.manga.size
            if (total == 0) null else {
                val all = p.anime + p.manga
                val known = all.count { it > 0 }
                val reliable = known * 2 >= total
                val limit = nowSec - 30L * 24 * 3600
                Card.Backlog(total, all.count { it in 1..limit }, reliable)
            }
        }

        val lucky = if (isOnline(ctx) && luckyPool().isNotEmpty()) Card.Lucky else null

        return listOfNotNull(
            upNext.takeIf { soon },
            airingToday,
            time,
            upNext.takeIf { !soon },
            backlog,
            lucky
        )
    }

    private fun rebuild() {
        if (released) return
        val previousKey = cards.getOrNull(index)?.key
        cards = buildCards()
        index = cards.indexOfFirst { it.key == previousKey }.takeIf { it >= 0 } ?: 0
        publish()
    }

    private fun publish() {
        val card = cards.getOrNull(index)
        page = if (card == null) null else {
            val action = when (card) {
                is Card.UpNext -> Action.CALENDAR
                Card.Lucky -> Action.DICE
                else -> null
            }
            val suffix = if (card is Card.UpNext) {
                val left = card.item.airingAtSec - System.currentTimeMillis() / 1000
                ctx.getString(R.string.pill_up_next_suffix, card.item.episode, countdown(left))
            } else ""
            Page(render(card).toString(), index, cards.size, action, suffix)
        }
    }

    private fun render(card: Card): CharSequence {
        val r = ctx.resources
        return when (card) {
            is Card.UpNext -> card.item.name
            is Card.AiringToday -> when {
                card.aired == 0 -> r.getQuantityString(R.plurals.pill_airing_today, card.total, card.total)
                card.aired >= card.total -> r.getQuantityString(R.plurals.pill_airing_today_done, card.total, card.total)
                else -> ctx.getString(R.string.pill_airing_today_partial, card.total, card.aired)
            }

            is Card.TimeToday -> {
                val m = card.minutes
                when {
                    m.manga == 0 -> ctx.getString(R.string.pill_time_watched, minutesText(m.anime))
                    m.anime == 0 -> ctx.getString(R.string.pill_time_read, minutesText(m.manga))
                    else -> ctx.getString(R.string.pill_time_both, minutesText(m.total))
                }
            }

            is Card.Backlog -> when {
                !card.reliable -> ctx.getString(R.string.pill_backlog_plain, card.total)
                card.stale > 0 -> ctx.getString(R.string.pill_backlog_stale, card.total, card.stale)
                else -> ctx.getString(R.string.pill_backlog_fresh, card.total)
            }

            Card.Lucky -> ctx.getString(R.string.pill_lucky)
        }
    }

    private fun minutesText(min: Int): String = when {
        min < 60 -> "${min}m"
        min % 60 == 0 -> "${min / 60}h"
        else -> "${min / 60}h ${min % 60}m"
    }

    private fun countdown(sec: Long): String {
        val s = sec.coerceAtLeast(0)
        val days = s / 86_400
        val hours = (s % 86_400) / 3600
        val mins = (s % 3600) / 60
        return when {
            days >= 1 -> "${days}d ${hours}h"
            hours >= 1 -> "${hours}h ${mins}m"
            s >= 120 -> "${mins}m"
            s >= 60 -> "${mins}m ${s % 60}s"
            else -> "${s}s"
        }
    }

    fun tick() {
        if (released) return
        ticks++
        val card = cards.getOrNull(index)
        if (ticks % 30 == 0 || (card == null && ticks % 5 == 0)) rebuild()
        else if (card is Card.UpNext) {
            if (card.item.airingAtSec <= System.currentTimeMillis() / 1000) rebuild() else publish()
        }
    }

    fun move(forward: Boolean) {
        if (cards.size < 2) return
        index = (index + (if (forward) 1 else cards.size - 1)) % cards.size
        publish()
    }

    fun runAction() {
        when (cards.getOrNull(index)) {
            is Card.UpNext -> ctx.startActivity(
                Intent(ctx, AiringCalendarActivity::class.java)
                    .putExtra(AiringCalendarActivity.EXTRA_CATEGORY, CalendarPrefs.CATEGORY_ANIME)
            )
            Card.Lucky -> pickRandom()
            else -> Unit
        }
    }

    private fun pickRandom() {
        if (!isOnline(ctx)) {
            rebuild()
            return
        }
        val pool = luckyPool()
        if (pool.isEmpty()) return
        val choices = if (pool.size > 1) pool.filter { it.id != lastLuckyId } else pool
        val media = choices.random()
        lastLuckyId = media.id
        ctx.startActivity(
            Intent(ctx, MediaDetailsActivity::class.java).putExtra("media", media as Serializable)
        )
    }

    private companion object {
        const val SOON_SECONDS = 3 * 3600L
        const val AIRING_REFRESH_MS = 30 * 60_000L
    }
}
