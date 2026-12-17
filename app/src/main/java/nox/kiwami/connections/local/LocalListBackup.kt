package nox.kiwami.connections.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.util.Logger

object LocalListBackup {
    const val KEY = "local_list"

    private val json = Json { ignoreUnknownKeys = true }

    fun export(): Map<String, Any>? = try {
        val entries = runBlocking(Dispatchers.IO) { LinkDatabase.get().localList().getAll() }
        if (entries.isEmpty()) {
            null
        } else {
            entries.associate { entry ->
                entry.anilistId.toString() to mapOf(
                    "type" to "kotlin.String",
                    "value" to json.encodeToString(entry)
                )
            }
        }
    } catch (e: Exception) {
        Logger.log(e)
        null
    }

    fun restore(prefs: Map<String, *>): Boolean = try {
        val entries = prefs.values.mapNotNull {
            (it as? String)?.let { raw -> json.decodeFromString<LocalListEntry>(raw) }
        }
        runBlocking(Dispatchers.IO) {
            val dao = LinkDatabase.get().localList()
            dao.clear()
            dao.upsertAll(entries)
        }
        true
    } catch (e: Exception) {
        Logger.log(e)
        false
    }
}
