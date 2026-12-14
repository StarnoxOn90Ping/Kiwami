package nox.kiwami.connections.mal

import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException

object MalApi {
    private const val MAX_ATTEMPTS = 3
    private const val PAGE_SIZE = 100
    private const val HOME_LIMIT = 50
    private const val MAX_OFFSET = 20000
    private const val DEFAULT_BACKOFF_MS = 5000L

    private val baseUrl = "https://api.myanimelist.net/v2/".toHttpUrl()
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private sealed interface Attempt {
        data class Done(val result: MalResult<String>) : Attempt
        data object Reauth : Attempt
        data class Retry(val delayMs: Long) : Attempt
    }

    suspend fun getList(isAnime: Boolean): MalResult<List<MalListItem>> {
        val items = mutableListOf<MalListItem>()
        var offset = 0
        while (offset <= MAX_OFFSET) {
            val url = baseUrl.newBuilder()
                .addPathSegments("users/@me/${kind(isAnime)}list")
                .addQueryParameter("fields", "list_status,${mediaFields(isAnime)}")
                .addQueryParameter("limit", PAGE_SIZE.toString())
                .addQueryParameter("offset", offset.toString())
                .addQueryParameter("nsfw", "true")
                .build()
            val page = when (val result = send { authed(it, url).get().build() }.decoded<MalListPage>()) {
                is MalResult.Success -> result.value
                is MalResult.Failure -> return result
            }
            items += page.data
            if (page.paging?.next == null || page.data.isEmpty()) break
            offset += PAGE_SIZE
        }
        return MalResult.Success(items)
    }

    suspend fun getListByStatus(
        isAnime: Boolean,
        status: String,
        limit: Int = HOME_LIMIT
    ): MalResult<List<MalListItem>> {
        val url = baseUrl.newBuilder()
            .addPathSegments("users/@me/${kind(isAnime)}list")
            .addQueryParameter("status", status)
            .addQueryParameter("sort", "list_updated_at")
            .addQueryParameter("fields", "list_status")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("nsfw", "true")
            .build()
        return when (val result = send { authed(it, url).get().build() }.decoded<MalListPage>()) {
            is MalResult.Success -> MalResult.Success(result.value.data)
            is MalResult.Failure -> result
        }
    }

    suspend fun getUser(): MalResult<MalUser> {
        val url = baseUrl.newBuilder()
            .addPathSegments("users/@me")
            .build()
        return send { authed(it, url).get().build() }.decoded()
    }

    suspend fun getMedia(id: Int, isAnime: Boolean): MalResult<MalMedia> {
        val url = baseUrl.newBuilder()
            .addPathSegments("${kind(isAnime)}/$id")
            .addQueryParameter("fields", "${mediaFields(isAnime)},my_list_status")
            .build()
        return send { authed(it, url).get().build() }.decoded()
    }

    suspend fun updateEntry(
        id: Int,
        isAnime: Boolean,
        update: MalEntryUpdate
    ): MalResult<MalListStatus> {
        val url = baseUrl.newBuilder()
            .addPathSegments("${kind(isAnime)}/$id/my_list_status")
            .build()
        val form = toForm(update, isAnime)
        return send { authed(it, url).put(form).build() }.decoded()
    }

    suspend fun deleteEntry(id: Int, isAnime: Boolean): MalResult<Unit> {
        val url = baseUrl.newBuilder()
            .addPathSegments("${kind(isAnime)}/$id/my_list_status")
            .build()
        return when (val result = send { authed(it, url).delete().build() }) {
            is MalResult.Success -> MalResult.Success(Unit)
            is MalResult.Failure ->
                if (result.code == 404) MalResult.Success(Unit) else result
        }
    }

