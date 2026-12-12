package nox.kiwami.connections.links

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import nox.kiwami.util.Logger

object TrackerLinkBackup {
    const val KEY = "tracker_links"

    private val json = Json { ignoreUnknownKeys = true }

    fun export(): Map<String, Any>? = try {
        val links = runBlocking(Dispatchers.IO) { LinkDatabase.get().links().getEverything() }
        if (links.isEmpty()) {
            null
        } else {
            links.associate { link ->
                "${link.trackerId}:${link.anilistId}" to mapOf(
                    "type" to "kotlin.String",
                    "value" to json.encodeToString(link)
                )
            }
        }
    } catch (e: Exception) {
        Logger.log(e)
        null
    }

    fun restore(prefs: Map<String, *>): Boolean = try {
        val links = prefs.values.mapNotNull { (it as? String)?.let { raw -> json.decodeFromString<TrackerLink>(raw) } }
        runBlocking(Dispatchers.IO) {
            val dao = LinkDatabase.get().links()
            dao.deleteAll()
            dao.upsertAll(links)
        }
        true
    } catch (e: Exception) {
        Logger.log(e)
        false
    }
}
