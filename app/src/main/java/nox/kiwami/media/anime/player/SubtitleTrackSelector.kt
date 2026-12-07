package nox.kiwami.media.anime.player

import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.C
import androidx.media3.common.C.TRACK_TYPE_TEXT
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import nox.kiwami.others.Xubtitle
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.util.Logger

@UnstableApi
internal class SubtitleTrackSelector(
    private val manager: PlayerSubtitleManager,
    private val activity: AppCompatActivity,
    private val playerView: PlayerView,
    private val customSubtitleView: Xubtitle,
    private val styler: SubtitleStyler,
    private val getPlayer: () -> ExoPlayer?
) {
    private val periodPrefix = Regex("^\\d+:")
    private fun Format.baseId() = id.orEmpty().replace(periodPrefix, "")

    private fun Tracks.textTracks() = groups
        .filter { it.type == TRACK_TYPE_TEXT }
        .flatMap { g -> (0 until g.length).map { g to it } }

    private fun findTextTrack(id: String?, label: String?): Pair<Tracks.Group, Int>? {
        val tracks = getPlayer()?.currentTracks?.textTracks() ?: return null
        return id?.let { want -> tracks.firstOrNull { (g, i) -> g.getTrackFormat(i).baseId() == want } }
            ?: label?.let { l ->
                tracks.firstOrNull { (g, i) ->
                    val f = g.getTrackFormat(i)
                    f.label.equals(l, ignoreCase = true) || f.language.equals(l, ignoreCase = true)
                }
            }
    }

    fun selectSubtitleTrack(targetTrackId: String?, targetLabel: String?) {
        val player = getPlayer() ?: return
        try {
            val (group, trackIndex) = findTextTrack(targetTrackId, targetLabel) ?: return
            onSetTrackGroupOverride(group, TRACK_TYPE_TEXT, trackIndex)
            val trackFormat = group.getTrackFormat(trackIndex)
            val trackLabel = trackFormat.label ?: trackFormat.language ?: ""
            snackString("Subtitle loaded: $trackLabel", activity)
        } catch (e: Exception) {
            Logger.log("Failed to select subtitle track: ${e.message}")
        }
    }

    fun onSetTrackGroupOverride(
        trackGroup: Tracks.Group,
        type: @C.TrackType Int,
        index: Int = 0
    ) {
        val player = getPlayer() ?: return
        val format = trackGroup.getTrackFormat(index)
        val isDisabled = format.language == "none"
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(TRACK_TYPE_TEXT, isDisabled)
            .setOverrideForType(TrackSelectionOverride(trackGroup.mediaTrackGroup, index))
            .build()

        if (type == TRACK_TYPE_TEXT) {
            styler.setupSubFormatting(playerView)
            styler.applySubtitleStyles(customSubtitleView)
            playerView.subtitleView?.visibility = if (isDisabled) View.GONE else View.VISIBLE
        }
        playerView.subtitleView?.alpha = when (isDisabled) {
            false -> PrefManager.getVal(PrefName.SubAlpha)
            true -> 0f
        }
    }

    fun checkTracksForPendingSubtitles(tracks: Tracks) {
        // Tracks change whenever a new text track shows up (a DASH manifest can
        // carry its own), and re-selecting one here would silently re-enable the
        // text renderer that the user turned off.
        val disabled = getPlayer()?.trackSelectionParameters
            ?.disabledTrackTypes?.contains(TRACK_TYPE_TEXT) == true
        if (disabled) return

        val targetTrackId = manager.pendingTrackId
        val userLabel = manager.pendingSubtitleLabel
        val pendingLabel = userLabel ?: manager.initialSubtitleLabel

        if (targetTrackId == null && pendingLabel == null) return

        val textTracks = tracks.textTracks()
        // ID match first, so period 0 embedded tracks never shadow external tracks
        val match = targetTrackId?.let { want ->
            textTracks.firstOrNull { (g, i) -> g.getTrackFormat(i).baseId() == want }
        } ?: pendingLabel?.let { l ->
            textTracks.firstOrNull { (g, i) ->
                val f = g.getTrackFormat(i)
                f.label.equals(l, ignoreCase = true) || f.language.equals(l, ignoreCase = true) ||
                    (l.equals("English", ignoreCase = true) && (f.language.equals("en", true) || f.language.equals("eng", true) || f.label?.contains("English", true) == true))
            }
        }

        if (match != null) {
            val (group, trackIndex) = match
            manager.loadLocalFonts()
            manager.pendingTrackId = null
            manager.pendingSubtitleLabel = null
            manager.initialSubtitleLabel = null
            onSetTrackGroupOverride(group, TRACK_TYPE_TEXT, trackIndex)
            val trackFormat = group.getTrackFormat(trackIndex)
            val trackLabel = trackFormat.label ?: trackFormat.language ?: ""
            if (userLabel != null) {
                if (targetTrackId?.startsWith("shifted_sub_") == true) {
                    val effectiveDelay = manager.subtitleDelayMs - manager.audioDelayMs
                    snackString("Sync applied: ${effectiveDelay}ms", activity)
                } else {
                    snackString("Subtitle loaded: $trackLabel", activity)
                }
            }
        }
    }
}
