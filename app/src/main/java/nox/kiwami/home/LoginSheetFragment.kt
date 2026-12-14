package nox.kiwami.home

import androidx.core.view.isVisible
import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.databinding.BottomSheetLoginBinding
import nox.kiwami.media.SheetMotion
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.startMainActivity
import nox.kiwami.toast

class LoginSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetLoginBinding? = null
    private val binding get() = _binding!!

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        SheetMotion.expand(dialog)
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val activity = requireActivity()
        val showSkip = arguments?.getBoolean("showSkip", true) ?: true
        binding.loginSheetSkip.isVisible = showSkip
        binding.loginSheetSkipDesc.isVisible = showSkip
        binding.loginSheetAnilist.setOnClickListener {
            dismiss()
            Anilist.loginIntent(activity)
        }
        binding.loginSheetMal.setOnClickListener {
            if (MalAuth.startLogin(activity)) dismiss() else toast(R.string.mal_not_configured)
        }
        binding.loginSheetSkip.setOnClickListener {
            PrefManager.setVal(PrefName.GuestMode, true)
            dismiss()
            startMainActivity(activity)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(showSkip: Boolean = true) = LoginSheetFragment().apply {
            arguments = Bundle().apply { putBoolean("showSkip", showSkip) }
        }
    }
}
