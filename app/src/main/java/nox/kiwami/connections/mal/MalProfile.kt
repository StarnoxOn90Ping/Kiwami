package nox.kiwami.connections.mal

import nox.kiwami.settings.saving.PrefManager

object MalProfile {
    private const val NAME = "mal_user_name"
    private const val PICTURE = "mal_user_picture"

    val name: String? get() = PrefManager.getCustomVal<String>(NAME, "").takeIf { it.isNotBlank() }

    val picture: String? get() = PrefManager.getCustomVal<String>(PICTURE, "").takeIf { it.isNotBlank() }

    suspend fun refresh(): Boolean {
        val result = MalApi.getUser()
        if (result !is MalResult.Success) return false
        PrefManager.setCustomVal(NAME, result.value.name)
        PrefManager.setCustomVal(PICTURE, result.value.picture.orEmpty())
        return true
    }

    fun clear() {
        PrefManager.setCustomVal(NAME, "")
        PrefManager.setCustomVal(PICTURE, "")
    }
}
