package nox.kiwami.connections.links

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.databinding.BottomSheetLinkHelpBinding
import nox.kiwami.databinding.ItemLinkHelpStateBinding
import nox.kiwami.media.SheetMotion
import nox.kiwami.navBarHeight

class LinkHelpFragment : BottomSheetDialogFragment() {
    private var _binding: BottomSheetLinkHelpBinding? = null
    private val binding get() = _binding!!

    private data class Entry(
        val sample: LinkBarSample,
        val title: Int,
        val desc: Int,
        val action: Int,
        val tinted: Boolean,
        val titleAlpha: Float = 1f
    )

    private val entries = listOf(
        Entry(
            LinkBarSample.InSync,
            R.string.link_help_in_sync_title,
            R.string.link_help_in_sync_desc,
            R.string.link_help_in_sync_action,
            true
        ),
        Entry(
            LinkBarSample.Queued,
            R.string.link_help_queued_title,
            R.string.link_help_queued_desc,
            R.string.link_help_queued_action,
            true
        ),
        Entry(
            LinkBarSample.Doubtful,
            R.string.link_help_doubtful_title,
            R.string.link_help_doubtful_desc,
            R.string.link_help_doubtful_action,
            true
        ),
        Entry(
            LinkBarSample.Failed,
            R.string.link_help_failed_title,
            R.string.link_help_failed_desc,
            R.string.link_help_failed_action,
            true
        ),
        Entry(
            LinkBarSample.NotLinked,
            R.string.link_help_not_linked_title,
            R.string.link_help_not_linked_desc,
            R.string.link_help_not_linked_action,
            false,
            0.7f
        ),
        Entry(
            LinkBarSample.SyncOff,
            R.string.link_help_sync_off_title,
            R.string.link_help_sync_off_desc,
            R.string.link_help_sync_off_action,
            false,
            0.5f
        )
    )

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
        _binding = BottomSheetLinkHelpBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.container.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin += navBarHeight
        }
        entries.forEachIndexed { index, entry ->
            val row = ItemLinkHelpStateBinding.inflate(layoutInflater, binding.states, false)
            row.divider.isVisible = index > 0
            row.sample.showSample(entry.sample)
            row.title.setText(entry.title)
            if (entry.tinted) {
                row.title.setTextColor(LinkBarView.tintOf(entry.sample))
            } else {
                row.title.alpha = entry.titleAlpha
            }
            row.desc.setText(entry.desc)
            row.action.setText(entry.action)
            binding.states.addView(row.root)
        }
        binding.close.setOnClickListener { dismiss() }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
