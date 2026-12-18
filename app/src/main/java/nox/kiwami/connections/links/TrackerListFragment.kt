package nox.kiwami.connections.links

import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.databinding.BottomSheetTrackerListBinding
import nox.kiwami.databinding.ItemTrackerRowBinding
import nox.kiwami.loadImage
import nox.kiwami.media.MediaDetailsViewModel
import nox.kiwami.media.SheetMotion
import nox.kiwami.navBarHeight
import nox.kiwami.util.Logger

class TrackerListFragment : BottomSheetDialogFragment() {
    private var _binding: BottomSheetTrackerListBinding? = null
    private val binding get() = _binding!!
    private val model: MediaDetailsViewModel by activityViewModels()

    private var anilistId = 0
    private var isAnime = true
    private var title = ""
    private var cover = ""

    private var snapshot: LinkSnapshot? = null
    private var snapshotKey: String? = null
    private var loading = false

    companion object {
        private const val GREEN = 0xFF5FD068.toInt()
        private const val AMBER = 0xFFF2C14E.toInt()
        private const val RED = 0xFFFF6B6B.toInt()
        private const val GREY = 0xFF9E9E9E.toInt()
        private const val ANILIST_BRAND = 0xFF152232.toInt()
        private const val MAL_BRAND = 0xFF2E51A2.toInt()

        fun newInstance(anilistId: Int, isAnime: Boolean, title: String, cover: String) =
            TrackerListFragment().apply {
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
        _binding = BottomSheetTrackerListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.container.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin += navBarHeight
        }
        setUpRow(binding.anilist, R.string.image_source_anilist, R.drawable.ic_anilist, ANILIST_BRAND)
        setUpRow(binding.mal, R.string.link_sheet_title, R.drawable.ic_mal, MAL_BRAND)
        binding.anilist.root.setOnClickListener {
            AnilistSheetFragment().show(parentFragmentManager, "anilist_sheet")
        }
        binding.mal.root.setOnClickListener {
            LinkSheetFragment.newInstance(anilistId, isAnime, title, cover)
                .show(parentFragmentManager, "link_sheet")
        }
        binding.help.setOnClickListener {
            LinkHelpFragment().show(parentFragmentManager, "link_help")
        }
        model.getMedia().observe(viewLifecycleOwner) { renderAnilist() }
        val holder = LinkStateHolder(anilistId)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                holder.refresh()
                holder.state.collect { renderMal(it) }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun setUpRow(row: ItemTrackerRowBinding, name: Int, logo: Int, brand: Int) {
        row.name.setText(name)
        row.logo.setImageResource(logo)
        row.logo.background = GradientDrawable().apply {
            cornerRadius = 13f * resources.displayMetrics.density
            setColor(brand)
        }
    }

    private fun renderAnilist() {
        val row = _binding?.anilist ?: return
        val media = model.getMedia().value
        if (!TrackerAccounts.anilistConnected) {
            row.subtitle.setText(R.string.link_status_disconnected)
            chip(row, R.string.link_chip_disconnected, GREY)
            note(row, getString(R.string.tracker_note_connect_anilist))
            return
        }
        row.subtitle.text = matchText(getString(R.string.link_status_matched), 100)
        if (media == null) {
            chip(row, R.string.tracker_chip_loading, GREY)
            skeleton(row)
            return
        }
        val entry = media.toLinkSnapshot()
        if (entry.inList) chip(row, R.string.link_chip_synced, GREEN)
        else chip(row, R.string.link_snap_not_in_list, GREY)
        entry(row, title, cover, entry, media.anime != null)
    }

    private fun renderMal(state: LinkUiState) {
        val row = _binding?.mal ?: return
        val link = state.link
        row.subtitle.text = when {
            !state.connected -> getString(R.string.link_status_disconnected)
            link == null -> getString(R.string.link_status_unchecked)
            link.state == LinkState.Skipped -> getString(R.string.link_status_skipped)
            link.state == LinkState.Mismatch -> getString(R.string.link_status_mismatch)
            link.source == LinkSource.Manual ->
                "${getString(R.string.link_status_matched)} • ${getString(R.string.link_meta_manual)}"

            link.state == LinkState.Doubtful ->
                matchText(getString(R.string.link_status_doubtful), link.confidence)

            else -> matchText(getString(R.string.link_status_matched), link.confidence)
        }
        val (label, tint) = when {
            !state.connected -> R.string.link_chip_disconnected to GREY
            link == null && state.failure != null -> R.string.link_chip_unreachable to GREY
            link == null -> R.string.link_chip_unchecked to GREY
            link.state == LinkState.Skipped -> R.string.link_chip_skipped to GREY
            link.state == LinkState.Mismatch || link.remoteId == null -> R.string.link_chip_no_match to RED
            link.state == LinkState.Doubtful -> R.string.link_chip_doubtful to AMBER
            state.badge == SyncBadge.Failed -> R.string.link_chip_failed to RED
            state.badge != SyncBadge.None -> R.string.link_chip_pending to AMBER
            !state.syncEnabled || !link.syncEnabled -> R.string.link_chip_sync_off to GREY
            else -> R.string.link_chip_synced to GREEN
        }
        chip(row, label, tint)

        val remoteId = link?.remoteId
        val linked = state.connected && remoteId != null &&
            (link.state == LinkState.Matched || link.state == LinkState.Doubtful)
        if (!linked) {
            snapshotKey = null
            note(
                row,
                getString(
                    when {
                        !state.connected -> R.string.link_explain_disconnected
                        link == null -> state.failure?.message ?: R.string.link_explain_unchecked
                        link.state == LinkState.Skipped -> R.string.link_explain_skipped
                        else -> R.string.link_explain_mismatch
                    }
                )
            )
            return
        }
        val anime = link?.isAnime ?: isAnime
        val remoteTitle = link?.remoteTitle ?: title
        val remoteCover = link?.remoteCover?.takeIf { it.isNotBlank() } ?: cover
        val key = "$remoteId:${state.badge}"
        if (key == snapshotKey) {
            if (!loading) entry(row, remoteTitle, remoteCover, snapshot, anime)
            return
        }
        snapshotKey = key
        snapshot = null
        loading = true
        skeleton(row)
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    remoteId?.let { LinkSnapshotLoader.load(it, anime) }
                } catch (e: Exception) {
                    Logger.log(e)
                    null
                }
            }
            if (key != snapshotKey) return@launch
            loading = false
            snapshot = loaded
            _binding?.let { entry(it.mal, remoteTitle, remoteCover, loaded, anime) }
        }
    }

    private fun skeleton(row: ItemTrackerRowBinding) {
        row.entry.isVisible = false
        row.note.isVisible = false
        row.skeleton.isVisible = true
    }

    private fun entry(
        row: ItemTrackerRowBinding,
        name: String,
        image: String,
        data: LinkSnapshot?,
        anime: Boolean
    ) {
        if (!row.entry.isVisible) {
            row.entry.alpha = 0f
            row.entry.animate().alpha(1f).setDuration(260).start()
        }
        row.skeleton.isVisible = false
        row.entry.isVisible = true
        row.note.isVisible = false
        row.title.text = name
        if (image.isNotBlank()) row.cover.loadImage(image)
        row.listStatus.isVisible = data != null
        row.bar.isVisible = data != null && data.total > 0
        row.progress.isVisible = data != null
        if (data == null) return
        row.listStatus.setText(data.statusRes(anime))
        row.bar.max = data.total.coerceAtLeast(1)
        row.bar.progress = data.progress
        val total = if (data.total > 0) data.total.toString() else "?"
        row.progress.text = getString(
            if (anime) R.string.tracker_episode_of else R.string.tracker_chapter_of,
            data.progress,
            total
        )
    }

    private fun note(row: ItemTrackerRowBinding, text: String) {
        row.skeleton.isVisible = false
        row.entry.isVisible = false
        row.note.isVisible = true
        row.note.text = text
    }

    private fun chip(row: ItemTrackerRowBinding, label: Int, tint: Int) {
        row.chip.text = getString(R.string.tracker_chip, getString(label))
        row.chip.setTextColor(tint)
    }

    private fun matchText(status: String, percent: Int) =
        getString(R.string.tracker_match, status, percent)
}
