package nox.kiwami.connections.mal

import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

object MalTokenStore {
    val accessToken: String
        get() = PrefManager.getVal<String>(PrefName.MalAccessToken)

    val refreshToken: String
        get() = PrefManager.getVal<String>(PrefName.MalRefreshToken)

    val expiresAt: Long
        get() = PrefManager.getVal<Long>(PrefName.MalTokenExpiry)

    val hasTokens: Boolean
        get() = accessToken.isNotEmpty() && refreshToken.isNotEmpty()

    fun saveTokens(access: String, refresh: String, expiresInSeconds: Long) {
        PrefManager.setVal(PrefName.MalAccessToken, access)
        PrefManager.setVal(PrefName.MalRefreshToken, refresh)
        PrefManager.setVal(
            PrefName.MalTokenExpiry,
            System.currentTimeMillis() + expiresInSeconds * 1000L
        )
    }

    fun clearTokens() {
        PrefManager.removeVal(PrefName.MalAccessToken)
        PrefManager.removeVal(PrefName.MalRefreshToken)
        PrefManager.removeVal(PrefName.MalTokenExpiry)
    }

    fun savePending(verifier: String, state: String) {
        PrefManager.setVal(PrefName.MalPkceVerifier, verifier)
        PrefManager.setVal(PrefName.MalPkceState, state)
    }

    fun pendingVerifier(): String = PrefManager.getVal<String>(PrefName.MalPkceVerifier)

    fun pendingState(): String = PrefManager.getVal<String>(PrefName.MalPkceState)

    fun clearPending() {
        PrefManager.removeVal(PrefName.MalPkceVerifier)
        PrefManager.removeVal(PrefName.MalPkceState)
    }
}
