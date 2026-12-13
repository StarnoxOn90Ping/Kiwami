package nox.kiwami.connections.history

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySyncHistoryBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class SyncHistoryActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySyncHistoryBinding
    private val adapter = HistoryAdapter { undo(it) }
    private val chipIds = LinkedHashMap<HistoryFilter, Int>()
    private var entries = emptyList<SyncHistoryEntry>()
    private var filter = HistoryFilter.All

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySyncHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.historyLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.historyBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.historyList.layoutManager = LinearLayoutManager(this)
        binding.historyList.adapter = adapter
        setupChips()
        binding.historyUndoAll.setOnClickListener { confirmUndoAll() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                MalHistory.observe().collect {
                    entries = it
                    render()
                }
            }
        }
    }

    private fun setupChips() {
        HistoryFilter.values().forEach { f ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                isCheckable = true
                isChecked = f == filter
                text = chipLabel(f, 0)
            }
            chipIds[f] = chip.id
            binding.historyChips.addView(chip)
        }
        binding.historyChips.setOnCheckedStateChangeListener { _, ids ->
            val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            filter = chipIds.entries.first { it.value == id }.key
            render()
        }
    }

    private fun chipLabel(f: HistoryFilter, count: Int): String {
        val name = getString(
            when (f) {
                HistoryFilter.All -> R.string.history_filter_all
                HistoryFilter.Sync -> R.string.history_filter_sync
                HistoryFilter.Import -> R.string.history_filter_import
                HistoryFilter.Undone -> R.string.history_filter_undone
            }
        )
        return "$name ($count)"
    }

    private fun render() {
        HistoryFilter.values().forEach { f ->
            val chip = binding.historyChips.findViewById<Chip>(chipIds.getValue(f))
            chip.text = chipLabel(f, entries.count { it.matches(f) })
        }
        val shown = entries.filter { it.matches(filter) }
        adapter.submit(shown)
        binding.historyEmpty.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        binding.historyUndoAll.isEnabled = shown.any { it.canUndo }
    }

    private fun undo(entry: SyncHistoryEntry, force: Boolean = false) {
        binding.historyProgress.visibility = View.VISIBLE
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { HistoryUndo.undo(entry.id, force) }
            binding.historyProgress.visibility = View.GONE
            when (result) {
                UndoResult.Done -> toast(R.string.history_undone)
                UndoResult.NotUndoable -> toast(R.string.history_state_not_undoable)
                UndoResult.AlreadyUndone -> Unit
                is UndoResult.Conflict -> confirmForce(entry)
                is UndoResult.Failed -> toast(
                    getString(R.string.history_undo_failed, result.message.orEmpty())
                )
            }
        }
    }

    private fun confirmForce(entry: SyncHistoryEntry) {
        customAlertDialog().apply {
            setTitle(getString(R.string.history_conflict_title))
            setMessage(getString(R.string.history_conflict_message))
            setPosButton(getString(R.string.history_undo_anyway)) { undo(entry, force = true) }
            setNegButton(getString(R.string.cancel))
            show()
        }
    }

    private fun confirmUndoAll() {
        val ids = entries.filter { it.matches(filter) && it.canUndo }.map { it.id }
        if (ids.isEmpty()) return
        customAlertDialog().apply {
            setTitle(getString(R.string.history_undo_all_title))
            setMessage(getString(R.string.history_undo_all_message, ids.size))
            setPosButton(getString(R.string.history_undo)) { undoAll(ids) }
            setNegButton(getString(R.string.cancel))
            show()
        }
    }

    private fun undoAll(ids: List<Long>) {
        binding.historyProgress.visibility = View.VISIBLE
        lifecycleScope.launch {
            val summary = withContext(Dispatchers.IO) { HistoryUndo.undoAll(ids) }
            binding.historyProgress.visibility = View.GONE
            toast(
                getString(
                    R.string.history_undo_all_done,
                    summary.done,
                    summary.conflicts,
                    summary.failed
                )
            )
        }
    }
}
