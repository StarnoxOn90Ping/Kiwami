package nox.kiwami.connections.anilist

import com.lagradost.nicehttp.NiceResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.client
import nox.kiwami.toast
import nox.kiwami.util.Logger
import okhttp3.RequestBody
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

object AnilistGate {
    enum class Priority { FOREGROUND, BACKGROUND }

    class RateLimited(val seconds: Long) : Exception("Rate limited. Try after $seconds seconds")

    private class Mark(val priority: Priority) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Mark>
    }

    private class Waiter(val priority: Priority) {
        val ready = CompletableDeferred<Unit>()
        var granted = false
    }

    private const val URL = "https://graphql.anilist.co/"
    private const val WINDOW_MS = 60_000L
    private const val SAFETY_MS = 250L
    private const val MAX_IN_FLIGHT = 3
    private const val DEFAULT_CAP = 24
    private const val MIN_CAP = 8
    private const val MAX_CAP = 80
    private const val BACKGROUND_SHARE = 8
    private const val MIN_BACKGROUND_CAP = 3
    private const val LOW_REMAINING = 5
    private const val LOW_ON_REQUESTS = 3
    private const val MAX_RETRIES = 2
    private const val MAX_WAIT_SEC = 70L
    private const val BACKGROUND_MAX_WAIT_SEC = 15L
    private const val NOTICE_GAP_MS = 20_000L

    private val backgroundMark = Mark(Priority.BACKGROUND)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val foregroundQueue = ArrayDeque<Waiter>()
    private val backgroundQueue = ArrayDeque<Waiter>()
    private val starts = ArrayDeque<Long>()
    private var inFlight = 0
    private var cap = DEFAULT_CAP
    private var holdUntilMs = 0L
    private var remaining = -1
    private var remainingAt = 0L
    private var resetAtMs = 0L
    private var lastNotice = 0L
    private var timer: Job? = null

    suspend fun <T> background(block: suspend () -> T): T =
        withContext(backgroundMark) { block() }

    suspend fun post(
        headers: Map<String, String>,
        body: RequestBody,
        cacheTime: Int? = null
    ): NiceResponse {
        val priority = coroutineContext[Mark]?.priority ?: Priority.FOREGROUND
        var retries = 0
        while (true) {
            val held = holdLeftSeconds()
            if (held > maxWait(priority)) throw giveUp(priority, held)
            acquire(priority)
            var holdSec = 0L
            val response = try {
                send(headers, body, cacheTime).also { holdSec = record(it) }
            } finally {
                release()
            }
            if (holdSec == 0L) return response
            if (priority == Priority.BACKGROUND || retries >= MAX_RETRIES || holdSec > MAX_WAIT_SEC) {
                throw giveUp(priority, holdSec)
            }
            retries++
        }
    }

    suspend fun isBackground(): Boolean = coroutineContext[Mark]?.priority == Priority.BACKGROUND

    fun holdUntilSeconds(): Long = synchronized(lock) { holdUntilMs / 1000 }

    fun lowOnRequests(): Boolean {
        val now = System.currentTimeMillis()
        return synchronized(lock) {
            holdUntilMs > now ||
                (remaining in 0..LOW_ON_REQUESTS && now - remainingAt < WINDOW_MS)
        }
    }

    private suspend fun send(
        headers: Map<String, String>,
        body: RequestBody,
        cacheTime: Int?
    ): NiceResponse =
        if (cacheTime == null) {
            client.post(URL, headers, requestBody = body)
        } else {
            client.post(URL, headers, requestBody = body, cacheTime = cacheTime)
        }

    private fun maxWait(priority: Priority): Long =
        if (priority == Priority.FOREGROUND) MAX_WAIT_SEC else BACKGROUND_MAX_WAIT_SEC

    private fun holdLeftSeconds(): Long {
        val now = System.currentTimeMillis()
        return synchronized(lock) { ((holdUntilMs - now + 999) / 1000).coerceAtLeast(0L) }
    }

    private fun giveUp(priority: Priority, seconds: Long): RateLimited {
        val now = System.currentTimeMillis()
        val notify = synchronized(lock) {
            val due = priority == Priority.FOREGROUND && now - lastNotice > NOTICE_GAP_MS
            if (due) lastNotice = now
            due
        }
        val error = RateLimited(seconds)
        if (notify) toast(error.message)
        return error
    }

    private fun record(response: NiceResponse): Long {
        val now = System.currentTimeMillis()
        val limit = response.headers["X-RateLimit-Limit"]?.toIntOrNull() ?: -1
        val left = response.headers["X-RateLimit-Remaining"]?.toIntOrNull() ?: -1
        val retry = response.headers["Retry-After"]?.toIntOrNull() ?: -1
        var reset = response.headers["X-RateLimit-Reset"]?.toLongOrNull() ?: 0L
        if (reset > 10_000_000_000L) reset /= 1000
        Logger.log("Remaining requests: $left")
        var waitSec = 0L
        synchronized(lock) {
            if (limit > 0) cap = (limit * 4 / 5).coerceIn(MIN_CAP, MAX_CAP)
            if (left >= 0) {
                remaining = left
                remainingAt = now
            }
            if (reset > 0) resetAtMs = reset * 1000
            if (response.code == 429) {
                val fromReset = if (reset * 1000 > now) (reset * 1000 - now + 999) / 1000 else 0L
                waitSec = when {
                    retry > 0 -> retry.toLong()
                    fromReset > 0 -> fromReset
                    else -> 60L
                }.coerceAtLeast(1L)
                holdUntilMs = maxOf(holdUntilMs, now + waitSec * 1000)
                starts.clear()
            }
        }
        return waitSec
    }

    private suspend fun acquire(priority: Priority) {
        val waiter = Waiter(priority)
        synchronized(lock) {
            if (priority == Priority.FOREGROUND) foregroundQueue.addLast(waiter)
            else backgroundQueue.addLast(waiter)
        }
        pump()
        try {
            waiter.ready.await()
        } catch (e: CancellationException) {
            synchronized(lock) {
                if (waiter.granted) {
                    inFlight--
                } else {
                    foregroundQueue.remove(waiter)
                    backgroundQueue.remove(waiter)
                }
            }
            pump()
            throw e
        }
    }

    private fun release() {
        synchronized(lock) { inFlight-- }
        pump()
    }

    private fun pump() {
        val granted = ArrayList<Waiter>()
        var wait = 0L
        synchronized(lock) {
            val now = System.currentTimeMillis()
            while (starts.isNotEmpty() && now - starts.first() >= WINDOW_MS) starts.removeFirst()
            while (inFlight < MAX_IN_FLIGHT) {
                val next = foregroundQueue.firstOrNull() ?: backgroundQueue.firstOrNull() ?: break
                val delayMs = delayFor(next.priority, now)
                if (delayMs > 0) {
                    wait = delayMs
                    break
                }
                if (next.priority == Priority.FOREGROUND) foregroundQueue.removeFirst()
                else backgroundQueue.removeFirst()
                next.granted = true
                inFlight++
                starts.addLast(now)
                granted.add(next)
            }
        }
        granted.forEach { it.ready.complete(Unit) }
        if (wait > 0) schedule(wait)
    }

    private fun delayFor(priority: Priority, now: Long): Long {
        if (holdUntilMs > now) return holdUntilMs - now
        val limit = if (priority == Priority.FOREGROUND) {
            cap
        } else {
            (cap - BACKGROUND_SHARE).coerceAtLeast(MIN_BACKGROUND_CAP)
        }
        if (starts.size >= limit) {
            val blocking = starts[starts.size - limit]
            return (blocking + WINDOW_MS - now + SAFETY_MS).coerceAtLeast(SAFETY_MS)
        }
        if (priority == Priority.BACKGROUND && remaining in 0..LOW_REMAINING && resetAtMs > now) {
            return resetAtMs - now + SAFETY_MS
        }
        return 0L
    }

    private fun schedule(ms: Long) {
        synchronized(lock) {
            timer?.cancel()
            timer = scope.launch {
                delay(ms)
                pump()
            }
        }
    }
}
