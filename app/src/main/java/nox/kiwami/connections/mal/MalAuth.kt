package nox.kiwami.connections.mal

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.tracking.ListSources
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.logError
import nox.kiwami.openLinkInBrowser
import okhttp3.FormBody
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object MalAuth {
    private const val REFRESH_MARGIN_MS = 5 * 60 * 1000L

    private enum class TokenResult { Success, Rejected, Failed }

    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Mutex()

    val isLoggedIn: Boolean get() = MalTokenStore.hasTokens

    fun startLogin(context: Context): Boolean {
        if (!MalConfig.isConfigured) return false
        val verifier = MalPkce.newVerifier()
        val state = MalPkce.newState()
        MalTokenStore.savePending(verifier, state)
        val url = MalConfig.AUTHORIZE_URL.toUri().buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", MalConfig.clientId)
            .appendQueryParameter("code_challenge", MalPkce.challengeFor(verifier))
            .appendQueryParameter("code_challenge_method", "plain")
            .appendQueryParameter("state", state)
            .appendQueryParameter("redirect_uri", MalConfig.REDIRECT_URI)
            .build()
        try {
            CustomTabsIntent.Builder().build().launchUrl(context, url)
        } catch (_: ActivityNotFoundException) {
            openLinkInBrowser(url.toString())
        }
        return true
    }

    suspend fun handleRedirect(uri: Uri): Boolean {
        val error = uri.getQueryParameter("error")
        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        val expectedState = MalTokenStore.pendingState()
        val verifier = MalTokenStore.pendingVerifier()
        MalTokenStore.clearPending()
        if (error != null || code.isNullOrEmpty() || verifier.isEmpty()) return false
        if (state.isNullOrEmpty() || state != expectedState) return false
        val form = FormBody.Builder()
            .add("client_id", MalConfig.clientId)
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("code_verifier", verifier)
            .add("redirect_uri", MalConfig.REDIRECT_URI)
            .build()
        return requestTokens(form) == TokenResult.Success
    }

    suspend fun validAccessToken(): String? = refreshLock.withLock {
        when {
            !MalTokenStore.hasTokens -> null
            isTokenFresh() -> MalTokenStore.accessToken
            else -> refreshLocked()
        }
    }

    suspend fun forceRefresh(rejectedToken: String): String? = refreshLock.withLock {
        when {
            !MalTokenStore.hasTokens -> null
            MalTokenStore.accessToken != rejectedToken && isTokenFresh() -> MalTokenStore.accessToken
            else -> refreshLocked()
        }
    }

    private fun isTokenFresh(): Boolean =
        MalTokenStore.expiresAt - System.currentTimeMillis() > REFRESH_MARGIN_MS

    private suspend fun refreshLocked(): String? {
        val form = FormBody.Builder()
            .add("client_id", MalConfig.clientId)
            .add("grant_type", "refresh_token")
            .add("refresh_token", MalTokenStore.refreshToken)
            .build()
        return when (requestTokens(form)) {
            TokenResult.Success -> MalTokenStore.accessToken
            TokenResult.Rejected -> {
                MalTokenStore.clearTokens()
                null
            }

            TokenResult.Failed -> MalTokenStore.accessToken.takeIf {
                MalTokenStore.expiresAt > System.currentTimeMillis()
            }
        }
    }

    fun logout() {
        MalTokenStore.clearTokens()
        MalTokenStore.clearPending()
        ListSources.invalidate()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                SyncQueue.exclusive(MalTracker.id) { SyncQueue.clear(MalTracker.id) }
            }
        }
    }

    private suspend fun requestTokens(form: FormBody): TokenResult = withContext(Dispatchers.IO) {
        try {
            val client = Injekt.get<NetworkHelper>().client
            val request = Request.Builder().url(MalConfig.TOKEN_URL).post(form).build()
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val token = json.decodeFromString<MalTokenResponse>(response.body.string())
                        MalTokenStore.saveTokens(
                            token.accessToken,
                            token.refreshToken,
                            token.expiresIn
                        )
                        TokenResult.Success
                    }

                    response.code == 400 || response.code == 401 -> TokenResult.Rejected
                    else -> TokenResult.Failed
                }
            }
        } catch (e: Exception) {
            logError(e)
            TokenResult.Failed
        }
    }
}
