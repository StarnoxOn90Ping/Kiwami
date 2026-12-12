package nox.kiwami.connections.links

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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.databinding.ActivityLinkCenterBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class LinkCenterActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLinkCenterBinding
    private val adapter = LinkCenterAdapter { openSheet(it) }
    private val chipIds = LinkedHashMap<LinkFilter, Int>()
    private var rows = emptyList<LinkCenterRow>()
    private var filter = LinkFilter.All

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivityLinkCenterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.linkCenterLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.linkCenterBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }

        binding.linkCenterList.layoutManager = LinearLayoutManager(this)
        binding.linkCenterList.adapter = adapter
        setupChips()
        binding.linkCenterConfirmAll.setOnClickListener { confirmAll() }
        binding.linkCenterRecheck.setOnClickListener { recheck() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    TrackerLinks.observeAll(MalTracker.id),
                    SyncQueue.observe(MalTracker.id)
                ) { links, jobs ->
                    val byId = jobs.associateBy { it.anilistId }
                    links.map { LinkCenterRow(it, byId[it.anilistId]) }
                }.collect {
                    rows = it
                    render()
                }
            }
        }
    }

    private fun setupChips() {
        LinkFilter.values().forEach { f ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                isCheckable = true
                isChecked = f == filter
                text = chipLabel(f, 0)
            }
            chipIds[f] = chip.id
            binding.linkCenterChips.addView(chip)
        }
        binding.linkCenterChips.setOnCheckedStateChangeListener { _, ids ->
            val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            filter = chipIds.entries.first { it.value == id }.key
            render()
        }
    }

    private fun chipLabel(f: LinkFilter, count: Int): String {
        val name = getString(
            when (f) {
                LinkFilter.All -> R.string.link_filter_all
                LinkFilter.Review -> R.string.link_filter_review
                LinkFilter.NoMatch -> R.string.link_filter_no_match
                LinkFilter.Skipped -> R.string.link_filter_skipped
                LinkFilter.Failed -> R.string.link_filter_failed
            }
        )
        return "$name ($count)"
    }

    private fun render() {
        LinkFilter.values().forEach { f ->
            val chip = binding.linkCenterChips.findViewById<Chip>(chipIds.getValue(f))
            chip.text = chipLabel(f, rows.count { it.matches(f) })
        }
        val shown = rows.filter { it.matches(filter) }
        adapter.submit(shown)
        binding.linkCenterEmpty.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        binding.linkCenterConfirmAll.isEnabled = rows.any { it.canConfirmInBulk }
        binding.linkCenterRecheck.isEnabled = rows.any { it.isUnsettled }
    }

    private fun openSheet(row: LinkCenterRow) {
        LinkSheetFragment.newInstance(
            row.link.anilistId,
            row.link.isAnime,
            row.link.anilistTitle.orEmpty()
        ).show(supportFragmentManager, "link_sheet")
    }

    private fun confirmAll() {
        val count = rows.count { it.canConfirmInBulk }
        if (count == 0) {
            toast(R.string.link_center_confirm_none)
            return
        }
        customAlertDialog().apply {
            setTitle(getString(R.string.link_center_confirm_title))
            setMessage(getString(R.string.link_center_confirm_message, count))
            setPosButton(getString(R.string.link_center_confirm_button)) {
                runBusy { getString(R.string.link_center_done_confirm, LinkActions.confirmAllIdBacked()) }
            }
            setNegButton(getString(R.string.cancel))
            show()
        }
    }

    private fun recheck() {
        val count = rows.count { it.isUnsettled }
        if (count == 0) {
            toast(R.string.link_center_recheck_none)
            return
        }
        customAlertDialog().apply {
            setTitle(getString(R.string.link_center_recheck_title))
            setMessage(
                getString(
                    R.string.link_center_recheck_message,
                    minOf(count, LinkActions.RECHECK_LIMIT),
                    count
                )
            )
            setPosButton(getString(R.string.link_center_recheck_button)) {
                runBusy { getString(R.string.link_center_done_recheck, LinkActions.recheckUnsettled()) }
            }
            setNegButton(getString(R.string.cancel))
            show()
        }
    }

    private fun runBusy(work: suspend () -> String) {
        binding.linkCenterProgress.visibility = View.VISIBLE
        lifecycleScope.launch {
            val message = withContext(Dispatchers.IO) { work() }
            binding.linkCenterProgress.visibility = View.GONE
            toast(message)
        }
    }
}
