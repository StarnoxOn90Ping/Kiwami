package nox.kiwami.home

import androidx.fragment.app.activityViewModels
import nox.kiwami.R
import nox.kiwami.connections.anilist.AniMangaSearchResults
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistAnimeViewModel

class AnimeFragment : DiscoveryFragment() {
    val model: AnilistAnimeViewModel by activityViewModels()
    override val screenId = R.id.discoveryAnime
    override val loaded get() = model.loaded

    internal override fun state(): DiscoveryState {
        val owner = viewLifecycleOwner
        if (model.notSet) {
            model.notSet = false
            model.aniMangaSearchResults = AniMangaSearchResults(
                "ANIME", isAdult = false, onList = false, results = mutableListOf(),
                hasNextPage = true, sort = Anilist.sortBy[1]
            )
        }
        return DiscoveryState(
            requireActivity(), owner, true, listOf(
                DiscoveryRow(R.string.updated, model.getUpdated(), owner),
                DiscoveryRow(R.string.trending_movies, model.getMovies(), owner),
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
            loadPopular = { model.loadPopular("ANIME", sort = Anilist.sortBy[1], onList = it) },
            next = { model.loadNextPage(model.aniMangaSearchResults) },
            seasonIndex = { model.trendingSeason },
            changeSeason = { model.loadTrending(it) }
        )
    }
}