    suspend fun search(
        query: String,
        isAnime: Boolean,
        limit: Int = 10
    ): MalResult<List<MalListItem>> {
        val url = baseUrl.newBuilder()
            .addPathSegments(kind(isAnime))
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("fields", mediaFields(isAnime))
            .addQueryParameter("nsfw", "true")
            .build()
        return when (val result = send { authed(it, url).get().build() }.decoded<MalListPage>()) {
            is MalResult.Success -> MalResult.Success(result.value.data)
            is MalResult.Failure -> result
        }
    }

    private fun kind(isAnime: Boolean) = if (isAnime) "anime" else "manga"

    private fun mediaFields(isAnime: Boolean) =
        if (isAnime) {
            "id,title,main_picture,alternative_titles,start_date,media_type,status,num_episodes"
        } else {
            "id,title,main_picture,alternative_titles,start_date,media_type,status,num_volumes,num_chapters"
        }

    private fun authed(token: String, url: HttpUrl) =
        Request.Builder().url(url).header("Authorization", "Bearer $token")

    private fun toForm(update: MalEntryUpdate, isAnime: Boolean): FormBody {
        val form = FormBody.Builder()
        update.status?.let { form.add("status", it) }
        update.score?.let { form.add("score", it.toString()) }
        update.priority?.let { form.add("priority", it.toString()) }
        update.comments?.let { form.add("comments", it) }
        update.startDate?.let { form.add("start_date", it) }
        update.finishDate?.let { form.add("finish_date", it) }
        if (isAnime) {
            update.progress?.let { form.add("num_watched_episodes", it.toString()) }
            update.repeating?.let { form.add("is_rewatching", it.toString()) }
            update.repeatCount?.let { form.add("num_times_rewatched", it.toString()) }
        } else {
            update.progress?.let { form.add("num_chapters_read", it.toString()) }
            update.volumes?.let { form.add("num_volumes_read", it.toString()) }
            update.repeating?.let { form.add("is_rereading", it.toString()) }
            update.repeatCount?.let { form.add("num_times_reread", it.toString()) }
        }
        return form.build()
    }

    private suspend fun send(build: (String) -> Request): MalResult<String> =
        withContext(Dispatchers.IO) { execute(build) }

    private suspend fun execute(build: (String) -> Request): MalResult<String> {
        var token = MalAuth.validAccessToken()
            ?: return MalResult.Failure(401, "Not logged in")
        var refreshed = false
        var attempt = 0
        while (true) {
            attempt++
            MalRateLimiter.acquire()
            val outcome = try {
                val client = Injekt.get<NetworkHelper>().client
                client.newCall(build(token)).execute().use { response ->
                    val body = response.body.string()
                    when {
                        response.isSuccessful -> Attempt.Done(MalResult.Success(body))
                        response.code == 401 && !refreshed -> Attempt.Reauth
                        (response.code == 429 || response.code == 503) && attempt < MAX_ATTEMPTS ->
                            Attempt.Retry(retryDelay(response, attempt))

                        else -> Attempt.Done(MalResult.Failure(response.code, body.take(300)))
                    }
                }
            } catch (e: IOException) {
                Attempt.Done(MalResult.Failure(null, e.message))
            }
            when (outcome) {
                is Attempt.Done -> return outcome.result
                Attempt.Reauth -> {
                    refreshed = true
                    token = MalAuth.forceRefresh(token)
                        ?: return MalResult.Failure(401, "Session expired")
                }

                is Attempt.Retry -> MalRateLimiter.backoff(outcome.delayMs)
            }
        }
    }

    private fun retryDelay(response: Response, attempt: Int): Long =
        response.header("Retry-After")?.toLongOrNull()?.times(1000L)
            ?: (DEFAULT_BACKOFF_MS * attempt)

    private inline fun <reified T> MalResult<String>.decoded(): MalResult<T> = when (this) {
        is MalResult.Success -> try {
            MalResult.Success(json.decodeFromString<T>(value))
        } catch (e: Exception) {
            MalResult.Failure(null, e.message)
        }

        is MalResult.Failure -> this
    }
}
