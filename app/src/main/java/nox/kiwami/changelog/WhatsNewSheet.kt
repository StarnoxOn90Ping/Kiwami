package nox.kiwami.changelog

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.buildMarkwon
import nox.kiwami.databinding.BottomSheetWhatsNewBinding

class WhatsNewSheet : BottomSheetDialogFragment() {
    private var _binding: BottomSheetWhatsNewBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetWhatsNewBinding.inflate(inflater, container, false)
        dialog?.window?.statusBarColor = Color.TRANSPARENT
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val version = requireArguments().getString(ARG_VERSION).orEmpty()
        val summary = requireArguments().getString(ARG_SUMMARY).orEmpty()

        binding.whatsNewLabel.text = getString(R.string.whats_new_updated, version)
        try {
            buildMarkwon(requireContext(), false).setMarkdown(binding.whatsNewSummary, summary)
        } catch (e: IllegalArgumentException) {
            binding.whatsNewSummary.text = summary
        }
        binding.whatsNewSummary.textSize = 13f

        binding.whatsNewGotIt.setOnClickListener { dismiss() }
        binding.whatsNewSeeFull.setOnClickListener {
            dismiss()
            startActivity(
                Intent(requireContext(), ChangelogActivity::class.java)
                    .putExtra(ChangelogActivity.EXTRA_EXPAND, version)
            )
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_VERSION = "version"
        private const val ARG_SUMMARY = "summary"

        fun newInstance(version: String, summary: String) = WhatsNewSheet().apply {
            arguments = bundleOf(ARG_VERSION to version, ARG_SUMMARY to summary)
        }
    }
}
