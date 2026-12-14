package nox.kiwami.connections.anilist

import nox.kiwami.connections.local.LocalMediaStatus
import nox.kiwami.connections.mal.MalMediaStatus
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist.authorRoles
import nox.kiwami.connections.anilist.Anilist.executeQuery
import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.anilist.api.MediaList
import nox.kiwami.connections.anilist.api.Page
import nox.kiwami.connections.anilist.api.Query
import nox.kiwami.currContext
import nox.kiwami.isOnline
import nox.kiwami.media.Author
import nox.kiwami.media.Character
import nox.kiwami.media.Media
import nox.kiwami.media.Studio
import nox.kiwami.profile.User
import nox.kiwami.util.Logger
import nox.kiwami.snackString
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class AnilistMediaQueries {
    suspend fun getMedia(id: Int, type: String? = null): Media? {
        val typeArg = if (type != null) "type: $type," else ""
        val response = executeQuery<Query.Media>(
            """{Media($typeArg id:$id){id idMal status chapters episodes nextAiringEpisode{episode}type meanScore isAdult isFavourite format bannerImage coverImage{large}title{english romaji userPreferred}mediaListEntry{progress private score(format:POINT_100)status}}}""",
            force = true
        )
        val fetchedMedia = response?.data?.media ?: return null
        return Media(fetchedMedia)
    }

    suspend fun getMediaList(ids: List<Int>): List<Media>? {
        if (ids.isEmpty()) return null

        val idsString = ids.joinToString(",")
        val response = executeQuery<Query.MediaList>(
            """{Page(page:1,perPage:50){media(id_in:[${idsString}],isAdult:false){id mediaListEntry{progress private score(format:POINT_100) status} idMal type isAdult popularity status(version:2) chapters episodes nextAiringEpisode{episode} meanScore isFavourite format bannerImage coverImage{large} title{english romaji userPreferred} startDate{year}}}}""",
            force = true
        )
        val fetchedMediaList = response?.data?.page?.media ?: return null
        return fetchedMediaList.map {
            Media(it)
        }
    }

    suspend fun detailsChangedSinceCache(id: Int): Boolean {
        val cached = MediaDetailsCache.get(id) ?: return false
        val fresh = executeQuery<Query.Media>(fullMediaInformation(id), force = true) ?: return false
        if (fresh.data?.media == null) return false
        if (MediaDetailsCache.fingerprint(fresh) == MediaDetailsCache.fingerprint(cached)) return false
        MediaDetailsCache.put(id, fresh)
        return true
    }

    suspend fun mediaDetails(media: Media): Media {
        media.cameFromContinue = false
        coroutineScope {
            val anilist = async {
                var response = MediaDetailsCache.get(media.id)
                    ?: executeQuery<Query.Media>(fullMediaInformation(media.id), force = true)
                        ?.also { if (it.data?.media != null) MediaDetailsCache.put(media.id, it) }
                if (response != null) {
                    fun parse() {
                        val fetchedMedia = response?.data?.media ?: return
                        val user = response?.data?.page
                        if (fetchedMedia.idMal != null) media.idMAL = fetchedMedia.idMal
                        media.isFav = fetchedMedia.isFavourite ?: false
                        media.source = fetchedMedia.source?.toString()?.replace("_", " ")?.lowercase()?.split(" ")?.joinToString(" ") { it.replaceFirstChar(Char::titlecase) }
                        media.countryOfOrigin = fetchedMedia.countryOfOrigin
                        media.format = fetchedMedia.format?.toString()
                        media.cover = fetchedMedia.coverImage?.large ?: media.cover
                        media.banner = fetchedMedia.bannerImage ?: media.banner
                        media.favourites = fetchedMedia.favourites
                        media.popularity = fetchedMedia.popularity
                        media.startDate = fetchedMedia.startDate
                        media.endDate = fetchedMedia.endDate
                        media.streamingEpisodes = fetchedMedia.streamingEpisodes
                        if (fetchedMedia.genres != null) {
                            media.genres = arrayListOf()
                            fetchedMedia.genres?.forEach { i ->
                                media.genres.add(i)
                            }
                        }

                        media.trailer = fetchedMedia.trailer?.let { i ->
                            if (i.site != null && i.site.toString() == "youtube")
                                i.id.toString().trim('"')
                            else null
                        }

                        fetchedMedia.synonyms?.apply {
                            media.synonyms = arrayListOf()
                            this.forEach { i ->
                                media.synonyms.add(
                                    i
                                )
                            }
                        }

                        fetchedMedia.tags?.apply {
                            media.tags = arrayListOf()
                            media.tagsIsSpoiler = arrayListOf()
                            this.forEach { i ->
                                media.tags.add("${i.name} : ${i.rank.toString()}%")
                                media.tagsIsSpoiler.add(i.isMediaSpoiler == true)
                            }
                        }

                        media.description = fetchedMedia.description.toString()

                        if (fetchedMedia.characters != null) {
                            media.characters = arrayListOf()
                            fetchedMedia.characters?.edges?.forEach { i ->
                                i.node?.apply {
                                    media.characters?.add(
                                        Character(
                                            id = id,
                                            name = i.node?.name?.userPreferred,
                                            image = i.node?.image?.medium,
                                            banner = media.banner ?: media.cover,
                                            isFav = i.node?.isFavourite ?: false,
                                            role = when (i.role.toString()) {
                                                "MAIN" -> currContext()?.getString(R.string.main_role)
                                                    ?: "MAIN"

                                                "SUPPORTING" -> currContext()?.getString(R.string.supporting_role)
                                                    ?: "SUPPORTING"

                                                else -> i.role.toString()
                                            },
                                            voiceActor = i.voiceActors?.map {
                                                Author(
                                                    id = it.id,
                                                    name = it.name?.userPreferred,
                                                    image = it.image?.large,
                                                    role = it.languageV2
                                                )
                                            }?.distinctBy { it.id }?.let { ArrayList(it) }
                                        )
                                    )
                                }
                            }
                        }
                        if (fetchedMedia.staff != null) {
                            media.staff = arrayListOf()
                            fetchedMedia.staff?.edges?.forEach { i ->
                                i.node?.apply {
                                    media.staff?.add(
                                        Author(
                                            id = id,
                                            name = i.node?.name?.userPreferred,
                                            image = i.node?.image?.large,
                                            role = when (i.role.toString()) {
                                                "MAIN" -> currContext()?.getString(R.string.main_role)
                                                    ?: "MAIN"

                                                "SUPPORTING" -> currContext()?.getString(R.string.supporting_role)
                                                    ?: "SUPPORTING"

                                                else -> i.role.toString()
                                            }
                                        )
                                    )
                                }
                            }
                        }
                        if (fetchedMedia.relations != null) {
                            media.relations = arrayListOf()
                            fetchedMedia.relations?.edges?.forEach { mediaEdge ->
                                val m = Media(mediaEdge)
                                media.relations?.add(m)
                                if (m.relation == "SEQUEL") {
                                    media.sequel =
                                        if ((media.sequel?.popularity ?: 0) < (m.popularity
                                                ?: 0)
                                        ) m else media.sequel

                                } else if (m.relation == "PREQUEL") {
                                    media.prequel =
                                        if ((media.prequel?.popularity ?: 0) < (m.popularity
                                                ?: 0)
                                        ) m else media.prequel
                                }
                            }
                            media.relations?.sortByDescending { it.popularity }
                            media.relations?.sortByDescending { it.startDate?.year }
                            media.relations?.sortBy { it.relation }
                        }
                        if (fetchedMedia.recommendations != null) {
                            media.recommendations = arrayListOf()
                            media.recommendationList = arrayListOf()
                            fetchedMedia.recommendations?.nodes?.forEach { i ->
                                media.recommendationList?.add(i)
                                i.mediaRecommendation?.apply {
                                    media.recommendations?.add(
                                        Media(this)
                                    )
                                }
                            }
                        }
                        media.stats = fetchedMedia.stats
                        media.rankings = fetchedMedia.rankings
                        if (fetchedMedia.reviews?.nodes != null) {
                            media.review = fetchedMedia.reviews!!.nodes as ArrayList<Query.Review>
                        }
                        if (user?.mediaList?.isNotEmpty() == true) {
                            media.users = user.mediaList?.mapNotNull {
                                it.user?.let { user ->
                                    if (user.id != Anilist.userid) {
                                        User(
                                            user.id,
                                            user.name ?: "Unknown",
                                            user.avatar?.large,
                                            "",
                                            it.status?.toString(),
                                            it.score,
                                            it.progress,
                                            fetchedMedia.episodes ?: fetchedMedia.chapters,
                                        )
                                    } else null
                                }
                            }?.toCollection(arrayListOf()) ?: arrayListOf()
                        }
                        if (fetchedMedia.mediaListEntry != null) {
                            fetchedMedia.mediaListEntry?.apply {
                                media.userProgress = progress
                                media.userProgressVolumes = progressVolumes
                                media.isListPrivate = private ?: false
                                media.notes = notes
                                media.userListId = id
                                media.userScore = score?.toInt() ?: 0
                                media.userStatus = status?.toString()
                                media.inCustomListsOf = customLists?.toMutableMap()
                                media.userRepeat = repeat ?: 0
                                media.userUpdatedAt = updatedAt?.toString()?.toLong()?.times(1000)
                                media.userCompletedAt = completedAt ?: FuzzyDate()
                                media.userStartedAt = startedAt ?: FuzzyDate()
                            }
                        } else {
                            media.isListPrivate = false
                            media.userStatus = null
                            media.userListId = null
                            media.userProgress = null
                            media.userProgressVolumes = null
                            media.userScore = 0
                            media.userRepeat = 0
                            media.userUpdatedAt = null
                            media.userCompletedAt = FuzzyDate()
                            media.userStartedAt = FuzzyDate()
                        }

                        if (media.anime != null) {
                            media.anime.episodeDuration = fetchedMedia.duration
                            media.anime.season = fetchedMedia.season?.toString()
                            media.anime.seasonYear = fetchedMedia.seasonYear

                            val studioEdges = fetchedMedia.studios?.edges
                            if (!studioEdges.isNullOrEmpty()) {
                                val mainNode = studioEdges.firstOrNull { it.isMain == true }?.node
                                    ?: studioEdges.firstOrNull { it.node?.isAnimationStudio == true }?.node
                                    ?: studioEdges.firstOrNull()?.node
                                if (mainNode != null) {
                                    media.anime.mainStudio = Studio(
                                        mainNode.id.toString(),
                                        mainNode.name ?: "N/A",
                                        mainNode.isFavourite ?: false,
                                        mainNode.favourites ?: 0,
                                        null
                                    )
                                }
                                val producerNodes = studioEdges.filter { it.isMain != true }.mapNotNull { it.node }
                                    .filter { it.id.toString() != media.anime.mainStudio?.id }
                                if (producerNodes.isNotEmpty()) {
                                    media.anime.producers = ArrayList(producerNodes.map {
                                        Studio(
                                            it.id.toString(),
                                            it.name ?: "N/A",
                                            it.isFavourite ?: false,
                                            it.favourites ?: 0,
                                            null
                                        )
                                    })
                                }
                            } else {
                                fetchedMedia.studios?.nodes?.apply {
                                    if (isNotEmpty()) {
                                        val studioNode = firstOrNull { it.isAnimationStudio == true } ?: get(0)
                                        media.anime.mainStudio = Studio(
                                            studioNode.id.toString(),
                                            studioNode.name ?: "N/A",
                                            studioNode.isFavourite ?: false,
                                            studioNode.favourites ?: 0,
                                            null
                                        )
                                    }
                                }
                                if (media.anime.mainStudio == null) {
                                    fetchedMedia.producers?.nodes?.firstOrNull { it.isAnimationStudio == true }?.let { studioNode ->
                                        media.anime.mainStudio = Studio(
                                            studioNode.id.toString(),
                                            studioNode.name ?: "N/A",
                                            studioNode.isFavourite ?: false,
                                            studioNode.favourites ?: 0,
                                            null
                                        )
                                    }
                                }
                                fetchedMedia.producers?.nodes?.apply {
                                    val remaining = filter { it.id.toString() != media.anime.mainStudio?.id }
                                    if (remaining.isNotEmpty()) {
                                        media.anime.producers = ArrayList(remaining.map {
                                            Studio(
                                                it.id.toString(),
                                                it.name ?: "N/A",
                                                it.isFavourite ?: false,
                                                it.favourites ?: 0,
                                                null
                                            )
                                        })
                                    }
                                }
                            }

                            fetchedMedia.staff?.edges?.find { authorRoles.contains(it.role?.trim()) }?.node?.let {
                                media.anime.author = Author(
                                    it.id,
                                    it.name?.userPreferred ?: "N/A",
                                    it.image?.medium,
                                    "AUTHOR"
                                )
                            }

                            media.anime.nextAiringEpisodeTime =
                                fetchedMedia.nextAiringEpisode?.airingAt?.toLong()

                            fetchedMedia.externalLinks?.forEach { i ->
                                when (i.site.lowercase()) {
                                    "youtube" -> media.anime.youtube = i.url
                                    "crunchyroll" -> media.crunchySlug =
                                        i.url?.split("/")?.getOrNull(3)

                                    "vrv" -> media.vrvId = i.url?.split("/")?.getOrNull(4)
                                }
                            }
                        } else if (media.manga != null) {
                            fetchedMedia.staff?.edges?.find { authorRoles.contains(it.role?.trim()) }?.node?.let {
                                media.manga.author = Author(
                                    it.id,
                                    it.name?.userPreferred ?: "N/A",
                                    it.image?.medium,
                                    "AUTHOR"
                                )
                            }
                        }

                        if (!fetchedMedia.externalLinks.isNullOrEmpty()) {
                            media.externalLinks = ArrayList(fetchedMedia.externalLinks!!)
                        }

                        media.shareLink = fetchedMedia.siteUrl
                    }

                    if (response.data?.media != null) parse()
                    else {
                        snackString(currContext()?.getString(R.string.adult_stuff))
                        response = executeQuery(
                            fullMediaInformation(media.id),
                            force = true,
                            useToken = false
                        )
                        if (response?.data?.media != null) parse()
                        else snackString(currContext()?.getString(R.string.what_did_you_open))
                    }
                } else {
                    if (currContext()?.let { isOnline(it) } == true) {
                        snackString(currContext()?.getString(R.string.error_getting_data))
                    } else {
                    }
                }
            }
            val mal = async {
                if (media.idMAL == null) {
                    anilist.await()
                }
                if (media.idMAL == null && media.id != 0) {
                    media.idMAL = nox.kiwami.data.anime.IdMappers.getMalId(media.id)
                }
                if (media.idMAL != null && media.anime != null) {
                    nox.kiwami.data.anime.ThemeSongs.load(media)
                }
            }
            awaitAll(anilist, mal)
        }
        return media
    }

    suspend fun getMediaFollowers(media: Media): ArrayList<User> {
        if (media.id == 0 || Anilist.token == null) return arrayListOf()
        val res = executeQuery<Query.Page>(
            """{Page(page:1){mediaList(isFollowing:true,sort:[STATUS],mediaId:${media.id}){id status score(format:POINT_100) progress progressVolumes user{id name avatar{large medium}}}}}""",
            force = true
        )
        val list = res?.data?.page?.mediaList
        if (list == null) {
            Logger.log("Followers: no data for media ${media.id}: ${Anilist.lastError}")
            return arrayListOf()
        }
        val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
        return list.mapNotNull {
            it.user?.let { u ->
                if (u.id != Anilist.userid) {
                    User(
                        u.id,
                        u.name ?: "Unknown",
                        u.avatar?.large,
                        "",
                        it.status?.toString(),
                        it.score,
                        it.progress,
                        total,
                    )
                } else null
            }
        }.toCollection(arrayListOf())
    }

    suspend fun userMediaDetails(media: Media): Media {
        val query =
            """{Media(id:${media.id}){id mediaListEntry{id status progress progressVolumes private repeat customLists updatedAt startedAt{year month day}completedAt{year month day}}isFavourite idMal}}"""
        coroutineScope {
            val anilist = async {
                var response = executeQuery<Query.Media>(query, force = true, show = true)
                if (response != null) {
                    fun parse() {
                        val fetchedMedia = response?.data?.media ?: return
                        media.isFav = fetchedMedia.isFavourite ?: false

                        if (fetchedMedia.mediaListEntry != null) {
                            fetchedMedia.mediaListEntry?.apply {
                                media.userProgress = progress
                                media.userProgressVolumes = progressVolumes
                                media.isListPrivate = private ?: false
                                media.userListId = id
                                media.userStatus = status?.toString()
                                media.inCustomListsOf = customLists?.toMutableMap()
                                media.userRepeat = repeat ?: 0
                                media.userUpdatedAt = updatedAt?.toString()?.toLong()?.times(1000)
                                media.userCompletedAt = completedAt ?: FuzzyDate()
                                media.userStartedAt = startedAt ?: FuzzyDate()
                            }
                        } else {
                            media.isListPrivate = false
                            media.userStatus = null
                            media.userListId = null
                            media.userProgress = null
                            media.userProgressVolumes = null
                            media.userRepeat = 0
                            media.userUpdatedAt = null
                            media.userCompletedAt = FuzzyDate()
                            media.userStartedAt = FuzzyDate()
                        }
                    }

                    if (response.data?.media != null) parse()
                    else {
                        response = executeQuery(query, force = true, useToken = false)
                        if (response?.data?.media != null) parse()
                    }
                }
            }
            awaitAll(anilist)
        }
        MalMediaStatus.apply(media)
        LocalMediaStatus.apply(media)
        return media
    }

    suspend fun getReviews(
        mediaId: Int,
        page: Int = 1,
        sort: String = "SCORE_DESC"
    ): Query.ReviewsResponse? {
        return executeQuery<Query.ReviewsResponse>(
            """{Page(page:$page,perPage:10){$standardPageInformation reviews(mediaId:$mediaId,sort:$sort){id,mediaId,mediaType,summary,body(asHtml:true)rating,ratingAmount,userRating,score,private,siteUrl,createdAt,updatedAt,user{id,name,bannerImage avatar{medium,large}}}}}""",
            force = true
        )
    }

    suspend fun getMediaCharacters(mediaId: Int, page: Int = 1): Query.Media? {
        val query = """{Media(id:$mediaId){characters(sort:[ROLE,FAVOURITES_DESC],page:$page,perPage:25){pageInfo{hasNextPage currentPage}edges{role voiceActors{id name{userPreferred}image{medium large}languageV2}node{id name{userPreferred}image{medium large}isFavourite}}}}}"""
        return executeQuery(query, force = true, noCache = false)
    }

    suspend fun getMediaStaff(mediaId: Int, page: Int = 1): Query.Media? {
        val query = """{Media(id:$mediaId){staff(sort:[RELEVANCE,ID],page:$page,perPage:25){pageInfo{hasNextPage currentPage}edges{role node{id name{userPreferred}image{medium large}}}}}}"""
        return executeQuery(query, force = true, noCache = false)
    }
}
