package nox.kiwami.connections.anilist

import nox.kiwami.connections.anilist.Anilist.executeQuery
import nox.kiwami.connections.anilist.api.FeedResponse
import nox.kiwami.connections.anilist.api.NotificationResponse
import nox.kiwami.connections.anilist.api.Page
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.connections.anilist.api.ReplyResponse
import nox.kiwami.media.Author
import nox.kiwami.media.Character
import nox.kiwami.media.Media
import nox.kiwami.media.Studio
import nox.kiwami.profile.User
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import java.io.Serializable
import kotlin.system.measureTimeMillis

class AnilistQueries {
    private val homeQueries = AnilistHomeQueries()

    private val searchQueries = AnilistSearchQueries()

    private val mediaQueries = AnilistMediaQueries()

    private val listQueries = AnilistListQueries()

    fun loadHomePageCache(): Map<String, ArrayList<Media>>? = homeQueries.loadHomePageCache()

    fun saveHomePageCache(data: Map<String, ArrayList<Media>>) = homeQueries.saveHomePageCache(data)

    fun patchHomePageCache(mediaId: Int, isAnime: Boolean, progress: Int?, status: String?): Boolean = homeQueries.patchHomePageCache(mediaId, isAnime, progress, status)

    fun invalidateHomePageCache() = homeQueries.invalidateHomePageCache()

    suspend fun refreshUserStats(): Boolean = homeQueries.refreshUserStats()

    /**
     * Called after a list entry changed. AniList recalculates its statistics a moment after the
     * mutation, so the totals are fetched once right away and once more a few seconds later.
     */
    fun scheduleUserStatsRefresh() = homeQueries.scheduleUserStatsRefresh()

    suspend fun getUserData(): Boolean {
        val response: Query.Viewer?
        measureTimeMillis {
            response = executeQuery(
                """{Viewer{name options{timezone titleLanguage staffNameLanguage activityMergeTime airingNotifications displayAdultContent restrictMessagesToFollowing} avatar{medium} bannerImage id mediaListOptions{scoreFormat rowOrder animeList{customLists} mangaList{customLists}} statistics{anime{episodesWatched} manga{chaptersRead}} unreadNotificationCount}}"""
            )
        }
        val user = response?.data?.user ?: return false

        PrefManager.setVal(PrefName.AnilistUserName, user.name)
        Anilist.userid = user.id
        PrefManager.setVal(PrefName.AnilistUserId, user.id.toString())
        Anilist.username = user.name
        Anilist.bg = user.bannerImage
        Anilist.avatar = user.avatar?.medium
        Anilist.episodesWatched = Anilist.reconcileStat(true, user.statistics?.anime?.episodesWatched)
        Anilist.chapterRead = Anilist.reconcileStat(false, user.statistics?.manga?.chaptersRead)
        Anilist.adult = user.options?.displayAdultContent ?: false
        val anilistCount = user.unreadNotificationCount ?: 0
        val userCount = PrefManager.getVal<Int>(PrefName.UnreadUserNotifications)
        val mediaCount = PrefManager.getVal<Int>(PrefName.UnreadMediaNotifications)
        val subsCount = PrefManager.getVal<Int>(PrefName.UnreadSubscriptionNotifications)
        val commentCount = PrefManager.getVal<Int>(PrefName.UnreadCommentNotifications)
        Anilist.unreadNotificationCount = anilistCount + subsCount + commentCount
        Anilist.initialized = true

        user.options?.let {
            Anilist.titleLanguage = it.titleLanguage.toString()
            Anilist.staffNameLanguage = it.staffNameLanguage.toString()
            Anilist.airingNotifications = it.airingNotifications ?: false
            Anilist.restrictMessagesToFollowing = it.restrictMessagesToFollowing ?: false
            Anilist.timezone = it.timezone
            Anilist.activityMergeTime = it.activityMergeTime
        }
        user.mediaListOptions?.let {
            Anilist.scoreFormat = it.scoreFormat.toString()
            Anilist.rowOrder = it.rowOrder

            it.animeList?.let { animeList ->
                Anilist.animeCustomLists = animeList.customLists
            }

            it.mangaList?.let { mangaList ->
                Anilist.mangaCustomLists = mangaList.customLists
            }
        }
        return true
    }

