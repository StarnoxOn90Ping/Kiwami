package nox.kiwami.connections.links

import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import androidx.core.graphics.ColorUtils
import nox.kiwami.loadImage
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.activityViewModels
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.databinding.BottomSheetAnilistTrackerBinding
import nox.kiwami.media.Media
import nox.kiwami.media.MediaDetailsViewModel
import nox.kiwami.media.MediaListDialogFragment
import nox.kiwami.media.SheetMotion
import nox.kiwami.navBarHeight
import nox.kiwami.openLinkInBrowser

class AnilistSheetFragment : BottomSheetDialogFragment() {
    private var _binding: BottomSheetAnilistTrackerBinding? = null
    private val binding get() = _binding!!
    private val model: MediaDetailsViewModel by activityViewModels()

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
        _binding = BottomSheetAnilistTrackerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.container.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin += navBarHeight
        }
        model.getMedia().observe(viewLifecycleOwner) { media -> media?.let { render(it) } }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun render(media: Media) {
        val connected = TrackerAccounts.anilistConnected
        val anime = media.anime != null
        val snapshot = media.toLinkSnapshot()
        binding.title.text = media.userPreferredName
        binding.status.setText(
            if (connected) R.string.link_status_matched else R.string.link_status_disconnected
        )
        binding.snapshot.isVisible = connected
        binding.explain.setText(
            if (connected) R.string.anilist_sheet_linked else R.string.tracker_note_connect_anilist
        )
        media.cover?.let { binding.cover.loadImage(it) }
        val (label, tint) = when {
            !connected -> R.string.link_chip_disconnected to 0xFF9E9E9E.toInt()
            snapshot.inList -> R.string.link_chip_synced to 0xFF5BCB67.toInt()
            else -> R.string.link_snap_not_in_list to 0xFF9E9E9E.toInt()
        }
        binding.chip.setText(label)
        binding.chip.setTextColor(tint)
        binding.chip.background = GradientDrawable().apply {
            cornerRadius = 100f * resources.displayMetrics.density
            setColor(ColorUtils.setAlphaComponent(tint, 46))
        }
        binding.listStatus.setText(snapshot.statusRes(anime))
        val total = if (snapshot.total > 0) snapshot.total.toString() else "?"
        binding.progress.text = getString(R.string.link_snap_progress_value, snapshot.progress, total)
        binding.score.text =
            if (snapshot.score > 0) getString(R.string.link_snap_score_value, snapshot.score)
            else getString(R.string.link_snap_not_set)
        binding.primary.setText(
            when {
                !connected -> R.string.link_action_connect_anilist
                snapshot.inList -> R.string.link_action_edit
                else -> R.string.add_list
            }
        )
        binding.primary.setOnClickListener {
            if (connected) {
                MediaListDialogFragment().show(parentFragmentManager, "dialog")
            } else {
                Anilist.loginIntent(requireContext())
                dismiss()
            }
        }
        binding.open.setOnClickListener {
            val type = if (anime) "anime" else "manga"
            openLinkInBrowser("https://anilist.co/$type/${media.id}")
        }
    }
}
