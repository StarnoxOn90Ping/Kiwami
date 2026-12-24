package nox.kiwami.settings

import android.content.Intent
import android.os.Bundle
import nox.kiwami.R
import nox.kiwami.databinding.DialogUserAgentBinding
import nox.kiwami.settings.definition.ExtensionDefinitions
import nox.kiwami.restartApp
import nox.kiwami.settings.definition.AddonDefinitions
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.customAlertDialog

class SettingsAddonActivity : SettingsDetailActivity() {
    companion object {
        const val NETWORK = "open_network_settings"
    }

    override val page get() = if (intent.getBooleanExtra(NETWORK, false)) SettingsPage.NETWORK else SettingsPage.ADDONS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val enabled = PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)
        if (page == SettingsPage.NETWORK) {
            network()
            return
        }
        binding.settingsRecyclerView.adapter = detailAdapter(page) {
            onClick(AddonDefinitions.network) {
                startActivity(Intent(this@SettingsAddonActivity, SettingsAddonActivity::class.java).putExtra(NETWORK, true))
            }
            configureAddons(enabled)
        }
    }

    private fun network() {
        val providers = arrayOf(
            getString(R.string.settings_no_dns), "Cloudflare", "Google", "AdGuard",
            "Quad9", "AliDNS", "DNSPod", "360", "Quad101", "Mullvad", "Controld",
            "Njalla", "Shecan", "Libre"
        )
        val current = PrefManager.getVal<Int>(PrefName.DohProvider).coerceIn(providers.indices)
        binding.settingsRecyclerView.adapter = detailAdapter(page, mapOf(PrefName.DohProvider to providers)) {
            onSwitch(ExtensionDefinitions.proxy) { restartApp() }
            onClick(AddonDefinitions.setup) {
                ProxyDialogFragment().show(supportFragmentManager, "dialog")
            }
            onClick(AddonDefinitions.agent) {
                val dialogView = DialogUserAgentBinding.inflate(layoutInflater)
                val editText = dialogView.userAgentTextBox
                editText.setText(PrefManager.getVal<String>(PrefName.DefaultUserAgent))
                this@SettingsAddonActivity.customAlertDialog().apply {
                    setTitle(R.string.user_agent)
                    setCustomView(dialogView.root)
                    setPosButton(R.string.ok) {
                        PrefManager.setVal(
                            PrefName.DefaultUserAgent,
                            editText.text.toString()
                        )
                    }
                    setNeutralButton(R.string.reset) {
                        PrefManager.removeVal(PrefName.DefaultUserAgent)
                        editText.setText("")
                    }
                    setNegButton(R.string.cancel)
                }.show()
            }
            configureDns(providers, current)
        }
    }

    private fun nox.kiwami.settings.definition.RowHandlers.configureAddons(enabled: Boolean) {
        controlledSwitch(AddonDefinitions.extensions, { enabled }) { checked, _ ->
            if (checked) onExtensionsTurnedOn() else onExtensionsTurnedOff()
        }
        onClick(AddonDefinitions.manage) {
            startActivity(Intent(this@SettingsAddonActivity, SettingsExtensionsActivity::class.java))
        }
        controlledSwitch(AddonDefinitions.addonsDownloader, {
            enabled && PrefManager.getVal<Boolean>(PrefName.DownloaderEnabled)
        }) { checked, _ ->
            PrefManager.setVal(PrefName.DownloaderEnabled, enabled && checked)
        }
        attachToSwitch(AddonDefinitions.addonsDownloader) {
            it.settingsButton.isEnabled = enabled
            it.settingsDesc.alpha = if (enabled) 0.82f else 0.5f
            if (!enabled) it.settingsDesc.setText(R.string.addons_requires_extensions)
        }
    }

    private fun nox.kiwami.settings.definition.RowHandlers.configureDns(providers: Array<String>, current: Int) {
        description(AddonDefinitions.dns) { providers[current] }
        onClick(AddonDefinitions.dns) {
            this@SettingsAddonActivity.customAlertDialog().apply {
                setTitle(R.string.settings_dns_provider)
                singleChoiceItems(providers, current) { index ->
                    PrefManager.setVal(PrefName.DohProvider, index)
                    restartApp()
                }
                show()
            }
        }
    }
}
