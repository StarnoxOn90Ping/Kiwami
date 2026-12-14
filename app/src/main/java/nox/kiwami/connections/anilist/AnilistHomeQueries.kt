package nox.kiwami.connections.anilist

import nox.kiwami.connections.local.LocalHomeRows
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist.executeQuery
import nox.kiwami.connections.mal.MalHomeRows
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.connections.anilist.api.Activity
import nox.kiwami.connections.anilist.api.MediaEdge
import nox.kiwami.connections.anilist.api.MediaList
import nox.kiwami.connections.anilist.api.Page
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.currContext
import nox.kiwami.home.status.sortUserStatusList
import nox.kiwami.media.Media
import nox.kiwami.profile.User
import nox.kiwami.cache.SmartCache
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.Serializable
import java.util.Calendar

class AnilistHomeQueries {
    private data class MissingSequelsCache(
        val sourceIds: Set<Int>,
        val media: ArrayList<Media>,
        val cachedAt: Long
    ) : Serializable

    private data class UserStatusCache(
        val users: ArrayList<User>,
        val cachedAt: Long
    ) : Serializable

    private data class HomePageCache(
        val data: Map<String, ArrayList<Media>>,
        val cachedAt: Long
    ) : Serializable

    fun loadHomePageCache(): Map<String, ArrayList<Media>>? {
        if (SmartCache.homeEnabled()) return QuickLoadHome.load()
        val cached = PrefManager.getNullableCustomVal(
            "home_page_cache",
            null,
            HomePageCache::class.java
        ) ?: return null
        val cacheExpired = System.currentTimeMillis() - cached.cachedAt > 3 * 60 * 60 * 1000L
        if (cacheExpired) return null
        return cached.data
    }

    fun saveHomePageCache(data: Map<String, ArrayList<Media>>) {
        if (SmartCache.homeEnabled()) {
            QuickLoadHome.save(data)
            return
        }
        PrefManager.setCustomVal(
            "home_page_cache",
            HomePageCache(data, System.currentTimeMillis())
        )
    }

    fun patchHomePageCache(mediaId: Int, isAnime: Boolean, progress: Int?, status: String?): Boolean =
        SmartCache.homeEnabled() && QuickLoadHome.patch(mediaId, isAnime, progress, status)

    fun invalidateHomePageCache() {
        QuickLoadHome.clear()
        PrefManager.setCustomVal("home_page_cache", null)
    }

    suspend fun refreshUserStats(): Boolean {
        val response: Query.Viewer? = executeQuery(
            """{Viewer{id name statistics{anime{episodesWatched} manga{chaptersRead}}}}""",
            force = true
        )
        val stats = response?.data?.user?.statistics ?: return false
        Anilist.episodesWatched = Anilist.reconcileStat(true, stats.anime?.episodesWatched)
            ?: Anilist.episodesWatched
        Anilist.chapterRead = Anilist.reconcileStat(false, stats.manga?.chaptersRead)
            ?: Anilist.chapterRead
        Anilist.userStatsChanged.postValue(System.currentTimeMillis())
        return true
    }

