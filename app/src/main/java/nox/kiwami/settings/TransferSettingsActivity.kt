package nox.kiwami.settings

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.connections.history.MalHistory
import nox.kiwami.connections.history.SyncHistoryActivity
import nox.kiwami.connections.listimport.ImportWizardActivity
import nox.kiwami.databinding.ActivitySettingsTransferBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class TransferSettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsTransferBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsTransferBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.transferSettingsLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.transferSettingsBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        setupRecyclerView()
    }

    private fun setupRecyclerView() {
        val importWizard = Settings(
            type = 1,
            name = getString(R.string.import_title),
            desc = getString(R.string.import_desc),
            icon = R.drawable.swap_horizontal_circle_24,
            onClick = { startActivity(Intent(this, ImportWizardActivity::class.java)) },
            isActivity = true
        )

        val historyItem = Settings(
            type = 1,
            name = getString(R.string.history_title),
            desc = getString(R.string.history_desc),
            icon = R.drawable.ic_round_history_24,
            onClick = { startActivity(Intent(this, SyncHistoryActivity::class.java)) },
            isActivity = true
        )

        binding.transferSettingsRecyclerView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            adapter = SettingsAdapter(arrayListOf(importWizard, historyItem), this@TransferSettingsActivity.intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY))
            setHasFixedSize(true)
        }
    }
}
