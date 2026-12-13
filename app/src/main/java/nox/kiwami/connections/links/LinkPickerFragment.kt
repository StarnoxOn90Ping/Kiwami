package nox.kiwami.connections.links

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.connections.tracking.MalTracker
import nox.kiwami.databinding.BottomSheetLinkPickerBinding
import nox.kiwami.databinding.ItemLinkCandidateBinding
import nox.kiwami.loadImage
import nox.kiwami.media.SheetMotion
import nox.kiwami.navBarHeight
import nox.kiwami.snackString

class LinkPickerFragment : BottomSheetDialogFragment() {
    private var anilistId = 0
    private var isAnime = true
    private var initialQuery = ""
    private var sourceCover = ""
    private var searchJob: Job? = null

    private var _binding: BottomSheetLinkPickerBinding? = null
    private val binding get() = _binding!!

    private val adapter = CandidateAdapter { pick(it) }

    private data class Row(
        val remoteId: Int,
        val title: String,
        val meta: String,
        val cover: String? = null
    )

    companion object {
        fun newInstance(anilistId: Int, isAnime: Boolean, title: String, cover: String = "") =
            LinkPickerFragment().apply {
                arguments = Bundle().apply {
                    putInt("anilistId", anilistId)
                    putBoolean("isAnime", isAnime)
                    putString("title", title)
                    putString("cover", cover)
                }
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            anilistId = it.getInt("anilistId")
            isAnime = it.getBoolean("isAnime", true)
            initialQuery = it.getString("title").orEmpty()
            sourceCover = it.getString("cover").orEmpty()
        }
    }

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
        _binding = BottomSheetLinkPickerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.linkPickerContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin += navBarHeight
        }
        binding.linkPickerList.layoutManager = LinearLayoutManager(requireContext())
        binding.linkPickerList.adapter = adapter
        binding.linkPickerInput.setText(initialQuery)
        binding.linkPickerInput.doAfterTextChanged { schedule(it?.toString().orEmpty(), 500L) }
        showSource()
        schedule(initialQuery, 0L)
    }

    private fun showSource() {
        viewLifecycleOwner.lifecycleScope.launch {
            var cover = sourceCover
            var name = initialQuery
            if (cover.isBlank()) {
                val subject = withContext(Dispatchers.IO) { LinkSubjectLoader.load(anilistId) }
                cover = subject?.cover.orEmpty()
                if (name.isBlank()) name = subject?.titles?.firstOrNull().orEmpty()
            }
            val current = _binding ?: return@launch
            if (name.isBlank() && cover.isBlank()) return@launch
            current.linkPickerSource.visibility = View.VISIBLE
            current.linkPickerSourceTitle.text = name
            current.linkPickerSourceCover.loadImage(cover.takeIf { it.isNotBlank() })
        }
    }

    override fun onDestroyView() {
        searchJob?.cancel()
        _binding = null
        super.onDestroyView()
    }

    private fun schedule(query: String, wait: Long) {
        searchJob?.cancel()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(wait)
            load(query)
        }
    }

    private suspend fun load(query: String) {
        binding.linkPickerProgress.visibility = View.VISIBLE
        binding.linkPickerEmpty.visibility = View.GONE
        val directId = TrackerLinks.parseRemoteId(MalTracker.id, query)
        val found = withContext(Dispatchers.IO) {
            TrackerLinks.candidates(MalTracker.id, query, isAnime)
        }
        binding.linkPickerProgress.visibility = View.GONE
        if (found == null) {
            snackString(getString(R.string.link_picker_error))
        }
        val rows = mutableListOf<Row>()
        if (directId != null) {
            rows += Row(
                directId,
                getString(R.string.link_picker_by_id) + " $directId",
                getString(R.string.link_picker_by_id_meta)
            )
        }
        found?.forEach { rows += Row(it.remoteId, it.title, describe(it), it.cover) }
        adapter.submit(rows)
        binding.linkPickerEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun describe(candidate: LinkCandidate): String {
        val count = candidate.count?.let { if (isAnime) "$it eps" else "$it ch" }
        return listOfNotNull(
            candidate.mediaType?.uppercase(),
            candidate.year?.toString(),
            count
        ).joinToString(" • ")
    }

    private fun pick(row: Row) {
        binding.linkPickerProgress.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            val linked = withContext(Dispatchers.IO) {
                LinkActions.linkTo(anilistId, isAnime, row.remoteId, initialQuery)
            }
            if (linked) {
                dismiss()
            } else {
                binding.linkPickerProgress.visibility = View.GONE
                snackString(getString(R.string.link_picker_failed))
            }
        }
    }

    private class CandidateAdapter(private val onPick: (Row) -> Unit) :
        RecyclerView.Adapter<CandidateAdapter.Holder>() {

        private var rows = emptyList<Row>()

        class Holder(val binding: ItemLinkCandidateBinding) : RecyclerView.ViewHolder(binding.root)

        fun submit(newRows: List<Row>) {
            rows = newRows
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
            ItemLinkCandidateBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            holder.binding.linkCandidateTitle.text = row.title
            holder.binding.linkCandidateMeta.text = row.meta
            val cover = holder.binding.linkCandidateCover
            if (row.cover.isNullOrBlank()) cover.setImageDrawable(null) else cover.loadImage(row.cover)
            holder.binding.root.setOnClickListener { onPick(row) }
        }

        override fun getItemCount() = rows.size
    }
}
