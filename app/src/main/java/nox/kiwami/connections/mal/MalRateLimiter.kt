package nox.kiwami.connections.mal

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object MalRateLimiter {
    private const val MIN_INTERVAL_MS = 1000L

    private val lock = Mutex()
    private var nextAllowedAt = 0L

    suspend fun acquire() = lock.withLock {
        val now = SystemClock.elapsedRealtime()
        val start = maxOf(now, nextAllowedAt)
        if (start > now) delay(start - now)
        nextAllowedAt = start + MIN_INTERVAL_MS
    }

    suspend fun backoff(delayMs: Long) = lock.withLock {
        nextAllowedAt = maxOf(nextAllowedAt, SystemClock.elapsedRealtime() + delayMs)
    }
}
