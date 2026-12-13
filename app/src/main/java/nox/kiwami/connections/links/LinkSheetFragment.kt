package nox.kiwami.connections.links

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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

    companion object {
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
        binding.linkConnect.setOnClickListener {
            MalAuth.startLogin(requireContext())
            dismiss()
        }
        binding.linkConfirm.setOnClickListener { act { LinkActions.confirm(anilistId) } }
        binding.linkRecheck.setOnClickListener { recheck() }
        binding.linkChange.setOnClickListener {
            LinkPickerFragment.newInstance(anilistId, isAnime, title, cover)
                .show(parentFragmentManager, "link_picker")
        }
        binding.linkSkip.setOnClickListener { act { LinkActions.skip(anilistId, isAnime, title) } }
        binding.linkUnlink.setOnClickListener { act { LinkActions.unlink(anilistId) } }
        binding.linkRetry.setOnClickListener { act { LinkActions.retrySync(anilistId) } }
    }

    private fun recheck() {
        binding.linkRecheck.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val failure = withContext(Dispatchers.IO) {
                try {
                    LinkActions.recheck(anilistId)
                } catch (e: Exception) {
                    Logger.log(e)
                    CheckFailure.Service
                }
            }
            _binding?.linkRecheck?.isEnabled = true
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
        b.linkSheetLight.render(state)

        val canSync = link?.remoteId != null &&
            (link.state == LinkState.Matched || link.state == LinkState.Doubtful)
        val canOpen = link?.remoteId != null

        b.linkSheetStatus.setText(statusText(state))
        b.linkSheetExplain.setText(explainText(state))

        b.linkSheetEntry.isVisible = state.connected && canOpen
        val entryCover = link?.remoteCover?.takeIf { it.isNotBlank() }
        b.linkSheetEntryCover.isVisible = entryCover != null
        if (entryCover != null) b.linkSheetEntryCover.loadImage(entryCover)
        if (link?.remoteId != null) {
            b.linkSheetEntryTitle.text = link.remoteTitle ?: "#${link.remoteId}"
            b.linkSheetEntryMeta.text = metaText(link)
        }

        b.linkSheetSync.isVisible = state.connected
        b.linkSheetSync.text = syncText(state)

        b.linkSheetSyncSwitch.isVisible = state.connected && canSync
        b.linkSheetSyncSwitch.setOnCheckedChangeListener(null)
        b.linkSheetSyncSwitch.isChecked = link?.syncEnabled == true
        b.linkSheetSyncSwitch.setOnCheckedChangeListener { _, checked ->
            act { LinkActions.setSync(anilistId, checked) }
        }

        b.linkConnect.isVisible = !state.connected
        b.linkConfirm.isVisible = state.connected && link?.state == LinkState.Doubtful &&
            link.remoteId != null
        b.linkRecheck.isVisible = state.connected && (link == null ||
            (!link.confirmed && link.state != LinkState.Skipped))
        b.linkChange.isVisible = state.connected
        b.linkOpen.isVisible = state.connected && canOpen
        b.linkSkip.isVisible = state.connected && link != null &&
            link.state != LinkState.Skipped && link.state != LinkState.Matched
        b.linkUnlink.isVisible = state.connected && link != null
        b.linkUnlink.setText(
            if (link?.state == LinkState.Skipped) R.string.link_action_unskip
            else R.string.link_action_unlink
        )
        b.linkRetry.isVisible = state.connected && state.job?.status == SyncStatus.Failed

        b.linkOpen.setOnClickListener {
            val remoteId = link?.remoteId ?: return@setOnClickListener
            TrackerLinks.pageUrl(MalTracker.id, remoteId, link?.isAnime ?: isAnime)
                ?.let { openLinkInBrowser(it) }
        }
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
