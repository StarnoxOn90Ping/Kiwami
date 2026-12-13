package nox.kiwami.connections.links

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

class LinkStateHolder(private val anilistId: Int) {
    private val refreshTick = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: Flow<LinkUiState> = refreshTick.flatMapLatest {
        combine(
            TrackerLinks.observe(MalTracker.id, anilistId),
            SyncQueue.observeOne(MalTracker.id, anilistId),
            LinkCheckFailures.observe(anilistId)
        ) { link, job, failure ->
            LinkUiState.from(
                link = link,
                job = job,
                connected = MalAuth.isLoggedIn,
                syncEnabled = PrefManager.getVal<Boolean>(PrefName.MalSyncEnabled),
                failure = failure
            )
        }
    }.distinctUntilChanged()

    fun refresh() {
        refreshTick.value += 1
    }
}
