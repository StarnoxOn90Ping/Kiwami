package nox.kiwami.connections.links

import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.sync.SyncStatus
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.databinding.BottomSheetLinkBinding
import nox.kiwami.media.SheetMotion
import nox.kiwami.navBarHeight
import nox.kiwami.openLinkInBrowser
import nox.kiwami.loadImage
import nox.kiwami.snackString
import nox.kiwami.util.Logger

class LinkSheetFragment : BottomSheetDialogFragment() {
    private var anilistId = 0
    private var isAnime = true
    private var title = ""
    private var cover = ""

    private var _binding: BottomSheetLinkBinding? = null
    private val binding get() = _binding!!

    private lateinit var holder: LinkStateHolder
    private var snapshotKey: String? = null
    private var snapshot: LinkSnapshot? = null
    private var snapshotRemoteId: Int? = null
    private var snapshotLoading = false
    private var primary = PrimaryAction.None

    private enum class PrimaryAction { None, Connect, Confirm, RetrySync, SyncNow, Recheck }

    companion object {
        private const val GREEN = 0xFF5FD068.toInt()
        private const val AMBER = 0xFFF2C14E.toInt()
        private const val RED = 0xFFFF6B6B.toInt()
        private const val GREY = 0xFF9E9E9E.toInt()
        private const val SLATE = 0xFF78909C.toInt()

        fun newInstance(anilistId: Int, isAnime: Boolean, title: String, cover: String = "") =
            LinkSheetFragment().apply {
                arguments = Bundle().apply {
                    putInt("anilistId", anilistId)
                    putBoolean("isAnime", isAnime)
                    putString("title", title)
                    putString("cover", cover)
                }
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            anilistId = it.getInt("anilistId")
            isAnime = it.getBoolean("isAnime", true)
            title = it.getString("title").orEmpty()
            cover = it.getString("cover").orEmpty()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        SheetMotion.expand(dialog)
        return dialog
    }

    override fun onStart() {
        super.onStart()
        SheetMotion.style(dialog)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetLinkBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.linkContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin += navBarHeight
        }
        holder = LinkStateHolder(anilistId)
        bindActions()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                holder.refresh()
                holder.state.collect { render(it) }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun bindActions() {
        binding.linkPrimary.setOnClickListener { runPrimary() }
        binding.linkChange.setOnClickListener {
            LinkPickerFragment.newInstance(anilistId, isAnime, title, cover)
                .show(parentFragmentManager, "link_picker")
        }
        binding.linkSkip.setOnClickListener { act { LinkActions.skip(anilistId, isAnime, title) } }
        binding.linkUnlink.setOnClickListener { act { LinkActions.unlink(anilistId) } }
    }

    private fun runPrimary() {
        when (primary) {
            PrimaryAction.Connect -> {
                MalAuth.startLogin(requireContext())
                dismiss()
            }

            PrimaryAction.Confirm -> act { LinkActions.confirm(anilistId) }
            PrimaryAction.RetrySync -> act { LinkActions.retrySync(anilistId) }
            PrimaryAction.SyncNow -> act { LinkActions.syncNow() }
            PrimaryAction.Recheck -> recheck()
            PrimaryAction.None -> Unit
        }
    }

    private fun recheck() {
        binding.linkPrimary.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val failure = withContext(Dispatchers.IO) {
                try {
                    LinkActions.recheck(anilistId)
                } catch (e: Exception) {
                    Logger.log(e)
                    CheckFailure.Service
                }
            }
            _binding?.linkPrimary?.isEnabled = true
            failure?.let { snackString(getString(it.message)) }
        }
    }

