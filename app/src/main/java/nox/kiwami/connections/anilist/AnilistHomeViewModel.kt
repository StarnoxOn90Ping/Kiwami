package nox.kiwami.connections.anilist

import nox.kiwami.cache.HomeCache
import nox.kiwami.connections.tracking.TrackerAccounts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import nox.kiwami.connections.discord.Discord
import nox.kiwami.media.Media
import nox.kiwami.profile.User
import nox.kiwami.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AnilistHomeViewModel : ViewModel() {
    private val listImages: MutableLiveData<ArrayList<String?>> =
        MutableLiveData<ArrayList<String?>>(arrayListOf())

    fun getListImages(): LiveData<ArrayList<String?>> = listImages
    suspend fun setListImages() {
        val images = AnilistGate.background { Anilist.query.getBannerImages() }
        if (images != listImages.value) listImages.postValue(images)
    }

    // Last signature posted per home row. The cached page and the fresh page usually hold the
    // same data; posting it again made every row throw its adapter away and animate in again.
    private val postedSigs = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun postIfChanged(
        key: String,
        live: MutableLiveData<ArrayList<Media>>,
        list: ArrayList<Media>
    ) {
        val sig = mediaListSignature(list)
        if (live.value != null && postedSigs[key] == sig) return
        postedSigs[key] = sig
        live.postValue(list)
    }

    private val animeContinue: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getAnimeContinue(): LiveData<ArrayList<Media>> = animeContinue

    private val animeFav: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getAnimeFav(): LiveData<ArrayList<Media>> = animeFav

    private val animePlanned: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getAnimePlanned(): LiveData<ArrayList<Media>> = animePlanned

    private val mangaContinue: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getMangaContinue(): LiveData<ArrayList<Media>> = mangaContinue

    private val mangaFav: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getMangaFav(): LiveData<ArrayList<Media>> = mangaFav

    private val mangaPlanned: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getMangaPlanned(): LiveData<ArrayList<Media>> = mangaPlanned

    private val recommendation: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getRecommendation(): LiveData<ArrayList<Media>> = recommendation

    var recommendationPage: Int = 1
    var recommendationHasNextPage: Boolean = true
    var recommendationLoading: Boolean = false

    suspend fun loadMoreRecommendations(): ArrayList<Media>? {
        if (!recommendationHasNextPage || recommendationLoading) return null
        recommendationLoading = true
        return try {
            val currentList = recommendation.value ?: arrayListOf()
            val existingIds = currentList.map { it.id }.toMutableSet()
            val addedMedia = arrayListOf<Media>()
            var attempts = 0
            while (addedMedia.isEmpty() && recommendationHasNextPage && attempts < 3) {
                attempts++
                val nextPage = recommendationPage + 1
                val (newMedia, hasNext) = Anilist.query.getRecommendations(nextPage)
                recommendationPage = nextPage
                recommendationHasNextPage = hasNext
                val uniqueNew = newMedia.filter { it.id !in existingIds }
                if (uniqueNew.isNotEmpty()) {
                    addedMedia.addAll(uniqueNew)
                    existingIds.addAll(uniqueNew.map { it.id })
                }
            }
            if (addedMedia.isNotEmpty()) {
                currentList.addAll(addedMedia)
                postedSigs["recommendations"] = mediaListSignature(currentList)
                recommendation.postValue(currentList)
            }
            addedMedia
        } catch (e: Exception) {
            Logger.log("Failed to load more recommendations: ${e.message}")
            null
        } finally {
            recommendationLoading = false
        }
    }

    private val missingSequels: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getMissingSequels(): LiveData<ArrayList<Media>> = missingSequels

    private val userStatus: MutableLiveData<ArrayList<User>?> =
        MutableLiveData(null)

    fun getUserStatus(): LiveData<ArrayList<User>?> = userStatus
    suspend fun initUserStatus(forceRefresh: Boolean = false) {
        if (!TrackerAccounts.anilistConnected) {
            userStatus.postValue(arrayListOf())
            return
        }
        val keepIfSame = !forceRefresh && userStatus.value != null
        val before = userStatus.value?.let { userStatusSignature(it) }
        if (!keepIfSame) {
            userStatus.postValue(null)
        }
        val res = try {
            AnilistGate.background { Anilist.query.getUserStatus(forceRefresh) }
        } catch (_: Exception) {
            null
        }
        val result = res ?: arrayListOf()
        if (keepIfSame && before == userStatusSignature(result)) return
        userStatus.postValue(result)
    }

    private val hidden: MutableLiveData<ArrayList<Media>> =
        MutableLiveData<ArrayList<Media>>(null)

    fun getHidden(): LiveData<ArrayList<Media>> = hidden

    private var cacheRead = false
    private var pendingCache: Map<String, ArrayList<Media>>? = null

    suspend fun showCachedHome(): Boolean {
        val cached = Anilist.query.loadHomePageCache()
        pendingCache = cached
        cacheRead = true
        if (cached == null) return false
        postHomePageData(cached)
        return true
    }

    suspend fun initHomePage(forceRefresh: Boolean = false) {
        recommendationPage = 1
        recommendationHasNextPage = true
        recommendationLoading = false
        val alreadyRead = cacheRead
        val preloaded = pendingCache
        cacheRead = false
        pendingCache = null
        if (!forceRefresh) {
            val cachedRes = if (alreadyRead) preloaded else Anilist.query.loadHomePageCache()
            if (cachedRes != null) {
                if (!alreadyRead) postHomePageData(cachedRes)
                HomeCache.consumeDirty()
                if (nox.kiwami.cache.SmartCache.shouldSkipRefresh()) return
                CoroutineScope(Dispatchers.IO).launch { refreshInBackground() }
                return
            }
        }
        val res = Anilist.query.initHomePage()
        if (res.isNotEmpty()) {
            Anilist.query.saveHomePageCache(res)
            postHomePageData(res)
        }
    }

    private suspend fun refreshInBackground() {
        try {
            val freshRes = Anilist.query.initHomePage()
            if (freshRes.isNotEmpty()) {
                Anilist.query.saveHomePageCache(freshRes)
                withContext(Dispatchers.Main) {
                    postHomePageData(freshRes)
                }
            }
        } catch (e: Exception) {
            Logger.log(e)
        }
    }

    suspend fun refreshIfDirty() {
        if (!HomeCache.consumeDirty()) return
        if (nox.kiwami.cache.SmartCache.shouldSkipRefresh()) {
            HomeCache.markDirty()
            return
        }
        refreshInBackground()
    }

    private fun postHomePageData(res: Map<String, ArrayList<Media>>) {
        val library = nox.kiwami.cache.HomeCache.ROW_KEYS.map { res[it] }
        if (library.any { it != null }) {
            nox.kiwami.media.images.PinnedImages.setLibrary(library)
            nox.kiwami.connections.anilist.MediaDetailsCache.setLibrary(
                library.flatMap { it.orEmpty() }.map { it.id }.filter { it != 0 }
            )
        }
        res["currentAnime"]?.let { postIfChanged("currentAnime", animeContinue, it) }
        res["favoriteAnime"]?.let { postIfChanged("favoriteAnime", animeFav, it) }
        res["currentAnimePlanned"]?.let { postIfChanged("currentAnimePlanned", animePlanned, it) }
        res["currentManga"]?.let { postIfChanged("currentManga", mangaContinue, it) }
        res["favoriteManga"]?.let { postIfChanged("favoriteManga", mangaFav, it) }
        res["currentMangaPlanned"]?.let { postIfChanged("currentMangaPlanned", mangaPlanned, it) }
        res["recommendations"]?.let { postIfChanged("recommendations", recommendation, it) }
        res["missingSequels"]?.let { postIfChanged("missingSequels", missingSequels, it) }
        res["hidden"]?.let { postIfChanged("hidden", hidden, it) }
    }


    suspend fun loadMain(context: FragmentActivity) {
        Anilist.getSavedToken()
        Discord.getSavedToken()
        val ret = Anilist.query.getGenresAndTags()
        withContext(Dispatchers.Main) { genres.value = ret }
    
    }

    val empty = MutableLiveData<Boolean>(null)
    val homeSettled = MutableLiveData(false)

    var loaded: Boolean = false
    val genres: MutableLiveData<Boolean?> = MutableLiveData(null)
}
