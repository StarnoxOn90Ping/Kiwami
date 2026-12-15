package nox.kiwami.media

import nox.kiwami.connections.tracking.TrackerAccounts
import android.app.Dialog
import android.os.Bundle
import android.text.InputFilter.LengthFilter
import android.view.Gravity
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
        SheetMotion.expand(dialog)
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
                    SheetMotion.popInChildren(binding.mediaListLayout)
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
                    binding.mediaListVolumeProgressLayout.suffixText = " / ${volumeTotal ?: "?"}"
                    binding.mediaListVolumeProgressLayout.suffixTextView.updateLayoutParams {
                        height = ViewGroup.LayoutParams.MATCH_PARENT
                    }
                    binding.mediaListVolumeProgressLayout.suffixTextView.gravity = Gravity.CENTER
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
                    b.mediaListStartAction.setText(
                        if (start.date.year == null) R.string.editor_set_today else R.string.editor_change
                    )
                    b.mediaListEndAction.setText(
                        if (end.date.year == null) R.string.editor_set_today else R.string.editor_change
                    )
                }
                fun openPicker(picker: DatePickerFragment) {
                    tryWith(false) {
                        if (!picker.dialog.isShowing) picker.dialog.show()
                    }
                }
                binding.mediaListStartBox.setOnClickListener { openPicker(start) }
                binding.mediaListEndBox.setOnClickListener { openPicker(end) }
                binding.mediaListStartAction.setOnClickListener {
                    if (start.date.year == null) {
                        start.date = FuzzyDate().getToday()
                        refreshDates()
                    } else {
                        openPicker(start)
                    }
                }
                binding.mediaListEndAction.setOnClickListener {
                    if (end.date.year == null) {
                        end.date = FuzzyDate().getToday()
                        refreshDates()
                    } else {
                        openPicker(end)
                    }
                }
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
                        binding.mediaListProgress.setText(progressText)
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
                        binding.mediaListProgress.setText(progressText)
                    }
                }

                binding.mediaListPrivate.visibility =
                    if (TrackerAccounts.anilistConnected) View.VISIBLE else View.GONE
                binding.mediaListPrivate.isChecked = media?.isListPrivate ?: false
                binding.mediaListPrivate.setOnCheckedChangeListener { _, checked ->
                    media?.isListPrivate = checked
                }
                val removeList = PrefManager.getCustomVal<Set<String>>("removeList", emptySet())
                var remove: Boolean? = null
                binding.mediaListShow.isChecked = media?.id?.toString() in removeList
                binding.mediaListShow.setOnCheckedChangeListener { _, checked ->
                    remove = checked
                }
                media?.userRepeat?.apply {
                    binding.mediaListRewatch.setText(this.toString())
                }
                fun stepRewatch(delta: Int) {
                    val current = binding.mediaListRewatch.text.toString().toIntOrNull() ?: 0
                    binding.mediaListRewatch.setText((current + delta).coerceIn(0, 9999).toString())
                }
                binding.mediaListRewatchMinus.setOnClickListener { stepRewatch(-1) }
                binding.mediaListRewatchPlus.setOnClickListener { stepRewatch(1) }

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


                binding.mediaListSyncTargets.bind(media!!.id, scope)

                binding.mediaListSave.setOnClickListener {
                    val rewatchText = binding.mediaListRewatch.text?.toString()
                    val notesText = binding.mediaListNotes.text?.toString()
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (media != null) {
                                val progress =
                                    _binding?.mediaListProgress?.text.toString().toIntOrNull()
                                val scoreRaw = score?.times(10)?.roundToInt()
                                val progressVolumes =
                                    _binding?.mediaListVolumeProgress?.text.toString().toIntOrNull()
                                val status = statuses[selectedStatus]
                                val rewatch = rewatchText?.toIntOrNull()
                                val notes = notesText
                                val startD = start.date
                                val endD = end.date
                                TrackerHub.saveEntry(
                                    mediaID = media!!.id,
                                    progress = progress,
                                    progressVolumes = progressVolumes,
                                    score = scoreRaw,
                                    repeat = rewatch,
                                    notes = notes,
                                    status = status,
                                    private = media?.isListPrivate ?: false,
                                    startedAt = startD,
                                    completedAt = endD,
                                    customList = media?.inCustomListsOf?.mapNotNull { if (it.value) it.key else null },
                                    isAnime = media?.anime != null
                                )
                            }
                        }
                        if (remove == true) {
                            PrefManager.setCustomVal("removeList", removeList.plus(media!!.id.toString()))
                        } else if (remove == false) {
                            PrefManager.setCustomVal("removeList", removeList.minus(media!!.id.toString()))
                        }
                        Refresh.all()
                        snackString(getString(R.string.list_updated))
                        dismissAllowingStateLoss()
                    }
                }

                binding.mediaListDelete.setOnClickListener {
                    scope.launch {
                        media?.deleteFromList(scope, onSuccess = {
                            Refresh.all()
                            snackString(getString(R.string.deleted_from_list))
                            dismissAllowingStateLoss()
                        }, onError = { e ->
                            withContext(Dispatchers.Main) {
                                snackString(
                                    getString(
                                        R.string.delete_fail_reason, e.message
                                    )
                                )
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