    suspend fun getMedia(id: Int, type: String? = null): Media? = mediaQueries.getMedia(id, type)

    suspend fun getMediaList(ids: List<Int>): List<Media>? = mediaQueries.getMediaList(ids)

    suspend fun detailsChangedSinceCache(id: Int): Boolean = mediaQueries.detailsChangedSinceCache(id)

    suspend fun mediaDetails(media: Media): Media = mediaQueries.mediaDetails(media)

    suspend fun getMediaFollowers(media: Media): ArrayList<User> = mediaQueries.getMediaFollowers(media)

    suspend fun userMediaDetails(media: Media): Media = mediaQueries.userMediaDetails(media)

    private suspend fun favMedia(anime: Boolean, id: Int? = Anilist.userid): ArrayList<Media> {
        var hasNextPage = true
        var page = 0

        suspend fun getNextPage(page: Int): List<Media> {
            val response = executeQuery<Query.User>("""{${favMediaQuery(anime, page, id)}}""")
            val favourites = response?.data?.user?.favourites
            val apiMediaList = if (anime) favourites?.anime else favourites?.manga
            hasNextPage = apiMediaList?.pageInfo?.hasNextPage ?: false
            return apiMediaList?.edges?.mapNotNull {
                it.node?.let { i ->
                    Media(i).apply { isFav = true }
                }
            } ?: return listOf()
        }

        val responseArray = arrayListOf<Media>()
        while (hasNextPage) {
            page++
            responseArray.addAll(getNextPage(page))
        }
        return responseArray
    }

    fun invalidateUserStatusCache() = homeQueries.invalidateUserStatusCache()

    suspend fun getUserStatus(forceRefresh: Boolean = false): ArrayList<User>? = homeQueries.getUserStatus(forceRefresh)

    suspend fun getRecommendations(page: Int, perPage: Int = 50): Pair<ArrayList<Media>, Boolean> = homeQueries.getRecommendations(page, perPage)

    suspend fun initHomePage(): Map<String, ArrayList<Media>> = homeQueries.initHomePage()

    suspend fun getBannerImages(): ArrayList<String?> = homeQueries.getBannerImages()

    suspend fun getMediaLists(
        anime: Boolean,
        userId: Int,
        sortOrder: String? = null
    ): MutableMap<String, ArrayList<Media>> {
        val response =
            executeQuery<Query.MediaListCollection>("""{ MediaListCollection(userId: $userId, type: ${if (anime) "ANIME" else "MANGA"}) { lists { name isCustomList entries { status progress progressVolumes private score(format:POINT_100) updatedAt startedAt{year month day} completedAt{year month day} media { id idMal isAdult type status chapters volumes episodes nextAiringEpisode {episode} bannerImage genres tags { name isMediaSpoiler } meanScore isFavourite format coverImage{large} startDate{year month day} title {english romaji userPreferred } } } } user { id mediaListOptions { rowOrder animeList { sectionOrder } mangaList { sectionOrder } } } } }""")
        val sorted = mutableMapOf<String, ArrayList<Media>>()
        val unsorted = mutableMapOf<String, ArrayList<Media>>()
        val all = arrayListOf<Media>()
        val allIds = arrayListOf<Int>()

        response?.data?.mediaListCollection?.lists?.forEach { i ->
            val name = i.name.toString().trim('"')
            unsorted[name] = arrayListOf()
            i.entries?.forEach {
                val a = Media(it)
                unsorted[name]?.add(a)
                if (!allIds.contains(a.id)) {
                    allIds.add(a.id)
                    all.add(a)
                }
            }
        }

        val options = response?.data?.mediaListCollection?.user?.mediaListOptions
        val mediaList = if (anime) options?.animeList else options?.mangaList
        mediaList?.sectionOrder?.forEach {
            if (unsorted.containsKey(it)) sorted[it] = unsorted[it]!!
        }
        unsorted.forEach {
            if (!sorted.containsKey(it.key)) sorted[it.key] = it.value
        }

        sorted["Favourites"] = favMedia(anime, userId)
        sorted["Favourites"]?.sortWith(compareBy { it.userFavOrder })
        // favMedia doesn't fill userProgress, so it is filled manually by searching
        sorted["Favourites"]?.forEach { fav ->
            all.find { it.id == fav.id }?.let {
                fav.userProgress = it.userProgress
                fav.userProgressVolumes = it.userProgressVolumes
            }
        }

        sorted["All"] = all
        val listSort: String? = if (anime) PrefManager.getVal(PrefName.AnimeListSortOrder)
        else PrefManager.getVal(PrefName.MangaListSortOrder)
        val sort = listSort ?: sortOrder ?: options?.rowOrder
        for (i in sorted.keys) {
            when (sort) {
                "score" -> sorted[i]?.sortWith { b, a ->
                    compareValuesBy(
                        a,
                        b,
                        { it.userScore },
                        { it.meanScore })
                }

                "title" -> sorted[i]?.sortWith(compareBy { it.userPreferredName })
                "updatedAt" -> sorted[i]?.sortWith(compareByDescending { it.userUpdatedAt })
                "release" -> sorted[i]?.sortWith(compareByDescending { it.startDate })
                "id" -> sorted[i]?.sortWith(compareBy { it.id })
            }
        }
        return sorted
    }

