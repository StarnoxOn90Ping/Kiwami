package nox.kiwami.settings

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

fun AppCompatActivity.detailAdapter(page: SettingsPage, configure: RowHandlers.() -> Unit = {}): SettingsAdapter {
    val rows = SettingRows.build(this, page, configure).filterTo(ArrayList()) { it.isVisible }
    val highlight = intent.getStringExtra(SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
    intent.removeExtra(SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
    return SettingsAdapter(rows, highlight, grouped = true, detail = true)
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
