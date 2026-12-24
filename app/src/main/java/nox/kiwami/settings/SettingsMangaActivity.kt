package nox.kiwami.settings

import nox.kiwami.settings.reset.PageReset
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsMangaBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.definition.MangaDefinitions
import nox.kiwami.settings.definition.SettingRows
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.customAlertDialog

class SettingsMangaActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsMangaBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        val context = this
        binding = ActivitySettingsMangaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.apply {
            settingsMangaLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }
            mangaSettingsBack.setOnClickListener {
                onBackPressedDispatcher.onBackPressed()
            }

            val highlightKey = intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
            focusMediaSetting(binding.root, mediaSearchTarget())
            val resets = PageReset(context, SettingsPage.MANGA)
            settingsRecyclerView.adapter = SettingsAdapter(
                SettingRows.build(context, SettingsPage.MANGA) {
                    onClick(MangaDefinitions.readerSettings) {
                        startActivity(Intent(context, ReaderSettingsActivity::class.java))
                    }
                    description(MangaDefinitions.defaultMangaExtension) {
                        DefaultSourceDialog.summary(context, false)
                    }
                    onClick(MangaDefinitions.defaultMangaExtension) { item ->
                        DefaultSourceDialog.show(context, false) {
                            item.settingsDesc.text = DefaultSourceDialog.summary(context, false)
                        }
                    }
                }.apply { removeAll { !it.isVisible } },
                highlightKey = highlightKey,
                grouped = true,
                detail = true
            ).withDefaults(resets)
            settingsRecyclerView.apply {
                layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
                setHasFixedSize(true)
            }
        }
    }
}