    suspend fun getGenresAndTags(): Boolean = searchQueries.getGenresAndTags()

    suspend fun getGenres(genres: ArrayList<String>, listener: ((Pair<String, String>) -> Unit)) = searchQueries.getGenres(genres, listener)

    suspend fun searchAniManga(
        type: String,
        page: Int? = null,
        perPage: Int? = null,
        search: String? = null,
        sort: String? = null,
        genres: MutableList<String>? = null,
        tags: MutableList<String>? = null,
        status: String? = null,
        source: String? = null,
        format: String? = null,
        countryOfOrigin: String? = null,
        isAdult: Boolean = false,
        onList: Boolean? = null,
        excludedGenres: MutableList<String>? = null,
        excludedTags: MutableList<String>? = null,
        startYear: Int? = null,
        seasonYear: Int? = null,
        season: String? = null,
        id: Int? = null,
        hd: Boolean = false,
        adultOnly: Boolean = false
    ): AniMangaSearchResults? = searchQueries.searchAniManga(type, page, perPage, search, sort, genres, tags, status, source, format, countryOfOrigin, isAdult, onList, excludedGenres, excludedTags, startYear, seasonYear, season, id, hd, adultOnly)

    suspend fun searchCharacters(page: Int, search: String?): CharacterSearchResults? = searchQueries.searchCharacters(page, search)

    suspend fun searchStudios(page: Int, search: String?): StudioSearchResults? = searchQueries.searchStudios(page, search)

    suspend fun searchStaff(page: Int, search: String?): StaffSearchResults? = searchQueries.searchStaff(page, search)

    suspend fun searchUsers(page: Int, search: String?): UserSearchResults? = searchQueries.searchUsers(page, search)

    suspend fun loadAnimeList(onList: Boolean = true): Map<String, ArrayList<Media>> = listQueries.loadAnimeList(onList)

    suspend fun loadMangaList(onList: Boolean = true): Map<String, ArrayList<Media>> = listQueries.loadMangaList(onList)

    suspend fun recentlyUpdated(
        greater: Long = 0,
        lesser: Long = System.currentTimeMillis() / 1000 - 10000
    ): MutableList<Media> = listQueries.recentlyUpdated(greater, lesser)

    suspend fun airingScheduleFor(
        mediaIds: List<Int>,
        greater: Long,
        lesser: Long
    ): MutableList<Triple<Media, Int, Long>> = listQueries.airingScheduleFor(mediaIds, greater, lesser)

