package nox.kiwami.notifications.airing

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import nox.kiwami.connections.anilist.AnilistGate
import nox.kiwami.notifications.subscription.SubscriptionHelper
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.util.Logger
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class AiringSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        PrefManager.init(applicationContext)
        val ids = requestedIds()
        if (ids.isEmpty()) return Result.success()

        val subscriptions = SubscriptionHelper.getSubscriptions()
        val active = ids.filter { id ->
            val sub = subscriptions[id]
            val keep = sub != null && sub.isAnime
            if (!keep) AiringAlarmScheduler.cancel(applicationContext, id)
            keep
        }
        if (active.isEmpty()) return Result.success()

        return try {
            val fetched = fetchNextAiring(active)
            val nowSec = System.currentTimeMillis() / 1000
            val pending = mutableListOf<Int>()
            active.forEach { id ->
                val next = fetched[id]
                val sub = subscriptions.getValue(id)
                when {
                    next == null -> AiringAlarmScheduler.removeFromStore(id)
                    next.second <= nowSec + 30 -> pending.add(id)
                    else -> AiringAlarmScheduler.schedule(
                        applicationContext,
                        AiringAlarmScheduler.Alarm(
                            mediaId = id,
                            name = sub.name,
                            image = sub.image,
                            banner = sub.banner,
                            episode = next.first,
                            airingAtSec = next.second
                        )
                    )
                }
            }
            val attempt = inputData.getInt(AiringAlarmScheduler.EXTRA_ATTEMPT, 0)
            if (pending.isNotEmpty() && attempt + 1 < MAX_ATTEMPTS) {
                AiringAlarmScheduler.enqueueRetry(applicationContext, pending, attempt + 1)
            }
            Result.success()
        } catch (e: Exception) {
            Logger.log(e)
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private fun requestedIds(): List<Int> {
        val batch = inputData.getIntArray(AiringAlarmScheduler.EXTRA_MEDIA_IDS)
        if (batch != null) return batch.filter { it >= 0 }.distinct()
        val single = inputData.getInt(AiringAlarmScheduler.EXTRA_MEDIA_ID, -1)
        return if (single >= 0) listOf(single) else emptyList()
    }

    private suspend fun fetchNextAiring(ids: List<Int>): Map<Int, Pair<Int, Long>?> {
        val result = mutableMapOf<Int, Pair<Int, Long>?>()
        for (chunk in ids.chunked(CHUNK_SIZE)) {
            val query = "{Page(perPage:$CHUNK_SIZE){media(id_in:[${chunk.joinToString(",")}]," +
                "type:ANIME){id nextAiringEpisode{episode airingAt}}}}"
            val payload = JSONObject().put("query", query).toString()
            val response = AnilistGate.background {
                AnilistGate.post(
                    HEADERS,
                    payload.toRequestBody("application/json; charset=utf-8".toMediaType()),
                    0
                )
            }
            if (response.code !in 200..299) throw Exception("AniList error ${response.code}")
            val media = JSONObject(response.text)
                .optJSONObject("data")
                ?.optJSONObject("Page")
                ?.optJSONArray("media")
                ?: throw Exception("AniList returned no media page")
            for (i in 0 until media.length()) {
                val item = media.getJSONObject(i)
                val next = item.optJSONObject("nextAiringEpisode")
                result[item.getInt("id")] = next?.let { it.getInt("episode") to it.getLong("airingAt") }
            }
        }
        return result
    }

    companion object {
        private const val CHUNK_SIZE = 50
        private const val MAX_ATTEMPTS = 6
        private val HEADERS = mapOf(
            "Content-Type" to "application/json; charset=utf-8",
            "Accept" to "application/json"
        )

        fun workName(mediaId: Int) = "airing_sync_$mediaId"
    }
}
