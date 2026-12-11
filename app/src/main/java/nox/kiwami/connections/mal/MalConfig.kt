package nox.kiwami.connections.mal

import nox.kiwami.BuildConfig

object MalConfig {
    val clientId: String = BuildConfig.MAL_CLIENT_ID
    val isConfigured: Boolean get() = clientId.isNotBlank()

    const val REDIRECT_URI = "kiwami://mal"
    const val AUTHORIZE_URL = "https://myanimelist.net/v1/oauth2/authorize"
    const val TOKEN_URL = "https://myanimelist.net/v1/oauth2/token"
}
