package nox.kiwami.connections.mal

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import nox.kiwami.logError
import nox.kiwami.openLinkInBrowser
import okhttp3.FormBody
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object MalAuth {
    private val json = Json { ignoreUnknownKeys = true }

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
        return requestTokens(form)
    }

    private suspend fun requestTokens(form: FormBody): Boolean = withContext(Dispatchers.IO) {
        try {
            val client = Injekt.get<NetworkHelper>().client
            val request = Request.Builder().url(MalConfig.TOKEN_URL).post(form).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val token = json.decodeFromString<MalTokenResponse>(response.body.string())
                MalTokenStore.saveTokens(token.accessToken, token.refreshToken, token.expiresIn)
                true
            }
        } catch (e: Exception) {
            logError(e)
            false
        }
    }
}