    suspend fun getCharacterDetails(character: Character): Character {
        val query = """ {
  Character(id: ${character.id}) {
    ${characterInformation(true)}
  }
}""".prepare()
        executeQuery<Query.Character>(query, force = true, noCache = false)?.data?.character?.let { i ->
            return Character(
                i.id,
                i.name?.full,
                i.image?.large ?: i.image?.medium,
                null,
                null.toString(),
                i.isFavourite ?: false,
                i.description,
                i.age,
                i.gender,
                i.dateOfBirth,
                i.media?.edges?.map {
                    val m = Media(it)
                    m.relation = it.characterRole.toString()
                    m
                }?.let { ArrayList(it) },
                i.media?.edges?.flatMap { edge ->
                    edge.voiceActors?.map { va ->
                        Author(
                            va.id,
                            va.name?.userPreferred,
                            va.image?.large ?: va.image?.medium,
                            va.languageV2
                        )
                    } ?: emptyList()
                }?.distinctBy { it.id }?.let { ArrayList(it) }
            )
        }
        return character
    }

    suspend fun getStudioDetails(studio: Studio): Studio {
        fun query(page: Int = 0) = """ {
  Studio(id: ${studio.id}) {
    ${studioInformation(page, ITEMS_PER_PAGE)}
  }
}""".prepare()

        var hasNextPage = true
        val yearMedia = mutableMapOf<String, ArrayList<Media>>()
        var page = 0
        val seenMediaIds = hashSetOf<Int>()
        while (hasNextPage) {
            page++
            hasNextPage =
                executeQuery<Query.Studio>(query(page), force = true, noCache = false)?.data?.studio?.media?.let {
                    it.edges?.forEach { i ->
                        i.node?.apply {
                            if (id !in seenMediaIds) {
                                seenMediaIds.add(id)
                                val status = status.toString()
                                val year = startDate?.year?.toString() ?: "TBA"
                                val title = if (status != "CANCELLED") year else status
                                if (!yearMedia.containsKey(title))
                                    yearMedia[title] = arrayListOf()
                                yearMedia[title]?.add(Media(this))
                            }
                        }
                    }
                    it.pageInfo?.hasNextPage == true
                } ?: false
        }
        if (yearMedia.contains("CANCELLED")) {
            val a = yearMedia["CANCELLED"]!!
            yearMedia.remove("CANCELLED")
            yearMedia["CANCELLED"] = a
        }
        studio.yearMedia = yearMedia
        return studio
    }

    suspend fun getAuthorDetails(author: Author): Author {
        fun query(page: Int = 0) = """ {
  Staff(id: ${author.id}) {
    ${staffInformation(page, ITEMS_PER_PAGE)}
    characters(page: $page,sort:FAVOURITES_DESC) {
      $standardPageInformation
      nodes{
        ${characterInformation(false)}
      }
    }
  }
}""".prepare()

        var hasNextPage = true
        val yearMedia = mutableMapOf<String, ArrayList<Media>>()
        var page = 0
        val characters = arrayListOf<Character>()
        while (hasNextPage) {
            page++
            val query = executeQuery<Query.Author>(
                query(page), force = true, noCache = false
            )?.data?.author
            author.age = query?.age
            author.yearsActive =
                if (query?.yearsActive?.isEmpty() == true) null else query?.yearsActive
            author.homeTown = if (query?.homeTown?.isBlank() == true) null else query?.homeTown
            author.dateOfDeath = if (query?.dateOfDeath?.toStringOrEmpty()
                    ?.isBlank() == true
            ) null else query?.dateOfDeath?.toStringOrEmpty()
            author.dateOfBirth = if (query?.dateOfBirth?.toStringOrEmpty()
                    ?.isBlank() == true
            ) null else query?.dateOfBirth?.toStringOrEmpty()
            hasNextPage = query?.staffMedia?.let {
                it.edges?.forEach { i ->
                    i.node?.apply {
                        val status = status.toString()
                        val year = startDate?.year?.toString() ?: "TBA"
                        val title = if (status != "CANCELLED") year else status
                        if (!yearMedia.containsKey(title))
                            yearMedia[title] = arrayListOf()
                        val media = Media(this)
                        media.relation = i.staffRole
                        yearMedia[title]?.add(media)
                    }
                }
                it.pageInfo?.hasNextPage == true
            } ?: false
            query?.characters?.let {
                it.nodes?.forEach { i ->
                    characters.add(
                        Character(
                            i.id,
                            i.name?.userPreferred,
                            i.image?.large,
                            i.image?.medium,
                            "",
                            false
                        )
                    )
                }
            }
        }

        if (yearMedia.contains("CANCELLED")) {
            val a = yearMedia["CANCELLED"]!!
            yearMedia.remove("CANCELLED")
            yearMedia["CANCELLED"] = a
        }
        author.character = characters
        author.yearMedia = yearMedia
        return author
    }

