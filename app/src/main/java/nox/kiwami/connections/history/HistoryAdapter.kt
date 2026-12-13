package nox.kiwami.connections.history

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import nox.kiwami.R
import nox.kiwami.connections.sync.SyncOrigin
import nox.kiwami.databinding.ItemSyncHistoryBinding

class HistoryAdapter(private val onUndo: (SyncHistoryEntry) -> Unit) :
    RecyclerView.Adapter<HistoryAdapter.Holder>() {

    private var entries = emptyList<SyncHistoryEntry>()

    class Holder(val binding: ItemSyncHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(newEntries: List<SyncHistoryEntry>) {
        entries = newEntries
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemSyncHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        val context = holder.binding.root.context
        val b = holder.binding
        b.historyItemTitle.text = entry.title?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.history_untitled, entry.remoteId)
        b.historyItemDiff.text = HistoryDiff.describe(entry)
        val time = DateUtils.getRelativeTimeSpanString(
            entry.createdAt,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS
        )
        val origin = context.getString(
            if (entry.origin == SyncOrigin.Import) R.string.history_origin_import
            else R.string.history_origin_sync
        )
        b.historyItemMeta.text = "$origin • $time"
        when {
            entry.undone -> {
                b.historyItemUndo.visibility = View.GONE
                b.historyItemState.visibility = View.VISIBLE
                b.historyItemState.setText(R.string.history_state_undone)
            }

            !entry.undoable -> {
                b.historyItemUndo.visibility = View.GONE
                b.historyItemState.visibility = View.VISIBLE
                b.historyItemState.setText(R.string.history_state_not_undoable)
            }

            else -> {
                b.historyItemUndo.visibility = View.VISIBLE
                b.historyItemState.visibility = View.GONE
                b.historyItemUndo.setOnClickListener { onUndo(entry) }
            }
        }
    }

    override fun getItemCount() = entries.size
}