    /**
     * Called after a list entry changed. AniList recalculates its statistics a moment after the
     * mutation, so the totals are fetched once right away and once more a few seconds later.
     */
    fun scheduleUserStatsRefresh() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                refreshUserStats()
                kotlinx.coroutines.delay(3000)
                refreshUserStats()
            }
        }
    }

    fun invalidateUserStatusCache() {
        PrefManager.setCustomVal("user_status_cache", null)
    }

    suspend fun getUserStatus(forceRefresh: Boolean = false): ArrayList<User>? {
        val toShow: List<Boolean> =
            PrefManager.getVal(PrefName.HomeLayout)
        if (toShow.getOrNull(7) != true) return arrayListOf()
        if (!forceRefresh) {
            loadUserStatusCache()?.let { return sortUserStatusList(it) }
        }

        return coroutineScope {
            val followingDeferred = async {
                executeQuery<Query.HomePageMedia>(
                    """{Page1:${status(1)}Page2:${status(2)}}""",
                    force = forceRefresh
                )
            }
            val myDeferred = if (Anilist.userid != null) {
                async {
                    executeQuery<Query.HomePageMedia>(
                        """{${myStatus()}}""",
                        force = forceRefresh
                    )
                }
            } else null

            val followingResponse = followingDeferred.await()
            val myResponse = myDeferred?.await()

            val allPages = mutableListOf<List<Activity>>()
            followingResponse?.data?.page1?.activities?.let { allPages.add(it) }
            followingResponse?.data?.page2?.activities?.let { allPages.add(it) }
            myResponse?.data?.myActivities?.activities?.let { allPages.add(it) }
                ?: followingResponse?.data?.myActivities?.activities?.let { allPages.add(it) }

            if (allPages.isEmpty() && followingResponse == null && myResponse == null) {
                snackString(currContext()?.getString(R.string.error_loading_data, "stories"))
                return@coroutineScope emptyUserStatusFallback() ?: arrayListOf()
            }

            val threeDaysAgo = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_MONTH, -3)
            }.timeInMillis
            val list = mutableListOf<User>()
            val activities = allPages.asSequence().flatten()
                .filter { it.typename != "MessageActivity" }
                .filter { if (Anilist.adult) true else it.media?.isAdult != true }
                .filter { it.createdAt * 1000L > threeDaysAgo }
                .distinctBy { it.id }
                .toList()
                .sortedByDescending { it.createdAt }
            val anilistActivities = mutableListOf<User>()
            val groupedActivities = activities.groupBy { it.userId }

            groupedActivities.forEach { (_, userActivities) ->
                val user = userActivities.firstOrNull()?.user
                if (user != null) {
                    val userToAdd = User(
                        user.id,
                        user.name ?: "",
                        user.avatar?.large ?: user.avatar?.medium,
                        user.bannerImage,
                        activity = userActivities.sortedBy { it.createdAt }.toList()
                    )
                    if (user.id == Anilist.userid) {
                        anilistActivities.add(0, userToAdd)
                    } else {
                        list.add(userToAdd)
                    }
                }
            }

            if (anilistActivities.isEmpty()) {
                emptyUserStatusFallback()?.firstOrNull()?.let { anilistActivities.add(0, it) }
            }
            list.addAll(0, anilistActivities)
            val result = list.toCollection(ArrayList())
            if (result.isNotEmpty()) {
                saveUserStatusCache(result)
            }
            sortUserStatusList(result)
        }
    }

    private fun emptyUserStatusFallback(): ArrayList<User>? {
        val uid = Anilist.userid ?: return null
        if (Anilist.token == null) return null
        return arrayListOf(
            User(
                uid,
                Anilist.username ?: "",
                Anilist.avatar,
                Anilist.bg,
                activity = listOf()
            )
        )
    }

    private fun recommendationQuery(sort: String = "RATING_DESC", page: Int = 1, perPage: Int = 50): String {
        val onListFilter = if (TrackerAccounts.anilistConnected) ", onList: true" else ""
        return """ Page(page: $page, perPage:$perPage) { $standardPageInformation recommendations(sort: $sort$onListFilter) { rating userRating mediaRecommendation { id idMal isAdult mediaListEntry { progress progressVolumes private score(format:POINT_100) status } chapters volumes isFavourite format episodes nextAiringEpisode {episode} popularity meanScore isFavourite format title {english romaji userPreferred } type status(version: 2) bannerImage coverImage { large } description genres tags { name isMediaSpoiler } } } } """
    }

    suspend fun getRecommendations(page: Int, perPage: Int = 50): Pair<ArrayList<Media>, Boolean> {
        val query = """{
            recRating: ${recommendationQuery("RATING_DESC", page, perPage)}
            recNew: ${recommendationQuery("ID_DESC", page, perPage)}
        }"""
        val response = executeQuery<Query.RecommendationsResponse>(query, show = true)
        val subMap = mutableMapOf<Int, Media>()

        response?.data?.recRating?.recommendations?.forEach {
            it.mediaRecommendation?.let { json ->
                val media = Media(json)
                if (media.userStatus == null) {
                    media.relation = json.type?.toString()
                    subMap[media.id] = media
                }
            }
        }
        response?.data?.recNew?.recommendations?.forEach {
            it.mediaRecommendation?.let { json ->
                val media = Media(json)
                if (media.userStatus == null) {
                    media.relation = json.type?.toString()
                    subMap[media.id] = media
                }
            }
        }
        val list = ArrayList(subMap.values).apply { sortByDescending { it.meanScore } }
        val hasNext = response?.data?.recRating?.pageInfo?.hasNextPage == true ||
                response?.data?.recNew?.pageInfo?.hasNextPage == true
        return Pair(list, hasNext)
    }

    private fun missingSequelsCompletedSourceQuery(): String {
        return """ MediaListCollection( userId: ${Anilist.userid}, type: ANIME, status: COMPLETED, sort: UPDATED_TIME_DESC ) { lists { entries { media { id relations { edges { relationType(version: 2) node { id } } } } } } } """.trimIndent()
    }

    private fun missingSequelsAllListSourceQuery(): String {
        return """ MediaListCollection( userId: ${Anilist.userid}, type: ANIME ) { lists { entries { media { id } } } } """.trimIndent()
    }

    private val batchSize = 50

    private fun missingSequelsLookupQuery(ids: List<Int>): String {
        val idsString = ids.joinToString(",")
        return """ { Page(page: 1, perPage: $batchSize) { media( id_in: [$idsString], type: ANIME, status_in: [RELEASING, FINISHED], onList: false ) { id mediaListEntry { progress progressVolumes private score(format: POINT_100) status } idMal type isAdult popularity status(version: 2) chapters volumes episodes nextAiringEpisode { episode } meanScore isFavourite format bannerImage coverImage { large } title { english romaji userPreferred } startDate { year } } } } """.trimIndent()
    }

    private suspend fun fetchMissingSequelMedia(ids: Set<Int>): ArrayList<Media> {
        if (ids.isEmpty()) return arrayListOf()
        val response = executeQuery<Query.Page>(missingSequelsLookupQuery(ids.toList()))
        val mediaList = response?.data?.page?.media?.mapNotNull { media ->
            if (media.mediaListEntry == null) Media(media) else null
        } ?: emptyList()
        return ArrayList(mediaList)
    }

    private fun loadUserStatusCache(): ArrayList<User>? {
        val cached = PrefManager.getNullableCustomVal(
            "user_status_cache",
            null,
            UserStatusCache::class.java
        ) ?: return null
        val cacheExpired = System.currentTimeMillis() - cached.cachedAt > 15 * 60 * 1000L
        if (cacheExpired) return null
        return ArrayList(cached.users)
    }

    private fun saveUserStatusCache(users: ArrayList<User>) {
        PrefManager.setCustomVal(
            "user_status_cache",
            UserStatusCache(users, System.currentTimeMillis())
        )
    }

    private fun continueMediaQuery(type: String, status: String): String {
        return """ MediaListCollection(userId: ${Anilist.userid}, type: $type, status: $status , sort: UPDATED_TIME ) { lists { entries { progress private score(format:POINT_100) status updatedAt media { id idMal type isAdult status chapters episodes nextAiringEpisode {episode} meanScore isFavourite format bannerImage coverImage{large} title { english romaji userPreferred } } } } } """
    }

    private fun continueRow(
        type: String,
        currentMedia: List<MediaList>?,
        repeatingMedia: List<MediaList>?,
        removeList: Set<Int>,
        hidePrivate: Boolean,
        removedMedia: MutableList<Media>
    ): ArrayList<Media> {
        val subMap = mutableMapOf<Int, Media>()
        val returnArray = arrayListOf<Media>()

        (currentMedia ?: emptyList()).forEach { entry ->
            val media = Media(entry)
            if (media.id !in removeList && (!hidePrivate || !media.isListPrivate)) {
                media.cameFromContinue = true
                subMap[media.id] = media
            } else {
                removedMedia.add(media)
            }
        }

        (repeatingMedia ?: emptyList()).forEach { entry ->
            val media = Media(entry)
            if (media.id !in removeList && (!hidePrivate || !media.isListPrivate)) {
                media.cameFromContinue = true
                subMap[media.id] = media
            } else {
                removedMedia.add(media)
            }
        }
        @Suppress("UNCHECKED_CAST")
        val list = PrefManager.getNullableCustomVal(
            "continue${type}List",
            listOf<Int>(),
            List::class.java
        ) as List<Int>
        if (list.isNotEmpty()) {
            list.reversed().forEach { id ->
                subMap[id]?.let { returnArray.add(it) }
            }

            subMap.values
                .filter { it !in returnArray }
                .sortedByDescending { it.userUpdatedAt ?: 0L }
                .forEach { returnArray.add(it) }

        } else {
            returnArray.addAll(
                subMap.values.sortedByDescending { it.userUpdatedAt ?: 0L }
            )
        }
        return returnArray
    }

    suspend fun initHomePage(): Map<String, ArrayList<Media>> {
        val removeList = PrefManager.getCustomVal<Set<String>>("removeList", emptySet())
            .mapNotNull { it.toIntOrNull() }.toSet()
        val hidePrivate = PrefManager.getVal<Boolean>(PrefName.HidePrivate)
        val removedMedia = ArrayList<Media>()
        val toShow = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout).toMutableList()

        val continueBarOn = toShow.getOrElse(9) { true }
        val queries = mutableListOf<String>()
        val useAnilist = TrackerAccounts.anilistConnected
        val useMal = !useAnilist && TrackerAccounts.malConnected
        val useLocal = TrackerAccounts.localActive
        if (useAnilist && (toShow.getOrNull(0) == true || continueBarOn)) {
            queries.add("""currentAnime: ${continueMediaQuery("ANIME", "CURRENT")}""")
            queries.add("""repeatingAnime: ${continueMediaQuery("ANIME", "REPEATING")}""")
        }
        if (useAnilist && toShow.getOrNull(1) == true) queries.add("""favoriteAnime: ${favMediaQuery(true, 1)}""")
        if (useAnilist && toShow.getOrNull(2) == true) queries.add(
            """plannedAnime: ${
                continueMediaQuery(
                    "ANIME",
                    "PLANNING"
                )
            }"""
        )
        if (useAnilist && toShow.getOrNull(3) == true) {
            queries.add("""currentManga: ${continueMediaQuery("MANGA", "CURRENT")}""")
            queries.add("""repeatingManga: ${continueMediaQuery("MANGA", "REPEATING")}""")
        }
        if (useAnilist && toShow.getOrNull(4) == true) queries.add(
            """favoriteManga: ${
                favMediaQuery(
                    false,
                    1
                )
            }"""
        )
        if (useAnilist && toShow.getOrNull(5) == true) queries.add(
            """plannedManga: ${
                continueMediaQuery(
                    "MANGA",
                    "PLANNING"
                )
            }"""
        )
        if (toShow.getOrNull(6) == true) {
            queries.add("""recommendationQuery: ${recommendationQuery("RATING_DESC", 1, 50)}""")
            queries.add("""recommendationQueryNew: ${recommendationQuery("ID_DESC", 1, 50)}""")
        }
        if (useAnilist && toShow.getOrNull(8) == true) {
            queries.add("""missingSequelsCompletedQuery: ${missingSequelsCompletedSourceQuery()}""")
            queries.add("""missingSequelsAllListQuery: ${missingSequelsAllListSourceQuery()}""")
        }
        if (queries.isEmpty() && toShow.getOrNull(8) != true && !useMal && !useLocal) {
            return mutableMapOf("hidden" to arrayListOf())
        }

        val response = if (queries.isEmpty()) {
            null
        } else {
            val query = "{${queries.joinToString(",")}}"
            executeQuery<Query.HomePageMedia>(query, show = true)
        }
        if (queries.isNotEmpty() && response == null && !useMal && !useLocal) {
            return emptyMap()
        }

        val returnMap = mutableMapOf<String, ArrayList<Media>>()

        fun processMedia(
            type: String,
            currentMedia: List<MediaList>?,
            repeatingMedia: List<MediaList>?
        ) {
            returnMap["current$type"] = continueRow(
                type,
                currentMedia,
                repeatingMedia,
                removeList,
                hidePrivate,
                removedMedia
            )
        }

        if (toShow.getOrNull(0) == true || continueBarOn) processMedia(
            "Anime",
            response?.data?.currentAnime?.lists?.flatMap { it.entries ?: emptyList() }?.reversed(),
            response?.data?.repeatingAnime?.lists?.flatMap { it.entries ?: emptyList() }?.reversed()
        )
        if (toShow.getOrNull(2) == true) processMedia(
            "AnimePlanned",
            response?.data?.plannedAnime?.lists?.flatMap { it.entries ?: emptyList() }?.reversed(),
            null
        )
        if (toShow.getOrNull(3) == true) processMedia(
            "Manga",
            response?.data?.currentManga?.lists?.flatMap { it.entries ?: emptyList() }?.reversed(),
            response?.data?.repeatingManga?.lists?.flatMap { it.entries ?: emptyList() }?.reversed()
        )
        if (toShow.getOrNull(5) == true) processMedia(
            "MangaPlanned",
            response?.data?.plannedManga?.lists?.flatMap { it.entries ?: emptyList() }?.reversed(),
            null
        )

        if (useMal || useLocal) {
            suspend fun listRows(isAnime: Boolean, malStatus: String, localStatuses: List<String>) =
                if (useMal) MalHomeRows.load(isAnime, malStatus)
                else LocalHomeRows.load(isAnime, localStatuses)
            coroutineScope {
                val animeNow = if (toShow.getOrNull(0) == true || continueBarOn) {
                    async { listRows(true, "watching", listOf("CURRENT", "REPEATING")) }
                } else null
                val animePlanned = if (toShow.getOrNull(2) == true) {
                    async { listRows(true, "plan_to_watch", listOf("PLANNING")) }
                } else null
                val mangaNow = if (toShow.getOrNull(3) == true) {
                    async { listRows(false, "reading", listOf("CURRENT", "REPEATING")) }
                } else null
                val mangaPlanned = if (toShow.getOrNull(5) == true) {
                    async { listRows(false, "plan_to_read", listOf("PLANNING")) }
                } else null
                animeNow?.let {
                    returnMap["currentAnime"] =
                        continueRow("Anime", it.await(), null, removeList, hidePrivate, removedMedia)
                }
                animePlanned?.let {
                    returnMap["currentAnimePlanned"] =
                        continueRow("AnimePlanned", it.await(), null, removeList, hidePrivate, removedMedia)
                }
                mangaNow?.let {
                    returnMap["currentManga"] =
                        continueRow("Manga", it.await(), null, removeList, hidePrivate, removedMedia)
                }
                mangaPlanned?.let {
                    returnMap["currentMangaPlanned"] =
                        continueRow("MangaPlanned", it.await(), null, removeList, hidePrivate, removedMedia)
                }
            }
        }

        fun processFavorites(type: String, favorites: List<MediaEdge>?) {
            val returnArray = arrayListOf<Media>()
            favorites?.forEach { edge ->
                edge.node?.let {
                    val media = Media(it).apply { isFav = true }
                    if (media.id !in removeList && (!hidePrivate || !media.isListPrivate)) {
                        returnArray.add(media)
                    } else {
                        removedMedia.add(media)
                    }
                }
            }
            returnMap["favorite$type"] = returnArray
        }

        if (toShow.getOrNull(1) == true) processFavorites(
            "Anime",
            response?.data?.favoriteAnime?.favourites?.anime?.edges
        )
        if (toShow.getOrNull(4) == true) processFavorites(
            "Manga",
            response?.data?.favoriteManga?.favourites?.manga?.edges
        )

        if (toShow.getOrNull(6) == true) {
            val subMap = mutableMapOf<Int, Media>()
            response?.data?.recommendationQuery?.recommendations?.forEach {
                it.mediaRecommendation?.let { json ->
                    val media = Media(json)
                    if (media.userStatus == null) {
                        media.relation = json.type?.toString()
                        subMap[media.id] = media
                    }
                }
            }
            response?.data?.recommendationQueryNew?.recommendations?.forEach {
                it.mediaRecommendation?.let { json ->
                    val media = Media(json)
                    if (media.userStatus == null) {
                        media.relation = json.type?.toString()
                        subMap[media.id] = media
                    }
                }
            }
            val list = ArrayList(subMap.values).apply { sortByDescending { it.meanScore } }
            returnMap["recommendations"] = list
        }

        if (toShow.getOrNull(8) == true) {
            val completedEntries =
                response?.data?.missingSequelsCompletedQuery?.lists?.flatMap { it.entries ?: emptyList() }
            val allAnimeEntries =
                response?.data?.missingSequelsAllListQuery?.lists?.flatMap { it.entries ?: emptyList() }

            val sequelIds = mutableSetOf<Int>()
            completedEntries?.forEach { entry ->
                entry.media?.relations?.edges?.forEach { edge ->
                    if (edge.relationType?.name == "SEQUEL") {
                        edge.node?.id?.let { sequelIds.add(it) }
                    }
                }
            }
            val allAnimeIds = allAnimeEntries?.mapNotNull { it.media?.id }?.toSet() ?: emptySet()
            val filteredSequelIds = sequelIds - allAnimeIds

            val sequels = if (filteredSequelIds.isNotEmpty()) fetchMissingSequelMedia(filteredSequelIds) else arrayListOf()
            val visibleSequels = arrayListOf<Media>()
            sequels.forEach { sequel ->
                if (sequel.id !in removeList && (!hidePrivate || !sequel.isListPrivate)) {
                    visibleSequels.add(sequel)
                } else {
                    removedMedia.add(sequel)
                }
            }
            returnMap["missingSequels"] = visibleSequels
        }

        val allOrders = listOf(
            "continueAnimeList",
            "continueAnimePlannedList",
            "continueMangaList",
            "continueMangaPlannedList"
        ).flatMap {
            PrefManager.getNullableCustomVal(it, listOf<Int>(), List::class.java) as List<*>
        }

        val hiddenList = removedMedia.distinctBy { it.id }
        val sortedHidden = arrayListOf<Media>()

        if (allOrders.isNotEmpty()) {
            allOrders.reversed().forEach { id ->
                hiddenList.find { it.id == id }?.let { sortedHidden.add(it) }
            }
            hiddenList
                .filter { it !in sortedHidden }
                .sortedByDescending { it.userUpdatedAt ?: 0L }
                .forEach { sortedHidden.add(it) }
        } else {
            sortedHidden.addAll(hiddenList.sortedByDescending { it.userUpdatedAt ?: 0L })
        }

        returnMap["hidden"] = sortedHidden
        return returnMap
    }

    private suspend fun bannerImage(type: String): String? {
        val image = BannerImage(
            PrefManager.getCustomVal("banner_${type}_url", ""),
            PrefManager.getCustomVal("banner_${type}_time", 0L)
        )
        if (image.url.isNullOrEmpty() || image.checkTime()) {
            val response =
                executeQuery<Query.MediaListCollection>("""{ MediaListCollection(userId: ${Anilist.userid}, type: $type, chunk:1,perChunk:25, sort: [SCORE_DESC,UPDATED_TIME_DESC]) { lists { entries{ media { id bannerImage isAdult } } } } } """)
            val random: String? = response?.data?.mediaListCollection?.lists?.mapNotNull {
                it.entries?.filter { i -> i.media?.isAdult != true }?.mapNotNull { entry ->
                    val imageUrl = entry.media?.bannerImage
                    if (imageUrl != null && imageUrl != "null") imageUrl else null
                }
            }?.flatten()?.randomOrNull()
            if (random == null) return null
            PrefManager.setCustomVal("banner_${type}_url", random)
            PrefManager.setCustomVal("banner_${type}_time", System.currentTimeMillis())
            return random
        } else return image.url
    }

    suspend fun getBannerImages(): ArrayList<String?> {
        return coroutineScope {
            val anime = async { bannerImage("ANIME") }
            val manga = async { bannerImage("MANGA") }
            arrayListOf(anime.await(), manga.await())
        }
    }

    private fun statusActivityFields(): String {
        return """__typename ... on TextActivity{id userId type replyCount text(asHtml:true)siteUrl isLocked isSubscribed likeCount isLiked createdAt user{id name bannerImage avatar{medium large}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}... on ListActivity{id userId type replyCount status progress siteUrl isLocked isSubscribed likeCount isLiked isPinned createdAt user{id name bannerImage avatar{medium large}}media{id isAdult title{english romaji native userPreferred}bannerImage coverImage{large extraLarge}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}... on MessageActivity{id type createdAt likes{id name isFollowing isFollower bannerImage avatar{medium large}}}"""
    }

    private fun status(page: Int = 1): String {
        return """Page(page:$page,perPage:25){activities(isFollowing: true,type_in:[TEXT,ANIME_LIST,MANGA_LIST,MEDIA_LIST],sort:ID_DESC){${statusActivityFields()}}}"""
    }

    private fun myStatus(): String {
        val uid = Anilist.userid ?: return ""
        return """MyActivities:Page(page:1,perPage:25){activities(userId:$uid,type_in:[TEXT,ANIME_LIST,MANGA_LIST,MEDIA_LIST],sort:ID_DESC){${statusActivityFields()}}}"""
    }
}
