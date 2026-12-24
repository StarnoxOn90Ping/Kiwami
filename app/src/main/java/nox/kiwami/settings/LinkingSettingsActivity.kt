package nox.kiwami.settings

import nox.kiwami.settings.reset.PageReset
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.reset.ResetOption
import android.content.Intent
import nox.kiwami.connections.history.MalHistory
import nox.kiwami.settings.definition.AccountDefinitions
import android.os.Bundle
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.connections.links.LinkActions
import nox.kiwami.connections.links.LinkCenterActivity
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.sync.SyncStatus
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.databinding.ActivitySettingsLinkingBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class LinkingSettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsLinkingBinding
    private var queueSummary = ""

    private val strictnessLabels = arrayOf(
        "Strict: only green links sync",
        "Balanced: yellow syncs only with an AniList MAL ID",
        "Loose: yellow always syncs"
    )
    private val recheckDays = intArrayOf(1, 3, 7, 30)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsLinkingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.linkingSettingsLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.linkingSettingsBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        setupRecyclerView()
        refreshQueue()
    }

    override fun onResume() {
        super.onResume()
        refreshQueue()
    }

    private fun refreshQueue() {
        lifecycleScope.launch(Dispatchers.IO) {
            val jobs = SyncQueue.observe(MalTracker.id).first()
            val queued = jobs.count { it.status == SyncStatus.Pending }
            val waiting = jobs.count { it.status == SyncStatus.Waiting }
            val failed = jobs.count { it.status == SyncStatus.Failed }
            val text = if (jobs.isEmpty()) {
                "Nothing in the queue"
            } else {
                "$queued queued, $waiting waiting for a link, $failed failed"
            }
            withContext(Dispatchers.Main) {
                queueSummary = text
                binding.linkingSettingsRecyclerView.adapter?.notifyDataSetChanged()
            }
        }
    }

    private fun inBackground(message: String, work: suspend () -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            work()
            withContext(Dispatchers.Main) {
                toast(message)
                refreshQueue()
            }
        }
    }

    private fun toggle(name: String, desc: String, icon: Int, pref: PrefName) = Settings(
        type = 2,
        name = name,
        desc = desc,
        icon = icon,
        resetKey = pref,
        isChecked = PrefManager.getVal(pref),
        switch = { isChecked, _ -> PrefManager.setVal(pref, isChecked) }
    )

    private fun daysLabel(days: Int) = if (days == 1) "1 day" else "$days days"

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
        val queueItem = Settings(
            type = 1,
            name = getString(R.string.index_sync_queue),
            desc = "",
            icon = R.drawable.ic_round_info_24,
            attach = { b -> b.settingsDesc.text = queueSummary },
            onClick = {}
        )

        val linkCenter = Settings(
            type = 1,
            name = getString(R.string.link_center_title),
            desc = getString(R.string.link_center_desc),
            icon = R.drawable.format_link_24,
            onClick = { startActivity(Intent(this, LinkCenterActivity::class.java)) },
            isActivity = true
        )

        val strictness = Settings(
            type = 1,
            name = getString(R.string.index_link_strictness),
            resetKey = PrefName.MalLinkStrictness,
            desc = "",
            icon = R.drawable.ic_round_tune_24,
            attach = { b ->
                b.settingsDesc.text =
                    strictnessLabels[PrefManager.getVal<Int>(PrefName.MalLinkStrictness)]
            },
            onClick = {
                customAlertDialog().apply {
                    setTitle(getString(R.string.index_link_strictness))
                    setMessage(
                        "How sure the app must be about a match before it sends updates. " +
                            "Green links are confirmed matches, yellow ones are likely but unconfirmed. " +
                            "Applies to links found from now on. Existing links keep their setting."
                    )
                    singleChoiceItems(
                        strictnessLabels,
                        PrefManager.getVal<Int>(PrefName.MalLinkStrictness)
                    ) { i ->
                        PrefManager.setVal(PrefName.MalLinkStrictness, i)
                        binding.linkingSettingsRecyclerView.adapter?.notifyDataSetChanged()
                    }
                    show()
                }
            }
        )

        val recheck = Settings(
            type = 1,
            name = getString(R.string.index_re_check_unsettled_links),
            resetKey = PrefName.MalRecheckDays,
            desc = "",
            icon = R.drawable.ic_round_history_24,
            attach = { b ->
                b.settingsDesc.text =
                    "Every " + daysLabel(PrefManager.getVal<Int>(PrefName.MalRecheckDays)) +
                        ". How often titles without a confirmed match are looked up again"
            },
            onClick = {
                val current = PrefManager.getVal<Int>(PrefName.MalRecheckDays)
                customAlertDialog().apply {
                    setTitle(getString(R.string.index_re_check_unsettled_links))
                    setMessage("How often titles without a confirmed match are looked up again.")
                    singleChoiceItems(
                        recheckDays.map { daysLabel(it) }.toTypedArray(),
                        recheckDays.indexOf(current)
                    ) { i ->
                        PrefManager.setVal(PrefName.MalRecheckDays, recheckDays[i])
                        binding.linkingSettingsRecyclerView.adapter?.notifyDataSetChanged()
                    }
                    show()
                }
            }
        )

        val autoCheck = toggle(
            getString(R.string.index_check_links_when_opening_a_title),
            "Look up the MyAnimeList entry for titles that have no recent check",
            R.drawable.ic_round_search_24,
            PrefName.MalAutoCheck
        )
        val showLight = toggle(
            getString(R.string.index_show_link_bar),
            "Show the link status bar on media pages so you can see whether a title is matched",
            R.drawable.ic_round_remove_red_eye_24,
            PrefName.MalShowLight
        )

        val wifiOnly = toggle(
            getString(R.string.index_sync_on_wi_fi_only),
            "Wait for an unmetered connection before sending updates",
            R.drawable.ic_round_sync_24,
            PrefName.MalWifiOnly
        )

        val syncNow = Settings(
            type = 1,
            name = getString(R.string.index_sync_now),
            desc = "Re-check waiting titles and run the queue",
            icon = R.drawable.ic_round_sync_24,
            onClick = { inBackground("Sync started") { LinkActions.syncNow() } }
        )
        val retryFailed = Settings(
            type = 1,
            name = getString(R.string.index_retry_failed),
            desc = "Give failed updates another try",
            icon = R.drawable.ic_round_refresh_24,
            onClick = { inBackground("Retrying failed updates") { LinkActions.retryFailed() } }
        )
        val clearQueue = Settings(
            type = 1,
            name = getString(R.string.index_clear_queue),
            desc = "Drop every update that hasn't been sent yet",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                confirm(
                    "Clear the sync queue?",
                    "Updates that haven't reached MyAnimeList yet are dropped. Your AniList list is not affected.",
                    "Clear"
                ) { inBackground("Queue cleared") { LinkActions.clearQueue() } }
            }
        )
        val resetLinks = Settings(
            type = 1,
            name = getString(R.string.index_reset_all_links),
            desc = "Delete every MyAnimeList link, including ones you set",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                confirm(
                    "Reset all links?",
                    "Every link is deleted, including the ones you confirmed or set by hand. Titles are matched again when you open them.",
                    "Reset"
                ) { inBackground("Links reset") { LinkActions.resetLinks() } }
            }
        )

        val keepHistory = Settings(
            type = 2,
            name = getString(R.string.sync_history_keep),
            desc = "Record what each sync or import changes so it can be undone later. Costs one extra request per sync",
            icon = R.drawable.ic_round_history_24,
            resetKey = PrefName.MalHistoryEnabled,
            isChecked = PrefManager.getVal(PrefName.MalHistoryEnabled),
            switch = { isChecked, _ -> PrefManager.setVal(PrefName.MalHistoryEnabled, isChecked) }
        )

        val clearHistory = Settings(
            type = 1,
            name = getString(R.string.sync_history_clear),
            desc = "Forget every recorded change. Nothing on MyAnimeList changes",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                confirm(
                    "Clear sync history?",
                    "You won't be able to undo past syncs afterwards.",
                    "Clear"
                ) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        MalHistory.clear()
                        withContext(Dispatchers.Main) { toast("History cleared") }
                    }
                }
            }
        )

        val fields = Settings(
            type = 1, name = getString(R.string.sync_field_title),
            desc = getString(R.string.sync_field_summary), icon = R.drawable.ic_mal_m,
            onClick = { startActivity(Intent(this, MalSettingsActivity::class.java)) },
            isActivity = true
        )
        val list = arrayListOf(
            queueItem, linkCenter, strictness, recheck, autoCheck, showLight, wifiOnly,
            syncNow, retryFailed, clearQueue, resetLinks
        )
        val transfer = AccountDefinitions.transferSettings
        if (transfer.isAvailable()) {
            list.add(list.indexOf(syncNow), Settings(
                type = 1, name = getString(transfer.title),
                desc = getString(R.string.transfer_settings_desc), icon = transfer.icon,
                onClick = { startActivity(Intent(this, TransferSettingsActivity::class.java)) },
                isActivity = true
            ))
        }
        if (AccountDefinitions.malSettings.isAvailable()) {
            list.add(2, fields)
            list.add(list.indexOf(clearQueue), keepHistory)
            list.add(list.indexOf(resetLinks), clearHistory)
        }

        binding.linkingSettingsRecyclerView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            val options = list.mapNotNull { row -> row.resetKey?.let { ResetOption(it, row.name) } }
            adapter = SettingsAdapter(list, this@LinkingSettingsActivity.intent.getStringExtra(
                nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY
            )).withDefaults(
                PageReset(this@LinkingSettingsActivity, SettingsPage.LINKING, options)
            )
            setHasFixedSize(true)
        }
    }
}