    suspend fun getReviews(
        mediaId: Int,
        page: Int = 1,
        sort: String = "SCORE_DESC"
    ): Query.ReviewsResponse? = mediaQueries.getReviews(mediaId, page, sort)

    suspend fun getUserProfile(id: Int): Query.UserProfileResponse? {
        return executeQuery<Query.UserProfileResponse>(
            """{followerPage:Page{followers(userId:$id){id}$standardPageInformation}followingPage:Page{following(userId:$id){id}$standardPageInformation}user:User(id:$id){id name about(asHtml:true)avatar{medium large}bannerImage isFollowing isFollower isBlocked favourites{anime{nodes{id coverImage{extraLarge large medium color}}}manga{nodes{id coverImage{extraLarge large medium color}}}characters{nodes{id name{first middle last full native alternative userPreferred}image{large medium}isFavourite}}staff{nodes{id name{first middle last full native alternative userPreferred}image{large medium}isFavourite}}studios{nodes{id name isFavourite}}}statistics{anime{count meanScore standardDeviation minutesWatched episodesWatched chaptersRead volumesRead}manga{count meanScore standardDeviation minutesWatched episodesWatched chaptersRead volumesRead}}siteUrl}}""",
            force = true
        )
    }

    suspend fun getUserProfile(username: String): Query.UserProfileResponse? {
        val id = getUserId(username) ?: return null
        return getUserProfile(id)
    }

    private suspend fun getUserId(username: String): Int? {
        return executeQuery<Query.User>(
            """{User(name:"$username"){id}}""",
            force = true
        )?.data?.user?.id
    }

    suspend fun getUserStatistics(id: Int, sort: String = "ID"): Query.StatisticsResponse? {
        return executeQuery<Query.StatisticsResponse>(
            """{User(id:$id){id name mediaListOptions{scoreFormat}statistics{anime{...UserStatistics}manga{...UserStatistics}}}}fragment UserStatistics on UserStatistics{count meanScore standardDeviation minutesWatched episodesWatched chaptersRead volumesRead formats(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds format}statuses(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds status}scores(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds score}lengths(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds length}releaseYears(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds releaseYear}startYears(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds startYear}genres(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds genre}tags(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds tag{id name}}countries(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds country}voiceActors(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds voiceActor{id name{first middle last full native alternative userPreferred}}characterIds}staff(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds staff{id name{first middle last full native alternative userPreferred}}}studios(sort:$sort){count meanScore minutesWatched chaptersRead mediaIds studio{id name isAnimationStudio}}}""",
            force = true,
            show = true
        )
    }

    private fun userFavMediaQuery(anime: Boolean, id: Int): String {
        return """User(id:${id}){id favourites{${if (anime) "anime" else "manga"}(page:1){$standardPageInformation edges{favouriteOrder node{id idMal isAdult mediaListEntry{ progress private score(format:POINT_100) status } chapters isFavourite format episodes nextAiringEpisode{episode}meanScore isFavourite format startDate{year month day} title{english romaji userPreferred}type status(version:2)bannerImage coverImage{large}}}}}}"""
    }

