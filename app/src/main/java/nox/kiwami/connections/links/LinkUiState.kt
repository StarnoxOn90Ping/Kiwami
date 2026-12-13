package nox.kiwami.connections.links

import nox.kiwami.connections.sync.SyncJob
import nox.kiwami.connections.sync.SyncStatus

enum class LightColor { Green, Yellow, Red, Grey, Slate }

enum class SyncBadge { None, Queued, Waiting, Failed }

data class LinkUiState(
    val light: LightColor,
    val badge: SyncBadge,
    val link: TrackerLink?,
    val job: SyncJob?,
    val connected: Boolean,
    val syncEnabled: Boolean,
    val failure: CheckFailure? = null
) {
    companion object {
        fun from(
            link: TrackerLink?,
            job: SyncJob?,
            connected: Boolean,
            syncEnabled: Boolean,
            failure: CheckFailure? = null
        ): LinkUiState {
            val light = when {
                !connected -> LightColor.Grey
                link == null -> if (failure != null) LightColor.Slate else LightColor.Grey
                else -> when (link.state) {
                    LinkState.Matched -> LightColor.Green
                    LinkState.Doubtful -> LightColor.Yellow
                    LinkState.Mismatch -> LightColor.Red
                    LinkState.Skipped -> LightColor.Grey
                }
            }
            val badge = when {
                !connected || job == null -> SyncBadge.None
                job.status == SyncStatus.Failed -> SyncBadge.Failed
                job.status == SyncStatus.Waiting -> SyncBadge.Waiting
                syncEnabled -> SyncBadge.Queued
                else -> SyncBadge.None
            }
            return LinkUiState(light, badge, link, job, connected, syncEnabled, failure)
        }
    }
}
