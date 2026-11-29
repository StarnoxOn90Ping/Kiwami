package nox.kiwami.settings

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.CompoundButton
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.materialswitch.MaterialSwitch
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsAddonsBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.customAlertDialog

class SettingsAddonActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsAddonsBinding

    private val extensionsListener = CompoundButton.OnCheckedChangeListener { _, isChecked ->
        if (isChecked) onExtensionsTurnedOn() else onExtensionsTurnedOff()
    }

    private val downloaderListener = CompoundButton.OnCheckedChangeListener { _, isChecked ->
        PrefManager.setVal(PrefName.DownloaderEnabled, isChecked)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsAddonsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.apply {
            settingsAddonsLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }
            addonSettingsBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
            manageExtensionsRow.setOnClickListener {
                startActivity(Intent(this@SettingsAddonActivity, SettingsExtensionsActivity::class.java))
            }
        }

        refresh()

        if (!PrefManager.getVal<Boolean>(PrefName.AddonsDisclaimerAccepted)) {
            showDisclaimer()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun showDisclaimer() {
        customAlertDialog().apply {
            setTitle(R.string.addons_disclaimer_title)
            setMessage(R.string.addons_disclaimer_message)
            setCancelable(false)
            setPosButton(R.string.addons_disclaimer_accept) {
                PrefManager.setVal(PrefName.AddonsDisclaimerAccepted, true)
            }
            setNegButton(R.string.addons_disclaimer_leave) {
                finish()
            }
            show()
        }
    }

    private fun onExtensionsTurnedOn() {
        if (PrefManager.getVal<Boolean>(PrefName.ExtensionsConfirmed)) {
            PrefManager.setVal(PrefName.ExtensionsEnabled, true)
            refresh()
            return
        }
        customAlertDialog().apply {
            setTitle(R.string.addons_extensions_confirm_title)
            setMessage(R.string.addons_extensions_confirm_message)
            setCancelable(false)
            setPosButton(R.string.addons_extensions_confirm_accept) {
                PrefManager.setVal(PrefName.ExtensionsConfirmed, true)
                PrefManager.setVal(PrefName.ExtensionsEnabled, true)
                refresh()
            }
            setNegButton(R.string.cancel) {
                refresh()
            }
            show()
        }
    }

    private fun onExtensionsTurnedOff() {
        PrefManager.setVal(PrefName.ExtensionsEnabled, false)
        PrefManager.setVal(PrefName.DownloaderEnabled, false)
        refresh()
    }

    private fun refresh() {
        val extensionsOn = PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)
        val downloaderOn = extensionsOn && PrefManager.getVal<Boolean>(PrefName.DownloaderEnabled)

        binding.apply {
            extensionsSwitch.setCheckedSilently(extensionsOn, extensionsListener)
            manageExtensionsRow.isVisible = extensionsOn

            downloaderSwitch.setCheckedSilently(downloaderOn, downloaderListener)
            downloaderSwitch.isEnabled = extensionsOn
            downloaderContent.alpha = if (extensionsOn) 1f else 0.5f
            downloaderDesc.setText(
                if (extensionsOn) R.string.addons_downloader_desc
                else R.string.addons_requires_extensions
            )
        }
    }

    private fun MaterialSwitch.setCheckedSilently(
        checked: Boolean,
        listener: CompoundButton.OnCheckedChangeListener
    ) {
        setOnCheckedChangeListener(null)
        isChecked = checked
        setOnCheckedChangeListener(listener)
    }
}
