package nox.kiwami.settings

import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.home.LoginSheetFragment
import nox.kiwami.toast
import nox.kiwami.blurImage
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope
import android.widget.ImageView
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.databinding.BottomSheetSettingsBinding
import nox.kiwami.getThemeColor
import nox.kiwami.incognitoNotification
import nox.kiwami.loadImage
import nox.kiwami.profile.ProfileActivity
import nox.kiwami.profile.activity.FeedActivity
import nox.kiwami.profile.notification.NotificationActivity
import nox.kiwami.setSafeOnClickListener
import nox.kiwami.settings.profile.LocalProfileImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.startMainActivity
import nox.kiwami.util.customAlertDialog
import eu.kanade.tachiyomi.util.system.getSerializableCompat

class SettingsDialogFragment : BottomSheetDialogFragment() {
    private var _binding: BottomSheetSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var pageType: PageType
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pageType = arguments?.getSerializableCompat("pageType") as? PageType ?: PageType.HOME
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val window = dialog?.window
        window?.statusBarColor = Color.CYAN
        window?.navigationBarColor =
            requireContext().getThemeColor(com.google.android.material.R.attr.colorSurface)
        bindHeader()
        if (pageType == PageType.HOME) {
            val home = parentFragmentManager.fragments.filterIsInstance<nox.kiwami.home.HomeFragment>()
                .firstOrNull { it.isResumed }?.header
            if (home?.social == true) {
                val parent = binding.settingsSettings.parent as android.widget.LinearLayout
                parent.addView(androidx.compose.ui.platform.ComposeView(requireContext()).apply {
                    setViewCompositionStrategy(androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                    setContent { nox.kiwami.ui.theme.KiwamiTheme { nox.kiwami.home.StoryMenu(home) } }
                }, parent.indexOfChild(binding.settingsSettings), android.widget.LinearLayout.LayoutParams(-1, -2))
            }
        }

        binding.settingsIncognito.isChecked = PrefManager.getVal(PrefName.Incognito)
        binding.settingsIncognito.setOnCheckedChangeListener { _, isChecked ->
            if (isAdded) {
                PrefManager.setVal(PrefName.Incognito, isChecked)
                incognitoNotification(requireContext())
            }
        }

        binding.settingsExtensionSettings.setSafeOnClickListener {
            startActivity(Intent(activity, ExtensionsActivity::class.java))
            dismiss()
        }

        binding.settingsTrackers.setSafeOnClickListener {
            val fm = parentFragmentManager
            dismiss()
            TrackersSheetFragment().show(fm, "trackers_sheet")
        }

        binding.settingsSettings.setSafeOnClickListener {
            startActivity(Intent(activity, SettingsActivity::class.java))
            dismiss()
        }

        binding.settingsActivity.setSafeOnClickListener {
            startActivity(Intent(activity, FeedActivity::class.java))
            dismiss()
        }

        binding.settingsNotification.setOnClickListener {
            startActivity(Intent(activity, NotificationActivity::class.java))
            dismiss()
        }
    }

    private fun bindHeader() {
        val anilist = TrackerAccounts.anilistConnected
        val mal = TrackerAccounts.malConnected
        binding.settingsNotificationContainer.isVisible = false
        binding.settingsSyncContainer.isVisible = false
        binding.settingsLogin.isVisible = false
        binding.settingsBanner.isVisible = false
        binding.settingsBannerScrim.isVisible = false
        binding.settingsServiceLogo.isVisible = false
        binding.settingsServiceLogo2.isVisible = false
        when {
            anilist -> showAnilist(mal)
            mal -> showMal()
            else -> showGuest()
        }
        applyCustomImages()
    }

    private fun applyCustomImages() {
        val context = requireContext()
        val avatar = LocalProfileImages.get(context, LocalProfileImages.Kind.AVATAR)
        val banner = LocalProfileImages.get(context, LocalProfileImages.Kind.BANNER)
        with(binding) {
            if (avatar != null) {
                settingsUserAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
                settingsUserAvatar.loadImage(avatar.absolutePath)
            }
            if (banner != null) {
                settingsBanner.isVisible = true
                settingsBannerScrim.isVisible = true
                settingsBanner.scaleType = ImageView.ScaleType.CENTER_CROP
                settingsBanner.loadImage(banner.absolutePath)
            }
        }
    }

    private fun showAnilist(withMal: Boolean) {
        with(binding) {
            settingsUsername.text = Anilist.username
            settingsUserAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
            settingsUserAvatar.loadImage(Anilist.avatar)
            settingsServiceLogo.setImageResource(R.drawable.ic_anilist)
            settingsServiceLogo.isVisible = true
            settingsService.setText(if (withMal) R.string.service_both else R.string.service_anilist)
            settingsServiceLogo2.isVisible = withMal
            Anilist.bg?.let {
                settingsBanner.isVisible = true
                settingsBannerScrim.isVisible = true
                settingsBanner.loadImage(it)
            }
            settingsNotification.setImageResource(
                if (Anilist.unreadNotificationCount > 0) R.drawable.ic_round_notifications_active_24
                else R.drawable.ic_round_notifications_none_24
            )
            settingsNotificationContainer.isVisible = true
            settingsNotificationCount.isVisible = Anilist.unreadNotificationCount > 0
            settingsNotificationCount.text = Anilist.unreadNotificationCount.toString()
            settingsUserAvatar.setOnClickListener {
                ContextCompat.startActivity(
                    requireContext(), Intent(requireContext(), ProfileActivity::class.java)
                        .putExtra("userId", Anilist.userid), null
                )
            }
        }
    }

    private fun showMal() {
        with(binding) {
            settingsUsername.text = MalProfile.name ?: getString(R.string.mal_title)
            settingsServiceLogo.setImageResource(R.drawable.ic_mal)
            settingsServiceLogo.isVisible = true
            settingsService.setText(R.string.mal_title)
            val picture = MalProfile.picture
            if (picture != null) {
                settingsUserAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
                settingsUserAvatar.loadImage(picture)
                settingsBanner.isVisible = true
                settingsBannerScrim.isVisible = true
                blurImage(settingsBanner, picture)
            }
            settingsSyncContainer.isVisible = true
            settingsSync.setOnClickListener {
                MalSyncWorker.enqueueFlush(requireContext())
                toast(R.string.mal_sync_started)
            }
            settingsUserAvatar.setOnClickListener(null)
        }
        if (MalProfile.name == null) {
            viewLifecycleOwner.lifecycleScope.launch {
                val loaded = withContext(Dispatchers.IO) { MalProfile.refresh() }
                if (loaded && _binding != null) showMal()
            }
        }
    }

    private fun showGuest() {
        with(binding) {
            settingsUsername.setText(R.string.guest_name)
            settingsService.setText(R.string.guest_sub)
            settingsLogin.isVisible = true
            val openLogin = View.OnClickListener {
                val fm = parentFragmentManager
                dismiss()
                LoginSheetFragment.newInstance(false).show(fm, "login_sheet")
            }
            settingsLogin.setOnClickListener(openLogin)
            settingsUserAvatar.setOnClickListener(openLogin)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        enum class PageType {
            MANGA, ANIME, HOME
        }

        fun newInstance(pageType: PageType): SettingsDialogFragment {
            val fragment = SettingsDialogFragment()
            val args = Bundle()
            args.putSerializable("pageType", pageType)
            fragment.arguments = args
            return fragment
        }
    }
}
