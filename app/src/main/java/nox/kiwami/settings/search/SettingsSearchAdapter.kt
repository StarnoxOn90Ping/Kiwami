package nox.kiwami.settings.search

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import nox.kiwami.settings.SettingsCardStyle
import androidx.recyclerview.widget.RecyclerView
import nox.kiwami.databinding.ItemSettingsSearchResultBinding
import nox.kiwami.setAnimation

class SettingsSearchAdapter(
    private var results: List<SearchableSetting>,
    private val onItemClick: ((SearchableSetting) -> Unit)? = null
) : RecyclerView.Adapter<SettingsSearchAdapter.SearchResultViewHolder>() {

    companion object {
        const val EXTRA_HIGHLIGHT_KEY = "extra_highlight_key"
    }

    inner class SearchResultViewHolder(val binding: ItemSettingsSearchResultBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SearchResultViewHolder {
        val binding = ItemSettingsSearchResultBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SearchResultViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SearchResultViewHolder, position: Int) {
        val item = results[position]
        val binding = holder.binding
        val context = binding.root.context

        setAnimation(context, binding.root)

        binding.searchResultTitle.text = item.title

        binding.searchResultBreadcrumbs.text = item.breadcrumbs.substringAfter(" > ", item.category)
        SettingsCardStyle.card(binding.root, position == 0, position == results.lastIndex, 18)

        binding.root.setOnClickListener {
            if (onItemClick != null) {
                onItemClick.invoke(item)
            } else {
                launchSetting(context, item)
            }
        }
    }

    override fun getItemCount(): Int = results.size

    fun updateResults(newResults: List<SearchableSetting>) {
        results = newResults
        notifyDataSetChanged()
    }

    private fun launchSetting(context: Context, item: SearchableSetting) {
        val intent = Intent(context, item.targetActivity).apply {
            putExtra(EXTRA_HIGHLIGHT_KEY, item.highlightKey)
            if (item.network) putExtra(nox.kiwami.settings.SettingsAddonActivity.NETWORK, true)
        }
        context.startActivity(intent)
    }
}
