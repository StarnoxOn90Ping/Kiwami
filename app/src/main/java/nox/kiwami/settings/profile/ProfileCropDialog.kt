package nox.kiwami.settings.profile

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.databinding.DialogProfileCropBinding
import nox.kiwami.navBarHeight
import nox.kiwami.settings.SettingsCardStyle
import nox.kiwami.snackString
import nox.kiwami.statusBarHeight

class ProfileCropDialog : DialogFragment() {
    private var _binding: DialogProfileCropBinding? = null
    private val binding get() = _binding!!

    private val kind: LocalProfileImages.Kind
        get() = LocalProfileImages.Kind.valueOf(requireArguments().getString(ARG_KIND)!!)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogProfileCropBinding.inflate(
            inflater.cloneInContext(requireActivity()), container, false
        )
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val kind = kind
        val host = requireActivity().findViewById<View>(android.R.id.content)
        val primary = MaterialColors.getColor(host, androidx.appcompat.R.attr.colorPrimary)
        binding.cropTopBar.updatePadding(top = statusBarHeight + SettingsCardStyle.dp(view, 8))
        binding.cropBottomBar.updatePadding(bottom = navBarHeight + SettingsCardStyle.dp(view, 20))
        binding.cropSave.background = GradientDrawable().apply {
            setColor(primary)
            cornerRadius = SettingsCardStyle.dp(view, 26).toFloat()
        }
        binding.cropSave.setTextColor(MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnPrimary))
        binding.cropTitle.setText(
            if (kind.square) R.string.profile_crop_title_picture else R.string.profile_crop_title_banner
        )
        binding.cropSave.isEnabled = false
        binding.cropSave.alpha = 0.5f
        binding.cropCancel.setOnClickListener { dismiss() }
        binding.cropSave.setOnClickListener { save(kind) }

        val uri = Uri.parse(requireArguments().getString(ARG_URI))
        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = LocalProfileImages.load(requireContext().applicationContext, uri, kind.maxEdge)
            if (bitmap == null) {
                snackString(R.string.profile_images_failed)
                dismiss()
                return@launch
            }
            binding.cropProgress.isVisible = false
            binding.cropView.setImage(
                bitmap,
                if (kind.square) 1f else LocalProfileImages.BANNER_ASPECT,
                kind.square
            )
            binding.cropSave.isEnabled = true
            binding.cropSave.alpha = 1f
        }
    }

    private fun save(kind: LocalProfileImages.Kind) {
        val cropped = binding.cropView.crop() ?: return
        binding.cropSave.isEnabled = false
        binding.cropSave.alpha = 0.5f
        binding.cropProgress.isVisible = true
        val appContext = requireContext().applicationContext
        val fragmentManager = parentFragmentManager
        val host = activity
        lifecycleScope.launch {
            val ok = LocalProfileImages.saveBitmap(appContext, kind, cropped)
            if (ok) {
                fragmentManager.setFragmentResult(RESULT_KEY, Bundle())
                (host as? ProfileImageSheet.Listener)?.onProfileImagesChanged()
                snackString(R.string.profile_images_updated)
            } else {
                snackString(R.string.profile_images_failed)
            }
            dismissAllowingStateLoss()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val RESULT_KEY = "profile_images_changed"
        private const val ARG_KIND = "kind"
        private const val ARG_URI = "uri"

        fun show(manager: FragmentManager, kind: LocalProfileImages.Kind, uri: Uri) {
            ProfileCropDialog().apply {
                arguments = Bundle().apply {
                    putString(ARG_KIND, kind.name)
                    putString(ARG_URI, uri.toString())
                }
            }.show(manager, "profile_crop")
        }
    }
}
