package nox.kiwami.settings.profile

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import kotlinx.coroutines.launch
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.databinding.BottomSheetProfileImagesBinding
import nox.kiwami.snackString

class ProfileImageSheet : BottomSheetDialogFragment() {
    interface Listener {
        fun onProfileImagesChanged()
    }

    private var _binding: BottomSheetProfileImagesBinding? = null
    private val binding get() = _binding!!
    private var pendingKind: LocalProfileImages.Kind? = null

    private val picker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            val kind = pendingKind
            pendingKind = null
            if (uri == null || kind == null) return@registerForActivityResult
            viewLifecycleOwner.lifecycleScope.launch {
                val ok = LocalProfileImages.save(requireContext().applicationContext, kind, uri)
                if (ok) {
                    refresh()
                    notifyChanged()
                    snackString(R.string.profile_images_updated)
                } else {
                    snackString(R.string.profile_images_failed)
                }
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetProfileImagesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.profileSheetChoosePicture.setOnClickListener { pick(LocalProfileImages.Kind.AVATAR) }
        binding.profileSheetChooseBanner.setOnClickListener { pick(LocalProfileImages.Kind.BANNER) }
        binding.profileSheetReset.setOnClickListener {
            LocalProfileImages.removeAll(requireContext())
            refresh()
            notifyChanged()
        }
        refresh()
    }

    private fun pick(kind: LocalProfileImages.Kind) {
        pendingKind = kind
        picker.launch("image/*")
    }

    private fun notifyChanged() {
        (activity as? Listener)?.onProfileImagesChanged()
    }

    private fun refresh() {
        val context = requireContext()
        val banner = LocalProfileImages.get(context, LocalProfileImages.Kind.BANNER)
        val avatar = LocalProfileImages.get(context, LocalProfileImages.Kind.AVATAR)
        if (banner != null) {
            Glide.with(this).load(banner).into(binding.profileSheetBanner)
        } else {
            binding.profileSheetBanner.setImageDrawable(null)
        }
        val source: Any = avatar ?: Anilist.avatar ?: R.drawable.kiwami_icon_round
        Glide.with(this).load(source).circleCrop().into(binding.profileSheetAvatar)
        binding.profileSheetReset.visibility =
            if (LocalProfileImages.hasAny(context)) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
