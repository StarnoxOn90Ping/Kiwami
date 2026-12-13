package nox.kiwami.connections.links

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import nox.kiwami.R

enum class CheckFailure(@StringRes val message: Int) {
    Title(R.string.link_failed_title),
    Offline(R.string.link_failed_offline),
    Auth(R.string.link_failed_auth),
    Busy(R.string.link_failed_busy),
    Service(R.string.link_failed_service)
}

object LinkCheckFailures {
    private val failures = MutableStateFlow<Map<Int, CheckFailure>>(emptyMap())

    fun observe(anilistId: Int): Flow<CheckFailure?> =
        failures.map { it[anilistId] }.distinctUntilChanged()

    fun get(anilistId: Int): CheckFailure? = failures.value[anilistId]

    fun set(anilistId: Int, failure: CheckFailure) {
        failures.update { it + (anilistId to failure) }
    }

    fun clear(anilistId: Int) {
        failures.update { it - anilistId }
    }

    fun forCode(code: Int?): CheckFailure = when (code) {
        null -> CheckFailure.Offline
        401, 403 -> CheckFailure.Auth
        429 -> CheckFailure.Busy
        else -> CheckFailure.Service
    }
}