    suspend fun userFollowing(id: Int): List<nox.kiwami.connections.anilist.api.User> {
        val result = mutableListOf<nox.kiwami.connections.anilist.api.User>()
        var page = 1
        var hasNextPage = true
        while (hasNextPage) {
            val response = executeQuery<Query.Page>(
                """{Page(page:$page,perPage:50) {$standardPageInformation following(userId:${id},sort:[USERNAME]){id name isFollowing isFollower avatar{large medium}bannerImage}}}""",
                force = true
            )
            val pageData = response?.data?.page
            pageData?.following?.let { result.addAll(it) }
            hasNextPage = pageData?.pageInfo?.hasNextPage == true
            page++
        }
        return result
    }

    suspend fun userFollowers(id: Int): List<nox.kiwami.connections.anilist.api.User> {
        val result = mutableListOf<nox.kiwami.connections.anilist.api.User>()
        var page = 1
        var hasNextPage = true
        while (hasNextPage) {
            val response = executeQuery<Query.Page>(
                """{Page(page:$page,perPage:50) {$standardPageInformation followers(userId:${id},sort:[USERNAME]){id name isFollowing isFollower avatar{large medium}bannerImage}}}""",
                force = true
            )
            val pageData = response?.data?.page
            pageData?.followers?.let { result.addAll(it) }
            hasNextPage = pageData?.pageInfo?.hasNextPage == true
            page++
        }
        return result
    }

    suspend fun initProfilePage(id: Int): Query.ProfilePageMedia? {
        return executeQuery<Query.ProfilePageMedia>(
            """{
            favoriteAnime:${userFavMediaQuery(true, id)}
            favoriteManga:${userFavMediaQuery(false, id)}
            }""".prepare(), force = true
        )
    }

    suspend fun getNotifications(
        id: Int,
        page: Int = 1,
        resetNotification: Boolean = true,
        type: Boolean? = null
    ): NotificationResponse? {
        val typeIn = "type_in:[AIRING,MEDIA_MERGE,MEDIA_DELETION,MEDIA_DATA_CHANGE,RELATED_MEDIA_ADDITION]"
        val reset = if (resetNotification) "true" else "false"
        val res = executeQuery<NotificationResponse>(
            """{User(id:$id){unreadNotificationCount}Page(page:$page,perPage:$ITEMS_PER_PAGE){$standardPageInformation notifications(resetNotificationCount:$reset , ${if (type == true) typeIn else ""}){__typename...on AiringNotification{id,type,animeId,episode,contexts,createdAt,media{id,title{romaji,english,native,userPreferred}bannerImage,coverImage{medium,large}},}...on FollowingNotification{id,userId,type,context,createdAt,user{id,name,bannerImage,avatar{medium,large,}}}...on ActivityMessageNotification{id,userId,type,activityId,context,createdAt,message{id}user{id,name,bannerImage,avatar{medium,large,}}}...on ActivityMentionNotification{id,userId,type,activityId,context,createdAt,activity{__typename}user{id,name,bannerImage,avatar{medium,large,}}}...on ActivityReplyNotification{id,userId,type,activityId,context,createdAt,activity{__typename}user{id,name,bannerImage,avatar{medium,large,}}}...on ActivityReplySubscribedNotification{id,userId,type,activityId,context,createdAt,activity{__typename}user{id,name,bannerImage,avatar{medium,large,}}}...on ActivityLikeNotification{id,userId,type,activityId,context,createdAt,activity{__typename}user{id,name,bannerImage,avatar{medium,large,}}}...on ActivityReplyLikeNotification{id,userId,type,activityId,context,createdAt,activity{__typename}user{id,name,bannerImage,avatar{medium,large,}}}...on ThreadCommentMentionNotification{id,userId,type,commentId,context,createdAt,thread{id}comment{id}user{id,name,bannerImage,avatar{medium,large,}}}...on ThreadCommentReplyNotification{id,userId,type,commentId,context,createdAt,thread{id}comment{id}user{id,name,bannerImage,avatar{medium,large,}}}...on ThreadCommentSubscribedNotification{id,userId,type,commentId,context,createdAt,thread{id}comment{id}user{id,name,bannerImage,avatar{medium,large,}}}...on ThreadCommentLikeNotification{id,userId,type,commentId,context,createdAt,thread{id}comment{id}user{id,name,bannerImage,avatar{medium,large,}}}...on ThreadLikeNotification{id,userId,type,threadId,context,createdAt,thread{id}comment{id}user{id,name,bannerImage,avatar{medium,large,}}}...on RelatedMediaAdditionNotification{id,type,context,createdAt,media{id,title{romaji,english,native,userPreferred}bannerImage,coverImage{medium,large}}}...on MediaDataChangeNotification{id,type,mediaId,context,reason,createdAt,media{id,title{romaji,english,native,userPreferred}bannerImage,coverImage{medium,large}}}...on MediaMergeNotification{id,type,mediaId,deletedMediaTitles,context,reason,createdAt,media{id,title{romaji,english,native,userPreferred}bannerImage,coverImage{medium,large}}}...on MediaDeletionNotification{id,type,deletedMediaTitle,context,reason,createdAt,}}}}""",
            force = true
        )
        if (res != null && resetNotification) {
            val commentNotifications = PrefManager.getVal(PrefName.UnreadCommentNotifications, 0)
            res.data.user.unreadNotificationCount += commentNotifications
            PrefManager.setVal(PrefName.UnreadCommentNotifications, 0)
            Anilist.unreadNotificationCount = 0
        }
        return res
    }

