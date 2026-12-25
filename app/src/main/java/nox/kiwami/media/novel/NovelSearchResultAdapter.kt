package nox.kiwami.media.novel

import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import nox.kiwami.loadImage
import nox.kiwami.media.NovelCard
import nox.kiwami.parsers.ShowResponse
import nox.kiwami.ui.theme.KiwamiTheme

class NovelSearchResultAdapter(
    private val results: List<ShowResponse>,
    private val onClick: (ShowResponse) -> Unit
) : RecyclerView.Adapter<NovelSearchResultAdapter.ViewHolder>() {

    inner class ViewHolder(root: ComposeView) : RecyclerView.ViewHolder(root) {
        val cover = ImageView(root.context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        var title by mutableStateOf("")
        var expanded by mutableStateOf(false)

        init {
            root.setContent {
                KiwamiTheme {
                    NovelCard(title, cover, expanded, Modifier.combinedClickable(
                        onLongClick = { expanded = !expanded },
                        onClick = {
                            val adapter = bindingAdapter as? NovelSearchResultAdapter
                            if (adapter != null) adapter.results.getOrNull(bindingAdapterPosition)?.let { adapter.onClick(it) }
                        }
                    ))
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = results[position]
        holder.title = item.name
        holder.expanded = false
        Glide.with(holder.itemView.context).clear(holder.cover)
        holder.cover.setImageDrawable(null)
        holder.cover.loadImage(item.coverUrl, 200)
    }

    override fun onViewRecycled(holder: ViewHolder) {
        Glide.with(holder.itemView.context.applicationContext).clear(holder.cover)
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = results.size
}
