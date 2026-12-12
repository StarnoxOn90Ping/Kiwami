package nox.kiwami.connections.links

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import nox.kiwami.R
import nox.kiwami.databinding.ItemLinkCenterBinding
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

class LinkCenterAdapter(private val onClick: (LinkCenterRow) -> Unit) :
    RecyclerView.Adapter<LinkCenterAdapter.Holder>() {

    private var rows = emptyList<LinkCenterRow>()

    class Holder(val binding: ItemLinkCenterBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(newRows: List<LinkCenterRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemLinkCenterBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val context = holder.binding.root.context
        val link = row.link
        holder.binding.linkCenterItemTitle.text = link.anilistTitle?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.link_center_untitled, link.anilistId)
        holder.binding.linkCenterItemSub.text = link.remoteTitle?.let { "→ $it" }
            ?: context.getString(R.string.link_center_no_entry)
        holder.binding.linkCenterItemLight.render(
            LinkUiState.from(
                link = link,
                job = row.job,
                connected = true,
                syncEnabled = PrefManager.getVal<Boolean>(PrefName.MalSyncEnabled)
            )
        )
        holder.binding.root.setOnClickListener { onClick(row) }
    }

    override fun getItemCount() = rows.size
}