    private fun act(block: suspend () -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    block()
                } catch (e: Exception) {
                    Logger.log(e)
                }
            }
        }
    }

    private fun render(state: LinkUiState) {
        val link = state.link
        val b = binding

        val canSync = link?.remoteId != null &&
            (link.state == LinkState.Matched || link.state == LinkState.Doubtful)
        val canOpen = link?.remoteId != null

        b.linkSheetStatus.setText(statusText(state))
        b.linkSheetExplain.setText(explainText(state))
        renderChip(state)

        b.linkSheetEntry.isVisible = state.connected && canOpen
        val entryCover = link?.remoteCover?.takeIf { it.isNotBlank() }
        b.linkSheetEntryCover.isVisible = entryCover != null
        if (entryCover != null) b.linkSheetEntryCover.loadImage(entryCover)
        if (link?.remoteId != null) {
            b.linkSheetEntryTitle.text = link.remoteTitle ?: "#${link.remoteId}"
            b.linkSheetEntryMeta.text = metaText(link)
        }

        b.linkSheetSnapshot.isVisible = state.connected && canOpen
        b.linkSheetSync.text = syncText(state)
        b.linkSheetSyncSwitch.isVisible = state.connected && canSync
        b.linkSheetSyncSwitch.setOnCheckedChangeListener(null)
        b.linkSheetSyncSwitch.isChecked = link?.syncEnabled == true
        b.linkSheetSyncSwitch.setOnCheckedChangeListener { _, checked ->
            act { LinkActions.setSync(anilistId, checked) }
        }
        loadSnapshot(state)

        renderPrimary(state)
        b.linkSecondaryRow.isVisible = state.connected
        b.linkChange.isVisible = state.connected
        b.linkOpen.isVisible = state.connected && canOpen
        b.linkSkip.isVisible = state.connected && link != null &&
            link.state != LinkState.Skipped && link.state != LinkState.Matched
        b.linkUnlink.isVisible = state.connected && link != null
        b.linkUnlink.setText(
            if (link?.state == LinkState.Skipped) R.string.link_action_unskip
            else R.string.link_action_unlink
        )

        b.linkOpen.setOnClickListener {
            val remoteId = link?.remoteId ?: return@setOnClickListener
            TrackerLinks.pageUrl(MalTracker.id, remoteId, link?.isAnime ?: isAnime)
                ?.let { openLinkInBrowser(it) }
        }
    }

    private fun renderPrimary(state: LinkUiState) {
        val link = state.link
        primary = when {
            !state.connected -> PrimaryAction.Connect
            link?.state == LinkState.Doubtful && link.remoteId != null -> PrimaryAction.Confirm
            state.job?.status == SyncStatus.Failed -> PrimaryAction.RetrySync
            state.job != null && state.syncEnabled -> PrimaryAction.SyncNow
            link == null || (!link.confirmed && link.state != LinkState.Skipped) -> PrimaryAction.Recheck
            else -> PrimaryAction.None
        }
        val label = when (primary) {
            PrimaryAction.Connect -> R.string.link_action_connect
            PrimaryAction.Confirm -> R.string.link_action_confirm
            PrimaryAction.RetrySync -> R.string.link_action_retry
            PrimaryAction.SyncNow -> R.string.link_action_sync_now
            PrimaryAction.Recheck -> R.string.link_action_recheck
            PrimaryAction.None -> null
        }
        binding.linkPrimary.isVisible = label != null
        label?.let { binding.linkPrimary.setText(it) }
    }

    private fun renderChip(state: LinkUiState) {
        val link = state.link
        val (label, tint) = when {
            !state.connected -> R.string.link_chip_disconnected to GREY
            link == null && state.failure != null -> R.string.link_chip_unreachable to SLATE
            link == null -> R.string.link_chip_unchecked to GREY
            link.state == LinkState.Skipped -> R.string.link_chip_skipped to GREY
            link.state == LinkState.Mismatch || link.remoteId == null -> R.string.link_chip_no_match to RED
            link.state == LinkState.Doubtful -> R.string.link_chip_doubtful to AMBER
            state.badge == SyncBadge.Failed -> R.string.link_chip_failed to RED
            state.badge == SyncBadge.Waiting || state.badge == SyncBadge.Queued -> R.string.link_chip_pending to AMBER
            !state.syncEnabled || !link.syncEnabled -> R.string.link_chip_sync_off to GREY
            else -> R.string.link_chip_synced to GREEN
        }
        binding.linkSheetChip.setText(label)
        binding.linkSheetChip.setTextColor(tint)
        binding.linkSheetChip.background = GradientDrawable().apply {
            cornerRadius = 100f * resources.displayMetrics.density
            setColor(ColorUtils.setAlphaComponent(tint, 46))
        }
    }

    private fun loadSnapshot(state: LinkUiState) {
        val link = state.link
        val remoteId = link?.remoteId
        if (!state.connected || remoteId == null) {
            snapshotKey = null
            snapshotRemoteId = null
            snapshot = null
            return
        }
        val anime = link?.isAnime ?: isAnime
        val key = "$remoteId:${state.badge}"
        if (key == snapshotKey) {
            bindSnapshot(binding, anime)
            return
        }
        if (remoteId != snapshotRemoteId) snapshot = null
        snapshotKey = key
        snapshotRemoteId = remoteId
        snapshotLoading = true
        bindSnapshot(binding, anime)
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    LinkSnapshotLoader.load(remoteId, anime)
                } catch (e: Exception) {
                    Logger.log(e)
                    null
                }
            }
            if (key != snapshotKey) return@launch
            snapshotLoading = false
            if (loaded != null) snapshot = loaded
            _binding?.let { bindSnapshot(it, anime) }
        }
    }

    private fun bindSnapshot(b: BottomSheetLinkBinding, anime: Boolean) {
        val snap = snapshot
        val pending = snap == null && snapshotLoading
        b.linkSnapStatusSkeleton.isVisible = pending
        b.linkSnapProgressSkeleton.isVisible = pending
        b.linkSnapScoreSkeleton.isVisible = pending
        b.linkSnapStatus.isInvisible = pending
        b.linkSnapProgress.isInvisible = pending
        b.linkSnapScore.isInvisible = pending
        if (pending) return
        if (snap == null) {
            val unknown = getString(R.string.link_snap_unknown)
            b.linkSnapStatus.text = unknown
            b.linkSnapProgress.text = unknown
            b.linkSnapScore.text = unknown
            return
        }
        b.linkSnapStatus.text = getString(snap.statusRes(anime))
        val total = if (snap.total > 0) snap.total.toString() else "?"
        b.linkSnapProgress.text = getString(R.string.link_snap_progress_value, snap.progress, total)
        b.linkSnapScore.text =
            if (snap.score > 0) getString(R.string.link_snap_score_value, snap.score)
            else getString(R.string.link_snap_not_set)
    }

    private fun statusText(state: LinkUiState): Int = when {
        !state.connected -> R.string.link_status_disconnected
        state.link == null && state.failure != null -> R.string.link_status_failed
        state.link == null -> R.string.link_status_unchecked
        else -> when (state.link.state) {
            LinkState.Matched -> R.string.link_status_matched
            LinkState.Doubtful -> R.string.link_status_doubtful
            LinkState.Mismatch -> R.string.link_status_mismatch
            LinkState.Skipped -> R.string.link_status_skipped
        }
    }

    private fun explainText(state: LinkUiState): Int = when {
        !state.connected -> R.string.link_explain_disconnected
        state.link == null && state.failure != null -> state.failure.message
        state.link == null -> R.string.link_explain_unchecked
        else -> when (state.link.state) {
            LinkState.Matched -> R.string.link_explain_matched
            LinkState.Doubtful -> when {
                state.link.source == LinkSource.IdMal -> R.string.link_explain_doubtful_id
                state.link.syncEnabled -> R.string.link_explain_doubtful_synced
                else -> R.string.link_explain_doubtful_search
            }

            LinkState.Mismatch -> R.string.link_explain_mismatch
            LinkState.Skipped -> R.string.link_explain_skipped
        }
    }

    private fun metaText(link: TrackerLink): String = when (link.source) {
        LinkSource.IdMal -> getString(R.string.link_meta_id, link.confidence)
        LinkSource.Search -> getString(R.string.link_meta_search, link.confidence)
        LinkSource.Manual -> getString(R.string.link_meta_manual)
    }

    private fun syncText(state: LinkUiState): String {
        val job = state.job
        return when {
            job?.status == SyncStatus.Failed -> getString(
                R.string.link_sync_failed,
                job.lastError ?: getString(R.string.link_sync_failed_default)
            )

            job?.status == SyncStatus.Waiting -> getString(
                R.string.link_sync_waiting,
                job.lastError ?: getString(R.string.link_sync_waiting_default)
            )

            !state.syncEnabled -> getString(R.string.link_sync_off)
            job?.status == SyncStatus.Pending -> getString(R.string.link_sync_queued)
            else -> getString(R.string.link_sync_idle)
        }
    }
}
