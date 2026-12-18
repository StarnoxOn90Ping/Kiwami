package nox.kiwami.media

import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import nox.kiwami.connections.tracking.TrackerAccounts
import android.app.Dialog
import nox.kiwami.connections.tracking.PrimaryTracker
import nox.kiwami.connections.mal.MalResult
import nox.kiwami.connections.mal.MalMapper
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.links.TrackerLinks
import nox.kiwami.connections.mal.MalApi
import nox.kiwami.connections.sync.SyncQueue
import nox.kiwami.connections.tracking.MalTracker
import androidx.core.view.isVisible
import android.os.Bundle
import android.text.InputFilter.LengthFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.DatePickerFragment
import nox.kiwami.InputFilterMinMax
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.connections.anilist.api.FuzzyDate
import nox.kiwami.connections.tracking.TrackerHub
import nox.kiwami.databinding.BottomSheetMediaListBinding
import nox.kiwami.navBarHeight
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.snackString
import nox.kiwami.tryWith
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt


class MediaListDialogFragment : BottomSheetDialogFragment() {

    private var introPlayed = false

    private var _binding: BottomSheetMediaListBinding? = null
    private val binding get() = _binding!!

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        if (dialog is BottomSheetDialog) {
            dialog.behavior.peekHeight = (resources.displayMetrics.heightPixels * 0.6f).toInt()
            dialog.behavior.state = BottomSheetBehavior.STATE_COLLAPSED
        }
        return dialog
    }

    override fun onStart() {
        super.onStart()
        SheetMotion.style(dialog)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetMediaListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.mediaListContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin += navBarHeight }
        var media: Media?
        val model: MediaDetailsViewModel by activityViewModels()
        val scope = viewLifecycleOwner.lifecycleScope

        model.getMedia().observe(this) { it ->
            media = it
            if (media != null) {
                binding.mediaListProgressBar.visibility = View.GONE
                binding.mediaListLayout.visibility = View.VISIBLE
                if (!introPlayed) {
                    introPlayed = true
                    binding.mediaListLayout.post {
                        _binding?.let {
                            EditorMotion.enter(it.mediaListLayout)
                            EditorMotion.bounce(it.mediaListLayout)
                        }
                    }
                }

                val statuses: Array<String> = resources.getStringArray(R.array.status)
                val statusStrings =
                    if (media?.manga == null) resources.getStringArray(R.array.status_anime) else resources.getStringArray(
                        R.array.status_manga
                    )
                var selectedStatus =
                    if (media!!.userStatus != null) statuses.indexOf(media!!.userStatus).coerceAtLeast(0) else 0
                var pills: PillRow? = null
                fun setStatus(index: Int) {
                    selectedStatus = index
                    pills?.select(index)
                }

                var total: Int? = null
                binding.mediaListProgress.setText(if (media!!.userProgress != null) media!!.userProgress.toString() else "")
                if (media!!.anime != null) if (media!!.anime!!.totalEpisodes != null) {
                    total = media!!.anime!!.totalEpisodes!!;
                    binding.mediaListProgress.filters =
                        arrayOf(
                            InputFilterMinMax(0.0, total.toDouble(), onMax = { setStatus(2) }),
                            LengthFilter(total.toString().length)
                        )
                } else if (media!!.manga != null) if (media!!.manga!!.totalChapters != null) {
                    total = media!!.manga!!.totalChapters!!;
                    binding.mediaListProgress.filters =
                        arrayOf(
                            InputFilterMinMax(0.0, total.toDouble(), onMax = { setStatus(2) }),
                            LengthFilter(total.toString().length)
                        )
                }
                binding.mediaListProgressTotal.text = " / ${total ?: '?'}"
                fun refreshIndicator() {
                    val current = binding.mediaListProgress.text.toString().toIntOrNull() ?: 0
                    val max = total ?: 0
                    binding.mediaListProgressIndicator.progress =
                        if (max > 0) (current * 100 / max).coerceIn(0, 100) else 0
                }
                binding.mediaListProgress.doAfterTextChanged { refreshIndicator() }
                refreshIndicator()

                val volumeTotal = media?.manga?.totalVolumes
                if (media?.manga != null) {
                    binding.mediaListVolumeProgressLayout.visibility = View.VISIBLE
                    binding.mediaListVolumeProgress.setText(
                        media?.userProgressVolumes?.toString() ?: ""
                    )
                    if (volumeTotal != null) {
                        binding.mediaListVolumeProgress.filters = arrayOf(
                            InputFilterMinMax(0.0, volumeTotal.toDouble()),
                            LengthFilter(volumeTotal.toString().length)
                        )
                    }
                    binding.mediaListVolumeProgressTotal.text = " / ${volumeTotal ?: '?'}"
                    binding.mediaListVolumeIncrement.setOnClickListener {
                        val init = binding.mediaListVolumeProgress.text.toString().toIntOrNull() ?: 0
                        if (init < (volumeTotal ?: 5000)) {
                            val volumeText = "${init + 1}"
                            EditorMotion.roll(binding.mediaListVolumeProgress, 1) {
                                binding.mediaListVolumeProgress.setText(volumeText)
                            }
                        }
                    }
                    binding.mediaListVolumeDecrement.setOnClickListener {
                        val init = binding.mediaListVolumeProgress.text.toString().toIntOrNull() ?: 0
                        if (init > 0) {
                            val volumeText = "${init - 1}"
                            EditorMotion.roll(binding.mediaListVolumeProgress, -1) {
                                binding.mediaListVolumeProgress.setText(volumeText)
                            }
                        }
                    }
                } else {
                    binding.mediaListVolumeProgressLayout.visibility = View.GONE
                }

                var score: Double? = if (media!!.userScore != 0) media!!.userScore.div(10.0) else null
                fun showScoreValue() {
                    binding.mediaListScoreValue.text = score?.let {
                        getString(
                            R.string.editor_score_value,
                            if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
                        )
                    } ?: ""
                }
                val scoreStrip = ScoreStrip(binding.mediaListScoreStrip) {
                    score = it
                    showScoreValue()
                }
                scoreStrip.show(score)
                showScoreValue()

                val start = DatePickerFragment(requireActivity(), media!!.userStartedAt)
                val end = DatePickerFragment(requireActivity(), media!!.userCompletedAt)
                val notSet = getString(R.string.editor_not_set)
                fun refreshDates() {
                    val b = _binding ?: return
                    b.mediaListStart.text = start.date.toStringOrEmpty().ifEmpty { notSet }
                    b.mediaListEnd.text = end.date.toStringOrEmpty().ifEmpty { notSet }
                }
                fun openPicker(picker: DatePickerFragment) {
                    tryWith(false) {
                        if (!picker.dialog.isShowing) picker.dialog.show()
                    }
                }
                binding.mediaListStartBox.setOnClickListener { openPicker(start) }
                binding.mediaListEndBox.setOnClickListener { openPicker(end) }
                start.dialog.setOnDismissListener { refreshDates() }
                end.dialog.setOnDismissListener { refreshDates() }
                refreshDates()

                var startBackupDate: FuzzyDate? = null
                var endBackupDate: FuzzyDate? = null
                var progressBackup: String? = null

                fun onComplete() {
                    if (total != null) binding.mediaListProgress.setText(total.toString())
                    if (volumeTotal != null) {
                        binding.mediaListVolumeProgress.setText(volumeTotal.toString())
                    }
                    if (start.date.year == null) start.date = FuzzyDate().getToday()
                    end.date = FuzzyDate().getToday()
                    refreshDates()
                }

                pills = PillRow(
                    binding.mediaListStatusPills,
                    statusStrings.map { it.lowercase().replaceFirstChar(Char::uppercase) }
                ) { i ->
                    selectedStatus = i
                    if (i == 2 && total != null) {
                        startBackupDate = start.date
                        endBackupDate = end.date
                        progressBackup = binding.mediaListProgress.text.toString()
                        onComplete()
                    } else {
                        if (progressBackup != null) binding.mediaListProgress.setText(progressBackup)
                        startBackupDate?.let { start.date = it }
                        endBackupDate?.let { end.date = it }
                        refreshDates()
                    }
                }
                pills?.select(selectedStatus)

                binding.mediaListIncrement.setOnClickListener {
                    if (selectedStatus == 0) setStatus(1)
                    val init =
                        if (binding.mediaListProgress.text.toString() != "") binding.mediaListProgress.text.toString()
                            .toInt() else 0
                    if (init < (total ?: 5000)) {
                        val progressText = "${init + 1}"
                        EditorMotion.roll(binding.mediaListProgress, 1) {
                            binding.mediaListProgress.setText(progressText)
                        }
                    }
                    if (total != null && init + 1 == total) {
                        setStatus(2)
                        onComplete()
                    }
                }

                binding.mediaListDecrement.setOnClickListener {
                    val init =
                        if (binding.mediaListProgress.text.toString() != "") binding.mediaListProgress.text.toString()
                            .toInt() else 0
                    if (init > 0) {
                        val progressText = "${init - 1}"
                        EditorMotion.roll(binding.mediaListProgress, -1) {
                            binding.mediaListProgress.setText(progressText)
                        }
                    }
                }

                binding.mediaListPrivateRow.visibility =
                    if (TrackerAccounts.anilistConnected) View.VISIBLE else View.GONE
                PillToggle(binding.mediaListPrivate, media?.isListPrivate ?: false) { checked ->
                    media?.isListPrivate = checked
                }
                val removeList = PrefManager.getCustomVal<Set<String>>("removeList", emptySet())
                var remove: Boolean? = null
                PillToggle(binding.mediaListShow, media?.id?.toString() in removeList) { checked ->
                    remove = checked
                }
                media?.userRepeat?.apply {
                    binding.mediaListRewatch.setText(this.toString())
                }
                fun stepRewatch(delta: Int) {
                    val current = binding.mediaListRewatch.text.toString().toIntOrNull() ?: 0
                    val next = (current + delta).coerceIn(0, 9999)
                    if (next == current) return
                    EditorMotion.roll(binding.mediaListRewatch, delta) {
                        binding.mediaListRewatch.setText(next.toString())
                    }
                }
                binding.mediaListRewatchPlus.setOnClickListener { stepRewatch(1) }
                binding.mediaListRewatchMinus.setOnClickListener { stepRewatch(-1) }

                media?.notes?.apply {
                    binding.mediaListNotes.setText(this)
                }

                if (media?.inCustomListsOf?.isEmpty() != false)
                    binding.mediaListAddCustomList.apply {
                        (parent as? ViewGroup)?.removeView(this)
                    }

                media?.inCustomListsOf?.forEach {
                    MaterialSwitch(requireContext()).apply {
                        isChecked = it.value
                        text = it.key
                        setOnCheckedChangeListener { _, isChecked ->
                            media?.inCustomListsOf?.put(it.key, isChecked)
                        }
                        binding.mediaListCustomListContainer.addView(this)
                    }
                }


                fun read() = EditorEntry(
                    selectedStatus,
                    binding.mediaListProgress.text.toString().toIntOrNull(),
                    binding.mediaListVolumeProgress.text.toString().toIntOrNull(),
                    score,
                    binding.mediaListRewatch.text.toString().toIntOrNull(),
                    binding.mediaListNotes.text.toString(),
                    start.date,
                    end.date
                )
                fun show(entry: EditorEntry) {
                    progressBackup = null
                    startBackupDate = null
                    endBackupDate = null
                    binding.mediaListProgress.setText(entry.progress?.toString() ?: "")
                    binding.mediaListVolumeProgress.setText(entry.volumes?.toString() ?: "")
                    setStatus(entry.status)
                    score = entry.score
                    scoreStrip.show(score)
                    showScoreValue()
                    binding.mediaListRewatch.setText(entry.repeat?.toString() ?: "")
                    binding.mediaListNotes.setText(entry.notes)
                    start.date = entry.start
                    end.date = entry.end
                    refreshDates()
                }

                var anilist = read()
                var mal: EditorEntry? = null
                val openedAnilist = anilist
                var openedMal: EditorEntry? = null
                var shown = anilist
                var tab = 0
                var malId: Int? = null
                fun commit() {
                    val now = read()
                    if (tab != 2) anilist = anilist.withChanges(shown, now)
                    if (tab != 1) mal = mal?.withChanges(shown, now)
                }
                fun open(next: Int) {
                    tab = next
                    show(if (tab == 2) mal ?: anilist else anilist)
                    shown = read()
                    binding.mediaListPrivateRow.isVisible = tab != 2 && TrackerAccounts.anilistConnected
                    binding.mediaListSave.text = getString(
                        if (tab == 0) R.string.save else if (tab == 1) R.string.editor_save_al else R.string.editor_save_mal
                    )
                }
                binding.mediaListTracker.onPick = { next ->
                    if (next != tab) {
                        val direction = if (Math.floorMod(next - tab, 3) == 1) 1 else -1
                        commit()
                        open(next)
                        EditorMotion.slide(binding.mediaListLayout, binding.mediaListTracker, direction)
                        PrefManager.setCustomVal("editorTracker", next)
                    }
                }

                if (TrackerAccounts.primary != PrimaryTracker.Mal && TrackerAccounts.anilistConnected && MalAuth.isLoggedIn) {
                    val item = media!!
                    fun setLoading(loading: Boolean) {
                        binding.mediaListSave.isClickable = !loading
                        binding.mediaListDelete.isClickable = !loading
                    }
                    setLoading(true)
                    scope.launch {
                        val id = withContext(Dispatchers.IO) {
                            TrackerLinks.remoteIdFor(MalTracker.id, item.id, item.idMAL)
                        }
                        if (_binding == null) return@launch
                        if (id == null) {
                            setLoading(false)
                            return@launch
                        }
                        binding.mediaListTracker.isVisible = true
                        binding.mediaListTracker.selected = PrefManager.getCustomVal("editorTracker", 0)
                        val result = withContext(Dispatchers.IO) { MalApi.getMedia(id, item.anime != null) }
                        if (_binding == null) return@launch
                        setLoading(false)
                        if (result !is MalResult.Success) {
                            binding.mediaListTracker.selected = 0
                            binding.mediaListTracker.isEnabled = false
                            return@launch
                        }
                        val entry = result.value.myListStatus
                        val isAnime = item.anime != null
                        val repeating = entry?.let { if (isAnime) it.isRewatching else it.isRereading } ?: false
                        malId = id
                        mal = if (entry == null) read() else EditorEntry(
                            statuses.indexOf(MalMapper.statusFromMal(entry.status, repeating)).coerceAtLeast(0),
                            if (isAnime) entry.episodesWatched else entry.chaptersRead,
                            entry.volumesRead,
                            MalMapper.scoreFromMal(entry.score)?.div(10.0),
                            if (isAnime) entry.timesRewatched else entry.timesReread,
                            entry.comments ?: anilist.notes,
                            MalMapper.dateFromMal(entry.startDate) ?: FuzzyDate(),
                            MalMapper.dateFromMal(entry.finishDate) ?: FuzzyDate()
                        )
                        openedMal = mal
                        anilist = read()
                        shown = anilist
                        val saved = PrefManager.getCustomVal("editorTracker", 0)
                        binding.mediaListTracker.selected = saved
                        open(saved)
                    }
                }

                binding.mediaListSave.setOnClickListener {
                    commit()
                    val item = media ?: return@setOnClickListener
                    val targets = when {
                        mal == null -> listOf(null to anilist)
                        tab == 1 -> listOf("anilist" to anilist)
                        tab == 2 -> listOf("mal" to mal!!)
                        else -> listOf("anilist" to anilist, "mal" to mal!!, "local" to anilist)
                    }
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            targets.forEach { (only, entry) ->
                                val opened = if (only == "mal") openedMal else openedAnilist
                                TrackerHub.saveEntry(
                                    mediaID = item.id,
                                    progress = entry.progress,
                                    progressVolumes = entry.volumes,
                                    score = entry.score?.times(10)?.roundToInt(),
                                    repeat = entry.repeat,
                                    notes = entry.notes,
                                    status = statuses[entry.status],
                                    private = item.isListPrivate,
                                    startedAt = entry.start.takeIf { it.year != null || opened?.start?.year != null },
                                    completedAt = entry.end.takeIf { it.year != null || opened?.end?.year != null },
                                    customList = item.inCustomListsOf?.mapNotNull { if (it.value) it.key else null },
                                    isAnime = item.anime != null,
                                    only = only
                                )
                            }
                        }
                        if (remove == true) {
                            PrefManager.setCustomVal("removeList", removeList.plus(item.id.toString()))
                        } else if (remove == false) {
                            PrefManager.setCustomVal("removeList", removeList.minus(item.id.toString()))
                        }
                        Refresh.all()
                        snackString(getString(R.string.list_updated))
                        dismissAllowingStateLoss()
                    }
                }

                binding.mediaListDelete.setOnClickListener {
                    scope.launch {
                        val remoteId = malId
                        if (remoteId != null && tab != 1) {
                            val result = withContext(Dispatchers.IO) {
                                media?.let { SyncQueue.discard(MalTracker.id, it.id) }
                                MalApi.deleteEntry(remoteId, media?.anime != null)
                            }
                            if (result is MalResult.Failure) {
                                snackString(getString(R.string.delete_fail_reason, result.message))
                                return@launch
                            }
                            if (tab == 2) {
                                Refresh.all()
                                snackString(getString(R.string.deleted_from_list))
                                dismissAllowingStateLoss()
                                return@launch
                            }
                        }
                        media?.deleteFromList(scope, includeMal = tab == 0 && remoteId == null, onSuccess = {
                            Refresh.all()
                            snackString(getString(R.string.deleted_from_list))
                            dismissAllowingStateLoss()
                        }, onError = { e ->
                            withContext(Dispatchers.Main) {
                                snackString(getString(R.string.delete_fail_reason, e.message))
                            }
                        }, onNotFound = {
                            snackString(getString(R.string.no_list_id))
                        })
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
