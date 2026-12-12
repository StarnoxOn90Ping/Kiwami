package nox.kiwami.connections.listimport

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalResult
import nox.kiwami.databinding.ActivityImportWizardBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.customAlertDialog

class ImportWizardActivity : AppCompatActivity() {
    private lateinit var binding: ActivityImportWizardBinding
    private var comparison: ListComparison? = null
    private var plan: ImportPlan? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivityImportWizardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.importLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.importBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.importTestRun.text = getString(R.string.import_test_run, TEST_RUN_LIMIT)

        binding.importScan.setOnClickListener { scan() }
        binding.importApply.setOnClickListener { confirmApply() }
        binding.importPolicyGroup.setOnCheckedChangeListener { _, _ -> refreshPlan() }
        binding.importAddMissing.setOnCheckedChangeListener { _, _ -> refreshPlan() }
        binding.importTestRun.setOnCheckedChangeListener { _, _ -> refreshPlan() }

        if (!MalAuth.isLoggedIn || Anilist.userid == null) {
            binding.importStatus.setText(R.string.import_need_login)
            binding.importScan.isEnabled = false
        }
    }

    private fun setStatus(res: Int) = binding.importStatus.setText(res)

    private fun setBusy(value: Boolean, determinate: Boolean = false) {
        busy = value
        binding.importProgress.visibility = if (value) View.VISIBLE else View.GONE
        binding.importProgress.isIndeterminate = !determinate
        binding.importScan.isEnabled = !value
        binding.importApply.isEnabled = !value
    }

    private fun fail(message: String) {
        binding.importStatus.text = message
        setBusy(false)
    }

    private fun scan() {
        if (busy) return
        setBusy(true)
        binding.importSummaryCard.visibility = View.GONE
        binding.importOptionsCard.visibility = View.GONE
        binding.importApply.visibility = View.GONE
        lifecycleScope.launch {
            setStatus(R.string.import_loading_anilist)
            val aniAnime = withContext(Dispatchers.IO) { AnilistListLoader.load(true) }
            val aniManga = withContext(Dispatchers.IO) { AnilistListLoader.load(false) }
            if (aniAnime == null || aniManga == null) {
                fail(getString(R.string.import_error_anilist))
                return@launch
            }
            setStatus(R.string.import_loading_mal)
            val malAnime = withContext(Dispatchers.IO) { MalListLoader.load(true) }
            val malManga = withContext(Dispatchers.IO) { MalListLoader.load(false) }
            val malAnimeEntries = when (malAnime) {
                is MalResult.Success -> malAnime.value
                is MalResult.Failure -> {
                    fail(getString(R.string.import_error_mal, malAnime.code?.toString() ?: "network"))
                    return@launch
                }
            }
            val malMangaEntries = when (malManga) {
                is MalResult.Success -> malManga.value
                is MalResult.Failure -> {
                    fail(getString(R.string.import_error_mal, malManga.code?.toString() ?: "network"))
                    return@launch
                }
            }
            comparison = ListComparer.compare(
                aniAnime + aniManga,
                malAnimeEntries + malMangaEntries
            )
            setStatus(R.string.import_scanned)
            setBusy(false)
            binding.importScan.setText(R.string.import_scan_again)
            showSummary()
        }
    }

    private fun showSummary() {
        val result = comparison ?: return
        val newerAnilist = result.differing.count { it.newer == Newer.AniList }
        val newerMal = result.differing.count { it.newer == Newer.Mal }
        val unknown = result.differing.count { it.newer == Newer.Unknown }
        binding.importSummary.text = getString(
            R.string.import_summary,
            result.same.size,
            result.differing.size,
            newerAnilist,
            newerMal,
            unknown,
            result.onlyAnilist.size,
            result.onlyMal.size,
            result.noMalId.size
        )
        binding.importSummaryCard.visibility = View.VISIBLE
        binding.importOptionsCard.visibility = View.VISIBLE
        binding.importApply.visibility = View.VISIBLE
        refreshPlan()
    }

    private fun currentOptions(): ImportOptions {
        val policy = when (binding.importPolicyGroup.checkedRadioButtonId) {
            R.id.importPolicyAnilist -> ConflictPolicy.AniListWins
            R.id.importPolicySkip -> ConflictPolicy.Skip
            else -> ConflictPolicy.NewestWins
        }
        return ImportOptions(
            policy = policy,
            addMissing = binding.importAddMissing.isChecked,
            limit = if (binding.importTestRun.isChecked) TEST_RUN_LIMIT else null
        )
    }

    private fun refreshPlan() {
        val result = comparison ?: return
        val built = ListImportPlanner.build(result, currentOptions())
        plan = built
        var text = getString(R.string.import_plan, built.links.size, built.pushes.size)
        if (built.trimmed > 0) {
            text += " " + getString(R.string.import_plan_trimmed, built.trimmed)
        }
        binding.importPlan.text = text
        binding.importApply.isEnabled = !busy && (built.links.isNotEmpty() || built.pushes.isNotEmpty())
    }

    private fun confirmApply() {
        val current = plan ?: return
        if (busy) return
        customAlertDialog().apply {
            setTitle(getString(R.string.import_confirm_title))
            setMessage(
                getString(R.string.import_confirm_message, current.links.size, current.pushes.size)
            )
            setPosButton(getString(R.string.import_apply)) { ensureSyncThenApply(current) }
            setNegButton(getString(R.string.cancel))
            show()
        }
    }

    private fun ensureSyncThenApply(current: ImportPlan) {
        if (PrefManager.getVal<Boolean>(PrefName.MalSyncEnabled) || current.pushes.isEmpty()) {
            applyPlan(current)
            return
        }
        customAlertDialog().apply {
            setTitle(getString(R.string.import_sync_off_title))
            setMessage(getString(R.string.import_sync_off_message))
            setPosButton(getString(R.string.import_sync_turn_on)) {
                PrefManager.setVal(PrefName.MalSyncEnabled, true)
                applyPlan(current)
            }
            setNegButton(getString(R.string.import_sync_leave_off)) { applyPlan(current) }
            show()
        }
    }

    private fun applyPlan(current: ImportPlan) {
        setBusy(true, determinate = true)
        setStatus(R.string.import_applying)
        binding.importProgress.max = current.links.size + current.pushes.size
        binding.importProgress.progress = 0
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                ListImportApplier.apply(current) { done, _ ->
                    binding.importProgress.post { binding.importProgress.progress = done }
                }
            }
            setBusy(false)
            binding.importStatus.text = getString(R.string.import_done, result.links, result.queued)
            binding.importApply.isEnabled = false
        }
    }

    companion object {
        private const val TEST_RUN_LIMIT = 10
    }
}
