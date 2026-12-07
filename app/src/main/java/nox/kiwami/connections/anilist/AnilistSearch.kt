package nox.kiwami.connections.anilist

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

class AnilistSearch : ViewModel() {

    enum class SearchType {
        ANIME, MANGA, CHARACTER, STAFF, STUDIO, USER;

        companion object {

            fun SearchType.toAnilistString(): String {
                return when (this) {
                    ANIME -> "ANIME"
                    MANGA -> "MANGA"
                    CHARACTER -> "CHARACTER"
                    STAFF -> "STAFF"
                    STUDIO -> "STUDIO"
                    USER -> "USER"
                }
            }

            fun fromString(string: String): SearchType {
                return when (string.uppercase()) {
                    "ANIME" -> ANIME
                    "MANGA" -> MANGA
                    "CHARACTER" -> CHARACTER
                    "STAFF" -> STAFF
                    "STUDIO" -> STUDIO
                    "USER" -> USER
                    else -> throw IllegalArgumentException("Invalid search type")
                }
            }
        }
    }

    var searched = false
    var notSet = true
    lateinit var aniMangaSearchResults: AniMangaSearchResults
    private val aniMangaResult: MutableLiveData<AniMangaSearchResults?> =
        MutableLiveData<AniMangaSearchResults?>(null)

    lateinit var characterSearchResults: CharacterSearchResults
    private val characterResult: MutableLiveData<CharacterSearchResults?> =
        MutableLiveData<CharacterSearchResults?>(null)

    lateinit var studioSearchResults: StudioSearchResults
    private val studioResult: MutableLiveData<StudioSearchResults?> =
        MutableLiveData<StudioSearchResults?>(null)

    lateinit var staffSearchResults: StaffSearchResults
    private val staffResult: MutableLiveData<StaffSearchResults?> =
        MutableLiveData<StaffSearchResults?>(null)

    lateinit var userSearchResults: UserSearchResults
    private val userResult: MutableLiveData<UserSearchResults?> =
        MutableLiveData<UserSearchResults?>(null)

    fun <T> getSearch(type: SearchType): MutableLiveData<T?> {
        return when (type) {
            SearchType.ANIME, SearchType.MANGA -> aniMangaResult as MutableLiveData<T?>
            SearchType.CHARACTER -> characterResult as MutableLiveData<T?>
            SearchType.STUDIO -> studioResult as MutableLiveData<T?>
            SearchType.STAFF -> staffResult as MutableLiveData<T?>
            SearchType.USER -> userResult as MutableLiveData<T?>
        }
    }

    suspend fun loadSearch(type: SearchType) {
        when (type) {
            SearchType.ANIME, SearchType.MANGA -> loadAniMangaSearch(aniMangaSearchResults)
            SearchType.CHARACTER -> loadCharacterSearch(characterSearchResults)
            SearchType.STUDIO -> loadStudiosSearch(studioSearchResults)
            SearchType.STAFF -> loadStaffSearch(staffSearchResults)
            SearchType.USER -> loadUserSearch(userSearchResults)
        }
    }

    suspend fun loadNextPage(type: SearchType) {
        when (type) {
            SearchType.ANIME, SearchType.MANGA -> loadNextAniMangaPage(aniMangaSearchResults)
            SearchType.CHARACTER -> loadNextCharacterPage(characterSearchResults)
            SearchType.STUDIO -> loadNextStudiosPage(studioSearchResults)
            SearchType.STAFF -> loadNextStaffPage(staffSearchResults)
            SearchType.USER -> loadNextUserPage(userSearchResults)
        }
    }

    fun hasNextPage(type: SearchType): Boolean {
        return when (type) {
            SearchType.ANIME, SearchType.MANGA -> aniMangaSearchResults.hasNextPage
            SearchType.CHARACTER -> characterSearchResults.hasNextPage
            SearchType.STUDIO -> studioSearchResults.hasNextPage
            SearchType.STAFF -> staffSearchResults.hasNextPage
            SearchType.USER -> userSearchResults.hasNextPage
        }
    }

    fun resultsIsNotEmpty(type: SearchType): Boolean {
        return when (type) {
            SearchType.ANIME, SearchType.MANGA -> aniMangaSearchResults.results.isNotEmpty()
            SearchType.CHARACTER -> characterSearchResults.results.isNotEmpty()
            SearchType.STUDIO -> studioSearchResults.results.isNotEmpty()
            SearchType.STAFF -> staffSearchResults.results.isNotEmpty()
            SearchType.USER -> userSearchResults.results.isNotEmpty()
        }
    }

    fun size(type: SearchType): Int {
        return when (type) {
            SearchType.ANIME, SearchType.MANGA -> aniMangaSearchResults.results.size
            SearchType.CHARACTER -> characterSearchResults.results.size
            SearchType.STUDIO -> studioSearchResults.results.size
            SearchType.STAFF -> staffSearchResults.results.size
            SearchType.USER -> userSearchResults.results.size
        }
    }

    fun clearResults(type: SearchType) {
        when (type) {
            SearchType.ANIME, SearchType.MANGA -> aniMangaSearchResults.results.clear()
            SearchType.CHARACTER -> characterSearchResults.results.clear()
            SearchType.STUDIO -> studioSearchResults.results.clear()
            SearchType.STAFF -> staffSearchResults.results.clear()
            SearchType.USER -> userSearchResults.results.clear()
        }
    }

    private suspend fun loadAniMangaSearch(r: AniMangaSearchResults) {
        aniMangaResult.postValue(
            Anilist.query.searchAniManga(
                r.type,
                r.page,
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
            )
        )
    }

    private suspend fun loadCharacterSearch(r: CharacterSearchResults) {
        characterResult.postValue(Anilist.query.searchCharacters(r.page, r.search))
    }

    private suspend fun loadStudiosSearch(r: StudioSearchResults) {
        studioResult.postValue(Anilist.query.searchStudios(r.page, r.search))
    }

    private suspend fun loadStaffSearch(r: StaffSearchResults) {
        staffResult.postValue(Anilist.query.searchStaff(r.page, r.search))
    }

    private suspend fun loadUserSearch(r: UserSearchResults) {
        userResult.postValue(Anilist.query.searchUsers(r.page, r.search))
    }

    private suspend fun loadNextAniMangaPage(r: AniMangaSearchResults) {
        aniMangaResult.postValue(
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
                r.season
            )
        )
    }

    private suspend fun loadNextCharacterPage(r: CharacterSearchResults) {
        characterResult.postValue(Anilist.query.searchCharacters(r.page + 1, r.search))
    }

    private suspend fun loadNextStudiosPage(r: StudioSearchResults) {
        studioResult.postValue(Anilist.query.searchStudios(r.page + 1, r.search))
    }

    private suspend fun loadNextStaffPage(r: StaffSearchResults) {
        staffResult.postValue(Anilist.query.searchStaff(r.page + 1, r.search))
    }

    private suspend fun loadNextUserPage(r: UserSearchResults) {
        userResult.postValue(Anilist.query.searchUsers(r.page + 1, r.search))
    }
}
