package nox.kiwami.settings

import nox.kiwami.settings.reset.PageReset
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.BuildConfig
import nox.kiwami.Mapper
import nox.kiwami.copyToClipboard
import nox.kiwami.toast
import nox.kiwami.openLinkInBrowser
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import nox.kiwami.R
import nox.kiwami.changelog.ChangelogActivity
import nox.kiwami.buildMarkwon
import nox.kiwami.client
import nox.kiwami.databinding.ActivitySettingsAboutBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.others.AppUpdater
import nox.kiwami.ui.CustomBottomDialog
import nox.kiwami.restartApp
import nox.kiwami.settings.definition.AboutDefinitions
import nox.kiwami.settings.definition.SettingRows
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SettingsAboutActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsAboutBinding
    private fun checkIfOutdated() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val res = client.get("https://api.github.com/repos/StarnoxOn90Ping/Kiwami/releases/latest")
                if (res.code == 200) {
                    val json = Mapper.json.parseToJsonElement(res.text).jsonObject
                    val tagName = json["tag_name"]?.jsonPrimitive?.contentOrNull
                    if (tagName != null && isOutdated(tagName, BuildConfig.VERSION_NAME)) {
                        withContext(Dispatchers.Main) {
                            binding.settingsVersion.text = getString(
                                R.string.version_current_outdated,
                                BuildConfig.VERSION_NAME
                            )
                            binding.settingsVersion.setOnClickListener {
                                openLinkInBrowser("https://github.com/StarnoxOn90Ping/Kiwami/releases/latest")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Logger.log("Failed to check Kiwami releases: ${e.message}")
            }
        }
    }

    private fun isOutdated(latestTag: String, currentVersion: String): Boolean {
        val latest = latestTag.removePrefix("v").trim()
        val current = currentVersion.removePrefix("v").trim()
        if (latest == current) return false

        val latestBase = latest.substringBefore("+").substringBefore("-").trim()
        val currentBase = current.substringBefore("+").substringBefore("-").trim()

        val lParts = latestBase.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = currentBase.split(".").mapNotNull { it.toIntOrNull() }

        if (lParts.isNotEmpty() && cParts.isNotEmpty()) {
            val maxLen = maxOf(lParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val l = lParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
        }

        val latestHash = when {
            "+" in latest -> latest.substringAfter("+").substringBefore("-").trim()
            lParts.isEmpty() && latest.isNotBlank() -> latest.substringBefore("-").trim()
            else -> ""
        }
        val currentHash = when {
            "+" in current -> current.substringAfter("+").substringBefore("-").trim()
            cParts.isEmpty() && current.isNotBlank() -> current.substringBefore("-").trim()
            else -> ""
        }

        if (latestHash.isNotEmpty() && currentHash.isNotEmpty()) {
            return !(latestHash.startsWith(currentHash) || currentHash.startsWith(latestHash))
        }

        return latestHash.isNotEmpty() && currentHash.isEmpty()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        val context = this

        binding = ActivitySettingsAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.apply {
            settingsVersion.apply {
                text = getString(R.string.version_current, BuildConfig.VERSION_NAME)

                setOnLongClickListener {
                    copyToClipboard(SettingsActivity.getDeviceInfo(), false)
                    toast(getString(R.string.copied_device_info))
                    return@setOnLongClickListener true
                }
            }
            if (AboutDefinitions.checkForUpdates.isAvailable() && PrefManager.getVal<Boolean>(PrefName.CheckUpdate)) {
                checkIfOutdated()
            }

            settingsAboutLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }
            aboutSettingsBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }

            val highlightKey = intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
            settingsRecyclerView.adapter = SettingsAdapter(
                SettingRows.build(context, SettingsPage.ABOUT) {
                    onClick(AboutDefinitions.faq) {
                        startActivity(Intent(context, FAQActivity::class.java))
                    }
                    onClick(AboutDefinitions.changelog) {
                        startActivity(Intent(context, ChangelogActivity::class.java))
                    }
                    onClick(AboutDefinitions.checkForUpdates) {
                        lifecycleScope.launch(Dispatchers.IO) {
                            AppUpdater.check(this@SettingsAboutActivity, true)
                        }
                    }
                    onSwitch(AboutDefinitions.logToFile) {
                        Logger.clearLog()
                        restartApp()
                    }
                    attachToSwitch(AboutDefinitions.logToFile) {
                        it.settingsExtraIcon.visibility = View.VISIBLE
                        it.settingsExtraIcon.setImageResource(R.drawable.ic_round_share_24)
                        it.settingsExtraIcon.setOnClickListener {
                            Logger.shareLog(context)
                        }
                    }
                    onClick(AboutDefinitions.devs) {
                        DevelopersDialogFragment().show(supportFragmentManager, "dialog")
                    }
                    onClick(AboutDefinitions.disclaimer) {
                        val text = TextView(context)
                        text.setText(R.string.full_disclaimer)

                        CustomBottomDialog.newInstance().apply {
                            setTitleText(context.getString(R.string.disclaimer))
                            addView(text)
                            setNegativeButton(context.getString(R.string.close)) {
                                dismiss()
                            }
                            show(supportFragmentManager, "dialog")
                        }
                    }
                    onClick(AboutDefinitions.privacyPolicy) {
                        val text = TextView(context)
                        val pPLink =
                            "https://raw.githubusercontent.com/StarnoxOn90Ping/Kiwami/HEAD/privacy_policy.md"
                        val backup =
                            "https://gcore.jsdelivr.net/gh/StarnoxOn90Ping/Kiwami/privacy_policy.md"
                        text.text = getString(R.string.loading)
                        val markWon = try {
                            buildMarkwon(this@SettingsAboutActivity, false)
                        } catch (e: IllegalArgumentException) {
                            return@onClick
                        }
                        CoroutineScope(Dispatchers.IO).launch {
                            val cacheFile = java.io.File(filesDir, "privacy_policy.md")
                            val online = try {
                                val out = client.get(pPLink)
                                val ok = if (out.code == 200) out else client.get(backup)
                                if (ok.code == 200 && ok.text.isNotBlank()) ok.text else null
                            } catch (e: Exception) {
                                null
                            }
                            if (online != null) {
                                try {
                                    if (!cacheFile.exists() || cacheFile.readText() != online) {
                                        cacheFile.writeText(online)
                                    }
                                } catch (e: Exception) {
                                    Logger.log(e)
                                }
                            }
                            val saved = if (online == null) {
                                try {
                                    if (cacheFile.exists()) cacheFile.readText().takeIf { it.isNotBlank() } else null
                                } catch (e: Exception) {
                                    null
                                }
                            } else null
                            val res = online ?: saved ?: try {
                                assets.open("privacy_policy.md").bufferedReader().use { it.readText() }
                            } catch (e: Exception) {
                                getString(R.string.failed_to_load)
                            }
                            runOnUiThread {
                                markWon.setMarkdown(text, res)
                            }
                        }

                        CustomBottomDialog.newInstance().apply {
                            setTitleText(context.getString(R.string.privacy_policy))
                            addView(text)
                            setNegativeButton(context.getString(R.string.close)) {
                                dismiss()
                            }
                            show(supportFragmentManager, "dialog")
                        }
                    }
                },
                highlightKey = highlightKey
            ).withDefaults(PageReset(context, SettingsPage.ABOUT))
            binding.settingsRecyclerView.layoutManager =
                LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
        }
    }
}
