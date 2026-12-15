package nox.kiwami.settings

import android.app.Dialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalConfig
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.connections.tracking.PrimaryTracker
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.databinding.BottomSheetTrackersBinding
import nox.kiwami.databinding.ItemTrackerBinding
import nox.kiwami.media.SheetMotion
import nox.kiwami.toast

class TrackersSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetTrackersBinding? = null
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
        _binding = BottomSheetTrackersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val activity = requireActivity()
        val primary = TrackerAccounts.primary

        val anilistRow = {
            addRow(
                logo = R.drawable.ic_anilist,
                name = getString(R.string.service_anilist),
                sub = if (TrackerAccounts.anilistConnected) Anilist.username.orEmpty()
                else getString(R.string.trackers_not_signed_in),
                tag = if (primary == PrimaryTracker.Anilist) getString(R.string.trackers_main) else null,
                onClick = {
                    if (!TrackerAccounts.anilistConnected) {
                        dismiss()
                        Anilist.loginIntent(activity)
                    }
                },
                onGear = if (TrackerAccounts.anilistConnected) {
                    {
                        dismiss()
                        startActivity(Intent(activity, AnilistSettingsActivity::class.java))
                    }
                } else null
            )
        }

        val malRow = {
            addRow(
                logo = R.drawable.ic_mal,
                name = getString(R.string.mal_title),
                sub = when {
                    TrackerAccounts.malConnected -> MalProfile.name ?: getString(R.string.mal_title)
                    !MalConfig.isConfigured -> getString(R.string.trackers_not_configured)
                    else -> getString(R.string.trackers_not_signed_in)
                },
                tag = if (primary == PrimaryTracker.Mal) getString(R.string.trackers_main) else null,
                onClick = {
                    if (!TrackerAccounts.malConnected) {
                        if (MalAuth.startLogin(activity)) dismiss() else toast(R.string.mal_not_configured)
                    }
                },
                onGear = if (TrackerAccounts.malConnected) {
                    {
                        dismiss()
                        startActivity(Intent(activity, MalSettingsActivity::class.java))
                    }
                } else null
            )
        }

        if (!TrackerAccounts.anilistConnected && TrackerAccounts.malConnected) {
            malRow()
            anilistRow()
        } else {
            anilistRow()
            malRow()
        }

        addRow(logoText = "Kitsu", name = "Kitsu", sub = getString(R.string.trackers_not_available),
            tag = getString(R.string.trackers_soon), dim = true)
        addRow(logoText = "Simkl", name = "Simkl", sub = getString(R.string.trackers_not_available),
            tag = getString(R.string.trackers_soon), dim = true)
        addRow(logoText = "AP", name = "Anime-Planet", sub = getString(R.string.trackers_not_available),
            tag = getString(R.string.trackers_soon), dim = true)
    }

    private fun addRow(
        @DrawableRes logo: Int? = null,
        logoText: String? = null,
        name: String,
        sub: String,
        tag: String? = null,
        dim: Boolean = false,
        onClick: (() -> Unit)? = null,
        onGear: (() -> Unit)? = null
    ) {
        val row = ItemTrackerBinding.inflate(layoutInflater, binding.trackersList, false)
        if (logo != null) {
            row.trackerLogo.setImageResource(logo)
            row.trackerLogo.isVisible = true
        } else {
            row.trackerLogoText.text = logoText
            row.trackerLogoText.isVisible = true
        }
        row.trackerName.text = name
        row.trackerSub.text = sub
        row.trackerTag.isVisible = tag != null
        row.trackerTag.text = tag
        if (dim) row.root.alpha = 0.55f
        row.trackerCard.isClickable = onClick != null
        row.trackerCard.setOnClickListener { onClick?.invoke() }
        row.trackerGear.isVisible = onGear != null
        row.trackerGear.setOnClickListener { onGear?.invoke() }
        binding.trackersList.addView(row.root)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
