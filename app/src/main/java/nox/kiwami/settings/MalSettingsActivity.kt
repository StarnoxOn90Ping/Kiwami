package nox.kiwami.settings

import android.os.Bundle
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsMalBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager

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

    private fun toggle(name: String, desc: String, icon: Int, pref: PrefName) = Settings(
        type = 2,
        name = name,
        desc = desc,
        icon = icon,
        isChecked = PrefManager.getVal(pref),
        switch = { isChecked, _ -> PrefManager.setVal(pref, isChecked) }
    )

    private fun setupRecyclerView() {
        val status = toggle(
            getString(R.string.sync_field_status),
            "Watching, completed, dropped and so on",
            R.drawable.ic_round_sync_24,
            PrefName.MalSyncStatus
        )
        val progress = toggle(
            getString(R.string.sync_field_progress),
            "Episodes, chapters and volumes",
            R.drawable.ic_round_schedule_24,
            PrefName.MalSyncProgress
        )
        val score = toggle(
            getString(R.string.sync_field_score),
            "Converted from AniList's 100 point scale to MyAnimeList's 10",
            R.drawable.ic_round_star_24,
            PrefName.MalSyncScore
        )
        val dates = toggle(
            getString(R.string.sync_field_dates),
            "Start and finish dates",
            R.drawable.ic_round_calendar_today_24,
            PrefName.MalSyncDates
        )
        val repeat = toggle(
            getString(R.string.sync_field_repeat),
            "How many times you've repeated a title",
            R.drawable.ic_round_history_24,
            PrefName.MalSyncRepeat
        )
        val notes = toggle(
            getString(R.string.sync_field_notes),
            "Notes can contain private text, so they stay off unless you turn this on",
            R.drawable.ic_round_edit_note_24,
            PrefName.MalSyncNotes
        )

        val list = arrayListOf(
            status, progress, score, dates, repeat, notes
        )

        binding.malSettingsRecyclerView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            adapter = SettingsAdapter(list, this@MalSettingsActivity.intent.getStringExtra(
                nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY
            ))
            setHasFixedSize(true)
        }
    }
}
