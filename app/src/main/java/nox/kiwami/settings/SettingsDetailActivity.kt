package nox.kiwami.settings

import nox.kiwami.settings.definition.DataDefinitions
import nox.kiwami.settings.reset.PageReset
import nox.kiwami.settings.saving.PrefName
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.databinding.ActivitySettingsDetailBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.definition.RowHandlers
import nox.kiwami.settings.definition.SettingRows
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.search.SettingsSearchAdapter
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager

fun AppCompatActivity.detailAdapter(
    page: SettingsPage,
    choices: Map<PrefName, Array<String>> = emptyMap(),
    configure: RowHandlers.() -> Unit = {}
): SettingsAdapter {
    val resets = when (page) {
        SettingsPage.PRIVACY, SettingsPage.LIBRARY, SettingsPage.DATA,
        SettingsPage.ADDONS, SettingsPage.NETWORK, SettingsPage.NOTIFICATIONS -> PageReset(this, page, choices = choices)
        else -> null
    }
    val rows = SettingRows.build(this, page) {
        configure()
        if (page == SettingsPage.DATA && resets != null) {
            onLongClick(DataDefinitions.autoDeleteDownloads) { resets.reviewAutoDelete() }
        }
    }.filterTo(ArrayList()) { it.isVisible }
    val highlight = intent.getStringExtra(SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
    intent.removeExtra(SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
    val adapter = SettingsAdapter(rows, highlight, grouped = true, detail = true)
    return if (resets == null) adapter else adapter.withDefaults(resets)
}

abstract class SettingsDetailActivity : AppCompatActivity() {
    protected abstract val page: SettingsPage
    protected lateinit var binding: ActivitySettingsDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.apply { setPadding(paddingLeft, statusBarHeight, paddingRight, navBarHeight) }
        binding.detailTitle.setText(page.title)
        binding.detailBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.settingsRecyclerView.layoutManager = LinearLayoutManager(this)
    }
}