    suspend fun getFeed(
        userId: Int?,
        global: Boolean = false,
        page: Int = 1,
        activityId: Int? = null
    ): FeedResponse? {
        val filter = if (activityId != null) "id:$activityId,"
        else if (userId != null) "userId:$userId,"
        else if (global) "isFollowing:false,hasRepliesOrTypeText:true,"
        else "isFollowing:true,"
        val typeIn =
            if (filter == "isFollowing:true,") "type_in:[TEXT,ANIME_LIST,MANGA_LIST,MEDIA_LIST]," else ""
        return executeQuery<FeedResponse>(
            """{Page(page:$page,perPage:$ITEMS_PER_PAGE){pageInfo{hasNextPage}activities(${filter}${typeIn}sort:ID_DESC){__typename ... on TextActivity{id userId type replyCount text(asHtml:true)siteUrl isLocked isSubscribed likeCount isLiked isPinned createdAt user{id name bannerImage avatar{medium large}}replies{id userId activityId text(asHtml:true)likeCount isLiked createdAt user{id name bannerImage avatar{medium large}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}... on ListActivity{id userId type replyCount status progress siteUrl isLocked isSubscribed likeCount isLiked isPinned createdAt user{id name bannerImage avatar{medium large}}media{id title{english romaji native userPreferred}bannerImage coverImage{medium large}isAdult}replies{id userId activityId text(asHtml:true)likeCount isLiked createdAt user{id name bannerImage avatar{medium large}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}... on MessageActivity{id recipientId messengerId type replyCount likeCount message(asHtml:true)isLocked isSubscribed isLiked isPrivate siteUrl createdAt recipient{id name bannerImage avatar{medium large}}messenger{id name bannerImage avatar{medium large}}replies{id userId activityId text(asHtml:true)likeCount isLiked createdAt user{id name bannerImage avatar{medium large}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}}}}""",
            force = true
        )
    }

    suspend fun getReplies(
        activityId: Int,
        page: Int = 1
    ): ReplyResponse? {
        val query =
            """{Page(page:$page,perPage:50){activityReplies(activityId:$activityId){id userId activityId text(asHtml:true)likeCount isLiked createdAt user{id name bannerImage avatar{medium large}}likes{id name isFollowing isFollower bannerImage avatar{medium large}}}}}"""
        return executeQuery(query, force = true)
    }

    suspend fun getUpcomingAnime(id: String): List<Media> = listQueries.getUpcomingAnime(id)

