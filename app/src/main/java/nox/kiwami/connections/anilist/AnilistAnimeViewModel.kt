package nox.kiwami.connections.anilist

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import nox.kiwami.media.Media
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

class AnilistAnimeViewModel : ViewModel() {
    var searched = false
    var notSet = true
    lateinit var aniMangaSearchResults: AniMangaSearchResults
    var trendingSeason = 1
    private val type = "ANIME"
    private val trending: MutableLiveData<MutableList<Media>> =
        MutableLiveData<MutableList<Media>>(null)

    fun getTrending(): LiveData<MutableList<Media>> = trending
    @Suppress("NullSafeMutableLiveData")
    suspend fun loadTrending(i: Int) {
        trendingSeason = i
        val (season, year) = Anilist.currentSeasons[i]
        val results = Anilist.query.searchAniManga(
            type,
            perPage = 12,
            sort = Anilist.sortBy[2],
            season = season,
            seasonYear = year,
            hd = true,
            adultOnly = PrefManager.getVal(PrefName.AdultOnly)
        )?.results
        if (trendingSeason == i) trending.postValue(results)
    }


    private val animePopular = MutableLiveData<AniMangaSearchResults?>(null)

    fun getPopular(): LiveData<AniMangaSearchResults?> = animePopular
    suspend fun loadPopular(
        type: String,
        searchVal: String? = null,
        genres: ArrayList<String>? = null,
        sort: String = Anilist.sortBy[1],
        onList: Boolean = true,
    ) {
        animePopular.postValue(
            Anilist.query.searchAniManga(
                type,
                search = searchVal,
                onList = if (onList) null else false,
                sort = sort,
                genres = genres,
                adultOnly = PrefManager.getVal(PrefName.AdultOnly)
            )
        )
    }


    suspend fun loadNextPage(r: AniMangaSearchResults) {
        animePopular.postValue(
            Anilist.query.searchAniManga(
                r.type,
                r.page + 1,
                r.perPage,
                r.search,
                r.sort,
                r.genres,
                r.tags,
                r.status,
                r.source,
                r.format,
                r.countryOfOrigin,
                r.isAdult,
                r.onList,
                r.excludedGenres,
                r.excludedTags,
                r.startYear,
                r.seasonYear,
                r.season,
                adultOnly = PrefManager.getVal(PrefName.AdultOnly),
            )
        )
    }

    var loaded: Boolean = false
    private val updated: MutableLiveData<MutableList<Media>> =
        MutableLiveData<MutableList<Media>>(null)

    fun getUpdated(): LiveData<MutableList<Media>> = updated

    private val popularMovies: MutableLiveData<MutableList<Media>> =
        MutableLiveData<MutableList<Media>>(null)

    fun getMovies(): LiveData<MutableList<Media>> = popularMovies

    private val topRatedAnime: MutableLiveData<MutableList<Media>> =
        MutableLiveData<MutableList<Media>>(null)

    fun getTopRated(): LiveData<MutableList<Media>> = topRatedAnime

    private val mostFavAnime: MutableLiveData<MutableList<Media>> =
        MutableLiveData<MutableList<Media>>(null)

    fun getMostFav(): LiveData<MutableList<Media>> = mostFavAnime
    suspend fun loadAll(
        onList: Boolean = PrefManager.getVal(PrefName.PopularAnimeList),
        forceRefresh: Boolean = false
    ) {
        val key = MainPageCache.key(onList)
        val list = (if (forceRefresh) null else MainPageCache.load(MainPageCache.ANIME, key))
            ?: Anilist.query.loadAnimeList(onList).also { MainPageCache.save(MainPageCache.ANIME, key, it) }
        updated.postValue(list["recentUpdates"])
        popularMovies.postValue(list["trendingMovies"])
        topRatedAnime.postValue(list["topRated"])
        mostFavAnime.postValue(list["mostFav"])
        list["trending"]?.let {
            trendingSeason = 1
            trending.postValue(it)
        }
        list["popular"]?.let {
            animePopular.postValue(
                AniMangaSearchResults(
                    type = "ANIME",
                    isAdult = PrefManager.getVal(PrefName.AdultOnly),
                    onList = onList,
                    results = it,
                    hasNextPage = true,
                    page = 1,
                    sort = Anilist.sortBy[1]
                )
            )
        }
    }

}
