package nox.kiwami.connections.anilist

import nox.kiwami.connections.tracking.ListSources
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.connections.anilist.api.FeedResponse
import nox.kiwami.connections.anilist.api.NotificationResponse
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.connections.anilist.api.ReplyResponse
import nox.kiwami.media.Author
import nox.kiwami.media.Character
import nox.kiwami.media.Media
import nox.kiwami.media.Studio
import nox.kiwami.profile.User

class AnilistQueries {
    private val homeQueries = AnilistHomeQueries()

    private val searchQueries = AnilistSearchQueries()

    private val mediaQueries = AnilistMediaQueries()

    private val listQueries = AnilistListQueries()

    private val profileQueries = AnilistProfileQueries()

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

    suspend fun getUserData(): Boolean = profileQueries.getUserData()

    suspend fun getMedia(id: Int, type: String? = null): Media? = mediaQueries.getMedia(id, type)

    suspend fun getMediaList(ids: List<Int>): List<Media>? = mediaQueries.getMediaList(ids)

    suspend fun detailsChangedSinceCache(id: Int): Boolean = mediaQueries.detailsChangedSinceCache(id)

    suspend fun mediaDetails(media: Media): Media = mediaQueries.mediaDetails(media)

    suspend fun getMediaFollowers(media: Media): ArrayList<User> = mediaQueries.getMediaFollowers(media)

    suspend fun userMediaDetails(media: Media): Media = mediaQueries.userMediaDetails(media)

    fun invalidateUserStatusCache() = homeQueries.invalidateUserStatusCache()

    suspend fun getUserStatus(forceRefresh: Boolean = false): ArrayList<User>? = homeQueries.getUserStatus(forceRefresh)

    suspend fun getRecommendations(page: Int, perPage: Int = 50): Pair<ArrayList<Media>, Boolean> = homeQueries.getRecommendations(page, perPage)

    suspend fun initHomePage(): Map<String, ArrayList<Media>> = homeQueries.initHomePage()

    suspend fun getBannerImages(): ArrayList<String?> = homeQueries.getBannerImages()

    suspend fun getMediaLists(
        anime: Boolean,
        userId: Int,
        sortOrder: String? = null
    ): MutableMap<String, ArrayList<Media>> =
        if (TrackerAccounts.anilistConnected) profileQueries.getMediaLists(anime, userId, sortOrder)
        else ListSources.mediaLists(anime, sortOrder)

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

    suspend fun getCharacterDetails(character: Character): Character = profileQueries.getCharacterDetails(character)

    suspend fun getStudioDetails(studio: Studio): Studio = profileQueries.getStudioDetails(studio)

    suspend fun getAuthorDetails(author: Author): Author = profileQueries.getAuthorDetails(author)

    suspend fun getReviews(
        mediaId: Int,
        page: Int = 1,
        sort: String = "SCORE_DESC"
    ): Query.ReviewsResponse? = mediaQueries.getReviews(mediaId, page, sort)

    suspend fun getUserProfile(id: Int): Query.UserProfileResponse? = profileQueries.getUserProfile(id)

    suspend fun getUserProfile(username: String): Query.UserProfileResponse? = profileQueries.getUserProfile(username)

    suspend fun getUserStatistics(id: Int, sort: String = "ID"): Query.StatisticsResponse? = profileQueries.getUserStatistics(id, sort)

    suspend fun userFollowing(id: Int): List<nox.kiwami.connections.anilist.api.User> = profileQueries.userFollowing(id)

    suspend fun userFollowers(id: Int): List<nox.kiwami.connections.anilist.api.User> = profileQueries.userFollowers(id)

    suspend fun initProfilePage(id: Int): Query.ProfilePageMedia? = profileQueries.initProfilePage(id)

    suspend fun getNotifications(
        id: Int,
        page: Int = 1,
        resetNotification: Boolean = true,
        type: Boolean? = null
    ): NotificationResponse? = profileQueries.getNotifications(id, page, resetNotification, type)

    suspend fun getFeed(
        userId: Int?,
        global: Boolean = false,
        page: Int = 1,
        activityId: Int? = null
    ): FeedResponse? = profileQueries.getFeed(userId, global, page, activityId)

    suspend fun getReplies(
        activityId: Int,
        page: Int = 1
    ): ReplyResponse? = profileQueries.getReplies(activityId, page)

    suspend fun getUpcomingAnime(id: String): List<Media> = listQueries.getUpcomingAnime(id)

    suspend fun isUserFav(
        favType: AnilistMutations.FavType,
        id: Int
    ): Boolean = profileQueries.isUserFav(favType, id)

    suspend fun getThreads(
        categoryId: Int? = null,
        mediaCategoryId: Int? = null,
        search: String? = null,
        sort: String = "ID_DESC",
        page: Int = 1
    ): nox.kiwami.connections.anilist.api.ForumThreadsResponse? = profileQueries.getThreads(categoryId, mediaCategoryId, search, sort, page)

    suspend fun getThreadDetails(threadId: Int): nox.kiwami.connections.anilist.api.ForumThreadsResponse? = profileQueries.getThreadDetails(threadId)

    suspend fun getThreadComments(threadId: Int, page: Int = 1): nox.kiwami.connections.anilist.api.ThreadCommentsResponse? = profileQueries.getThreadComments(threadId, page)

    suspend fun getMediaCharacters(mediaId: Int, page: Int = 1): Query.Media? = mediaQueries.getMediaCharacters(mediaId, page)

    suspend fun getMediaStaff(mediaId: Int, page: Int = 1): Query.Media? = mediaQueries.getMediaStaff(mediaId, page)

    suspend fun getUserRawBio(userId: Int): String? = profileQueries.getUserRawBio(userId)
}