    suspend fun isUserFav(
        favType: AnilistMutations.FavType,
        id: Int
    ): Boolean {
        val res = getUserProfile(Anilist.userid ?: return false)
        return when (favType) {
            AnilistMutations.FavType.ANIME -> res?.data?.user?.favourites?.anime?.nodes?.any { it.id == id }
                ?: false

            AnilistMutations.FavType.MANGA -> res?.data?.user?.favourites?.manga?.nodes?.any { it.id == id }
                ?: false

            AnilistMutations.FavType.CHARACTER -> res?.data?.user?.favourites?.characters?.nodes?.any { it.id == id }
                ?: false

            AnilistMutations.FavType.STAFF -> res?.data?.user?.favourites?.staff?.nodes?.any { it.id == id }
                ?: false

            AnilistMutations.FavType.STUDIO -> res?.data?.user?.favourites?.studios?.nodes?.any { it.id == id }
                ?: false
        }
    }

    suspend fun getThreads(
        categoryId: Int? = null,
        mediaCategoryId: Int? = null,
        search: String? = null,
        sort: String = "ID_DESC",
        page: Int = 1
    ): nox.kiwami.connections.anilist.api.ForumThreadsResponse? {
        val categoryArg = if (categoryId != null) ", categoryId: $categoryId" else ""
        val mediaCategoryArg = if (mediaCategoryId != null) ", mediaCategoryId: $mediaCategoryId" else ""
        val searchArg = if (!search.isNullOrBlank()) ", search: \"$search\"" else ""
        val query = """{Page(page:$page,perPage:25){pageInfo{hasNextPage currentPage}threads(sort:[$sort] $categoryArg $mediaCategoryArg $searchArg){id title body userId replyCount viewCount isLocked isSticky isSubscribed isLiked likeCount createdAt updatedAt siteUrl user{id name avatar{medium large}bannerImage}categories{id name}mediaCategories{id title{userPreferred}coverImage{medium}}}}}"""
        return executeQuery(query, force = true)
    }

    suspend fun getThreadDetails(threadId: Int): nox.kiwami.connections.anilist.api.ForumThreadsResponse? {
        val query = """{Thread(id:$threadId){id title body userId replyCount viewCount isLocked isSticky isSubscribed isLiked likeCount createdAt updatedAt siteUrl user{id name avatar{medium large}bannerImage}categories{id name}mediaCategories{id title{userPreferred}coverImage{medium}}}}"""
        return executeQuery(query, force = true)
    }

    suspend fun getThreadComments(threadId: Int, page: Int = 1): nox.kiwami.connections.anilist.api.ThreadCommentsResponse? {
        val query = """{Page(page:$page,perPage:25){pageInfo{hasNextPage currentPage}threadComments(threadId:$threadId){id userId threadId comment isLocked isLiked likeCount createdAt updatedAt siteUrl user{id name avatar{medium large}bannerImage}childComments}}}"""
        return executeQuery(query, force = true)
    }

    suspend fun getMediaCharacters(mediaId: Int, page: Int = 1): Query.Media? = mediaQueries.getMediaCharacters(mediaId, page)

    suspend fun getMediaStaff(mediaId: Int, page: Int = 1): Query.Media? = mediaQueries.getMediaStaff(mediaId, page)

    suspend fun getUserRawBio(userId: Int): String? {
        val query = """{User(id:$userId){about(asHtml:false)}}"""
        val res = executeQuery<UserBioResponse>(query, force = true)
        return res?.data?.user?.about
    }
}

@kotlinx.serialization.Serializable
data class UserBioResponse(
    @kotlinx.serialization.SerialName("data")
    val data: Data? = null
) : java.io.Serializable {
    @kotlinx.serialization.Serializable
    data class Data(
        @kotlinx.serialization.SerialName("User")
        val user: BioUser? = null
    ) : java.io.Serializable {
        @kotlinx.serialization.Serializable
        data class BioUser(
            @kotlinx.serialization.SerialName("about")
            val about: String? = null
        ) : java.io.Serializable
    }
}
