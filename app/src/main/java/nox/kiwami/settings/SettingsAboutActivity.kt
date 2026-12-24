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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        val context = this

        binding = ActivitySettingsAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.apply {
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
