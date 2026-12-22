package nox.kiwami.settings.profile

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.launch
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.databinding.BottomSheetProfileImagesBinding
import nox.kiwami.snackString
import nox.kiwami.settings.SettingsCardStyle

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
        _binding = BottomSheetProfileImagesBinding.inflate(
            inflater.cloneInContext(requireActivity()), container, false
        )
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        (view.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)
        style()
        val pickAvatar = View.OnClickListener { pick(LocalProfileImages.Kind.AVATAR) }
        val pickBanner = View.OnClickListener { pick(LocalProfileImages.Kind.BANNER) }
        binding.profileSheetChoosePicture.setOnClickListener(pickAvatar)
        binding.profileSheetAvatarButton.setOnClickListener(pickAvatar)
        binding.profileSheetChooseBanner.setOnClickListener(pickBanner)
        binding.profileSheetBannerButton.setOnClickListener(pickBanner)
        binding.profileSheetReset.setOnClickListener {
            LocalProfileImages.removeAll(requireContext())
            refresh()
            notifyChanged()
        }
        binding.profileSheetDone.setOnClickListener { dismiss() }
        refresh()
    }

    override fun onStart() {
        super.onStart()
        val sheet = dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?: return
        BottomSheetBehavior.from(sheet).apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    private fun color(attr: Int): Int =
        MaterialColors.getColor(requireActivity().findViewById<View>(android.R.id.content), attr)

    private fun style() {
        val view = binding.root
        val background = color(android.R.attr.colorBackground)
        val onSurface = color(com.google.android.material.R.attr.colorOnSurface)
        val primary = color(androidx.appcompat.R.attr.colorPrimary)
        val sheet = ColorUtils.blendARGB(background, onSurface, 0.04f)
        val surface = ColorUtils.blendARGB(background, onSurface, 0.08f)
        val border = ColorUtils.setAlphaComponent(onSurface, 36)
        val tile = ColorUtils.setAlphaComponent(primary, 46)
        val radius = SettingsCardStyle.dp(view, 28).toFloat()

        view.background = GradientDrawable().apply {
            setColor(sheet)
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            setStroke(SettingsCardStyle.dp(view, 1), border)
        }
        binding.profileSheetHandle.background = GradientDrawable().apply {
            setColor(border)
            cornerRadius = SettingsCardStyle.dp(view, 2).toFloat()
        }
        binding.profileSheetBannerButton.background = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(background, 184))
            cornerRadius = SettingsCardStyle.dp(view, 22).toFloat()
        }
        binding.profileSheetAvatarButton.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(sheet)
        }
        binding.profileSheetCard.background = GradientDrawable().apply {
            setColor(surface)
            cornerRadius = SettingsCardStyle.dp(view, 20).toFloat()
            setStroke(SettingsCardStyle.dp(view, 1), border)
        }
        listOf(
            binding.profileSheetChoosePictureIcon,
            binding.profileSheetChooseBannerIcon,
            binding.profileSheetResetIcon
        ).forEach {
            it.background = GradientDrawable().apply {
                setColor(tile)
                cornerRadius = SettingsCardStyle.dp(view, 12).toFloat()
            }
        }
        binding.profileSheetNote.background = GradientDrawable().apply {
            setColor(tile)
            cornerRadius = SettingsCardStyle.dp(view, 16).toFloat()
        }
        binding.profileSheetDone.background = GradientDrawable().apply {
            setColor(primary)
            cornerRadius = SettingsCardStyle.dp(view, 26).toFloat()
        }
    }

    private fun defaultBanner(): GradientDrawable {
        val background = color(android.R.attr.colorBackground)
        val primary = color(androidx.appcompat.R.attr.colorPrimary)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ColorUtils.blendARGB(background, primary, 0.7f),
                ColorUtils.blendARGB(background, primary, 0.22f)
            )
        )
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
            Glide.with(this).clear(binding.profileSheetBanner)
            binding.profileSheetBanner.setImageDrawable(defaultBanner())
        }
        val source: Any = avatar ?: Anilist.avatar ?: R.drawable.kiwami_icon_round
        Glide.with(this).load(source).circleCrop().into(binding.profileSheetAvatar)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
