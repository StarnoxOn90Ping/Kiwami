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
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.media.images.ImagePrioritySheet
import nox.kiwami.media.images.ImageSources
import nox.kiwami.databinding.ActivitySettingsMalBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class MalSettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsMalBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsMalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.malSettingsLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.malSettingsBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        setupRecyclerView()
    }

    private fun inBackground(message: String, work: suspend () -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            work()
            withContext(Dispatchers.Main) {
                toast(message)
            }
        }
    }

    private fun toggle(name: String, desc: String, icon: Int, pref: PrefName) = Settings(
        type = 2,
        name = name,
        desc = desc,
        icon = icon,
        isChecked = PrefManager.getVal(pref),
        switch = { isChecked, _ -> PrefManager.setVal(pref, isChecked) }
    )

    private fun confirm(title: String, message: String, button: String, action: () -> Unit) {
        customAlertDialog().apply {
            setTitle(title)
            setMessage(message)
            setPosButton(button) { action() }
            setNegButton("Cancel")
            show()
        }
    }

    private fun setupRecyclerView() {
        val importWizard = Settings(
            type = 1,
            name = getString(R.string.import_title),
            desc = getString(R.string.import_desc),
            icon = R.drawable.ic_round_sync_24,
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

        val keepHistory = toggle(
            "Keep sync history",
            "Record what each sync changes so it can be undone. Costs one extra request per sync",
            R.drawable.ic_round_history_24,
            PrefName.MalHistoryEnabled
        )

        val clearHistory = Settings(
            type = 1,
            name = "Clear sync history",
            desc = "Forget every recorded change. Nothing on MyAnimeList changes",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                confirm(
                    "Clear sync history?",
                    "You won't be able to undo past syncs afterwards.",
                    "Clear"
                ) { inBackground("History cleared") { MalHistory.clear() } }
            }
        )

        val status = toggle(
            "Sync status",
            "Watching, completed, dropped and so on",
            R.drawable.ic_round_sync_24,
            PrefName.MalSyncStatus
        )
        val progress = toggle(
            "Sync progress",
            "Episodes, chapters and volumes",
            R.drawable.ic_round_schedule_24,
            PrefName.MalSyncProgress
        )
        val score = toggle(
            "Sync score",
            "Converted from AniList's 100 point scale to MyAnimeList's 10",
            R.drawable.ic_round_star_24,
            PrefName.MalSyncScore
        )
        val dates = toggle(
            "Sync dates",
            "Start and finish dates",
            R.drawable.ic_round_calendar_today_24,
            PrefName.MalSyncDates
        )
        val repeat = toggle(
            "Sync rewatch count",
            "How many times you've repeated a title",
            R.drawable.ic_round_history_24,
            PrefName.MalSyncRepeat
        )
        val notes = toggle(
            "Sync notes",
            "Notes can contain private text, so they stay off unless you turn this on",
            R.drawable.ic_round_edit_note_24,
            PrefName.MalSyncNotes
        )

        val imageSources = toggle(
            "Alternate image sources",
            "Use covers and banners from MyAnimeList, Kitsu or TMDB when they rank higher",
            R.drawable.ic_round_info_24,
            PrefName.ImageSourcesEnabled
        )

        val coverPriority = Settings(
            type = 1,
            name = getString(R.string.image_priority_cover),
            desc = "Order and choose where covers come from",
            icon = R.drawable.ic_round_tune_24,
            onClick = {
                ImagePrioritySheet.newInstance(CustomMediaImages.Kind.COVER)
                    .show(supportFragmentManager, "image_priority")
            }
        )

        val bannerPriority = Settings(
            type = 1,
            name = getString(R.string.image_priority_banner),
            desc = "Order and choose where banners come from",
            icon = R.drawable.ic_round_tune_24,
            onClick = {
                ImagePrioritySheet.newInstance(CustomMediaImages.Kind.BANNER)
                    .show(supportFragmentManager, "image_priority")
            }
        )

        val clearImages = Settings(
            type = 1,
            name = "Clear fetched images",
            desc = "Forget the covers and banners found on other sites",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                confirm(
                    "Clear fetched images?",
                    "Images fetched from other sources are forgotten and looked up again when you open a title.",
                    "Clear"
                ) { inBackground("Images cleared") { ImageSources.clear() } }
            }
        )

        val list = arrayListOf(
            importWizard, historyItem, imageSources, coverPriority, bannerPriority, clearImages,
            status, progress, score, dates, repeat, notes,
            keepHistory, clearHistory
        )

        binding.malSettingsRecyclerView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            adapter = SettingsAdapter(list)
            setHasFixedSize(true)
        }
    }
}
