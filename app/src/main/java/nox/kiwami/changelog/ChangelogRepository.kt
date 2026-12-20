package nox.kiwami.changelog

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import nox.kiwami.Mapper
import nox.kiwami.client
import nox.kiwami.util.Logger
import java.io.File

object ChangelogRepository {
    private const val RELEASES_URL =
        "https://api.github.com/repos/StarnoxOn90Ping/Kiwami/releases?per_page=30"
    private const val CACHE_NAME = "changelog_cache.json"

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tagName: String,
        val prerelease: Boolean = false,
        val draft: Boolean = false,
        val body: String? = null
    )

    suspend fun load(context: Context, timeoutMs: Long? = null): List<ChangelogRelease>? = withContext(Dispatchers.IO) {
        val cache = File(context.filesDir, CACHE_NAME)
        var text: String? = null
        try {
            val res = withTimeoutOrNull(timeoutMs ?: Long.MAX_VALUE) { client.get(RELEASES_URL) }
            if (res != null && res.code == 200) {
                text = res.text
                cache.writeText(res.text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.log("Changelog fetch failed: ${e.message}")
        }
        if (text == null && cache.exists()) text = cache.readText()
        text?.let { parse(it) }
    }

    private fun parse(text: String): List<ChangelogRelease>? = try {
        Mapper.json.decodeFromString<List<ReleaseDto>>(text)
            .filterNot { it.draft }
            .map { ChangelogParser.parse(it.tagName, it.prerelease, it.body) }
    } catch (e: Exception) {
        Logger.log("Changelog parse failed: ${e.message}")
        null
    }
}
