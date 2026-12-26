package nox.kiwami.home

import androidx.fragment.app.activityViewModels
import nox.kiwami.R
import nox.kiwami.connections.anilist.AniMangaSearchResults
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistMangaViewModel

class MangaFragment : DiscoveryFragment() {
    val model: AnilistMangaViewModel by activityViewModels()
    override val screenId = R.id.discoveryManga
    override val loaded get() = model.loaded

    internal override fun state(): DiscoveryState {
        val owner = viewLifecycleOwner
        if (model.notSet) {
            model.notSet = false
            model.aniMangaSearchResults = AniMangaSearchResults(
                "MANGA", isAdult = false, onList = false, results = mutableListOf(),
                hasNextPage = true, sort = Anilist.sortBy[1]
            )
        }
        return DiscoveryState(
            requireActivity(), owner, false, listOf(
                DiscoveryRow(R.string.trending_manga, model.getPopularManga(), owner),
                DiscoveryRow(R.string.trending_manhwa, model.getPopularManhwa(), owner),
                DiscoveryRow(R.string.trending_novel, model.getPopularNovel(), owner),
                DiscoveryRow(R.string.top_rated, model.getTopRated(), owner),
                DiscoveryRow(R.string.most_favourite, model.getMostFav(), owner)
            ),
            model.getTrending(), model.getPopular(), model.aniMangaSearchResults,
            accept = { page ->
                val fresh = model.appliedPopular !== page
                if (fresh) model.appliedPopular = page
                fresh
            },
            loadAll = { include, force ->
                model.loadAll(include, force)
                model.loaded = true
            },
            loadPopular = { model.loadPopular("MANGA", sort = Anilist.sortBy[1], onList = it) },
            next = { model.loadNextPage(model.aniMangaSearchResults) },
            seasonIndex = { 1 },
            changeSeason = { _ -> Unit }
        )
    }
}
