package nox.kiwami.settings

import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.core.view.isVisible
import java.util.UUID
import nox.kiwami.R
import nox.kiwami.calc.BiometricPromptUtils
import nox.kiwami.databinding.DialogSetPasswordBinding
import nox.kiwami.incognitoNotification
import nox.kiwami.restartApp
import nox.kiwami.settings.definition.PrivacyDefinitions
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class SettingsPrivacyActivity : SettingsDetailActivity() {
    override val page = SettingsPage.PRIVACY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding.settingsRecyclerView.adapter = detailAdapter(page) {
            onClick(PrivacyDefinitions.appLock) { showLockDialog() }
            onSwitch(PrivacyDefinitions.incognito) { incognitoNotification(this@SettingsPrivacyActivity) }
            onSwitch(PrivacyDefinitions.hidePrivate) { restartApp() }
            onSwitch(PrivacyDefinitions.adultOnlyContent) { restartApp() }
            controlledSwitch(PrivacyDefinitions.commentsButton, {
                PrefManager.getVal<Int>(PrefName.CommentsEnabled) == 1
            }) { enabled, _ ->
                PrefManager.setVal(PrefName.CommentsEnabled, if (enabled) 1 else 2)
                snackString(getString(R.string.restart_app_extra))
            }
        }
    }

    private fun showLockDialog() {
        customAlertDialog().apply {
            val view = DialogSetPasswordBinding.inflate(layoutInflater)
            setTitle(R.string.app_lock)
            setCustomView(view.root)
            setPosButton(R.string.ok) {
                if (view.forgotPasswordCheckbox.isChecked) {
                    PrefManager.setVal(PrefName.OverridePassword, true)
                }
                val password = view.passwordInput.text.toString()
                val confirmPassword = view.confirmPasswordInput.text.toString()
                if (password == confirmPassword && password.isNotEmpty()) {
                    PrefManager.setVal(PrefName.AppPassword, password)
                    if (view.biometricCheckbox.isChecked) {
                        val canBiometricPrompt =
                            BiometricManager
                                .from(applicationContext)
                                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                                BiometricManager.BIOMETRIC_SUCCESS

                        if (canBiometricPrompt) {
                            val biometricPrompt =
                                BiometricPromptUtils.createBiometricPrompt(this@SettingsPrivacyActivity) { _ ->
                                    val token = UUID.randomUUID().toString()
                                    PrefManager.setVal(
                                        PrefName.BiometricToken,
                                        token,
                                    )
                                    toast(R.string.success)
                                }
                            val promptInfo =
                                BiometricPromptUtils.createPromptInfo(this@SettingsPrivacyActivity)
                            biometricPrompt.authenticate(promptInfo)
                        }
                    } else {
                        PrefManager.setVal(PrefName.BiometricToken, "")
                        toast(R.string.success)
                    }
                } else {
                    toast(R.string.password_mismatch)
                }
            }
            setNegButton(R.string.cancel)
            setNeutralButton(R.string.remove) {
                PrefManager.setVal(PrefName.AppPassword, "")
                PrefManager.setVal(PrefName.BiometricToken, "")
                PrefManager.setVal(PrefName.OverridePassword, false)
                toast(R.string.success)
            }
            setOnShowListener {
                view.passwordInput.requestFocus()
                val canAuthenticate =
                    BiometricManager.from(applicationContext).canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK,
                    ) == BiometricManager.BIOMETRIC_SUCCESS
                view.biometricCheckbox.isVisible = canAuthenticate
                view.biometricCheckbox.isChecked =
                    PrefManager.getVal(PrefName.BiometricToken, "").isNotEmpty()
                view.forgotPasswordCheckbox.isChecked =
                    PrefManager.getVal(PrefName.OverridePassword)
            }
            show()
        }
    }
}
