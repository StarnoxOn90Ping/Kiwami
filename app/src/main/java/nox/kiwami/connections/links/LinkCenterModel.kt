package nox.kiwami.connections.links

import nox.kiwami.connections.sync.SyncJob
import nox.kiwami.connections.sync.SyncStatus

enum class LinkFilter { All, Review, NoMatch, Skipped, Failed }

data class LinkCenterRow(val link: TrackerLink, val job: SyncJob?) {
    fun matches(filter: LinkFilter): Boolean = when (filter) {
        LinkFilter.All -> true
        LinkFilter.Review -> link.state == LinkState.Doubtful
        LinkFilter.NoMatch -> link.state == LinkState.Mismatch
        LinkFilter.Skipped -> link.state == LinkState.Skipped
        LinkFilter.Failed -> job?.status == SyncStatus.Failed
    }

    val canConfirmInBulk: Boolean
        get() = link.state == LinkState.Doubtful && link.source == LinkSource.IdMal &&
            link.remoteId != null && !link.confirmed

    val isUnsettled: Boolean
        get() = (link.state == LinkState.Doubtful || link.state == LinkState.Mismatch) &&
            !link.confirmed && link.source != LinkSource.Manual
}
