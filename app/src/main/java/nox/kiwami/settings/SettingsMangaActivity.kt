package nox.kiwami.settings

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsMangaBinding
import nox.kiwami.download.DownloadsManager
import nox.kiwami.initActivity
import nox.kiwami.media.MediaType
import nox.kiwami.navBarHeight
import nox.kiwami.restartApp
import nox.kiwami.settings.definition.MangaDefinitions
import nox.kiwami.settings.definition.SettingRows
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.customAlertDialog
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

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

            var previousChp: View = when (PrefManager.getVal<Int>(PrefName.MangaDefaultView)) {
                0 -> settingsChpList
                1 -> settingsChpCompact
                else -> settingsChpList
            }
            previousChp.alpha = 1f
            fun uiChp(mode: Int, current: View) {
                previousChp.alpha = 0.33f
                previousChp = current
                current.alpha = 1f
                PrefManager.setVal(PrefName.MangaDefaultView, mode)
            }

            settingsChpList.setOnClickListener {
                uiChp(0, it)
            }

            settingsChpCompact.setOnClickListener {
                uiChp(1, it)
            }

            val highlightKey = intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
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
                    onClick(MangaDefinitions.purgeMangaDownloads) {
                        context.customAlertDialog().apply {
                            setTitle(R.string.purge_manga_downloads)
                            setMessage(R.string.purge_confirm, getString(R.string.manga))
                            setPosButton(R.string.yes, onClick = {
                                val downloadsManager = Injekt.get<DownloadsManager>()
                                downloadsManager.purgeDownloads(MediaType.MANGA)
                            })
                            setNegButton(R.string.no)
                            show()
                        }
                    }
                    onClick(MangaDefinitions.purgeNovelDownloads) {
                        context.customAlertDialog().apply {
                            setTitle(R.string.purge_novel_downloads)
                            setMessage(R.string.purge_confirm, getString(R.string.novels))
                            setPosButton(R.string.yes) {
                                val downloadsManager = Injekt.get<DownloadsManager>()
                                downloadsManager.purgeDownloads(MediaType.NOVEL)
                            }
                            setNegButton(R.string.no)
                            show()
                        }
                    }
                    onSwitch(MangaDefinitions.includeList) { restartApp() }
                },
                highlightKey = highlightKey
            )
            settingsRecyclerView.apply {
                layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
                setHasFixedSize(true)
            }
        }
    }
}
