package nox.kiwami.changelog

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.RecyclerView
import nox.kiwami.R
import nox.kiwami.buildMarkwon
import nox.kiwami.databinding.ItemChangelogBinding

class ChangelogAdapter(
    private val context: Context,
    private val releases: List<ChangelogRelease>,
    private val installed: String,
    initiallyExpanded: String?
) : RecyclerView.Adapter<ChangelogAdapter.ViewHolder>() {

    private val expanded = mutableSetOf<String>().apply { initiallyExpanded?.let { add(it) } }
    private val markwon by lazy { buildMarkwon(context, false) }

    inner class ViewHolder(val binding: ItemChangelogBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemChangelogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun getItemCount() = releases.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val release = releases[position]
        val b = holder.binding

        b.itemChangelogTitle.text = context.getString(R.string.changelog_release_title, release.version)
        b.badgeLatest.visibility = if (position == 0) View.VISIBLE else View.GONE
        b.badgeInstalled.visibility = if (release.version == installed) View.VISIBLE else View.GONE
        b.badgePrerelease.visibility = if (release.prerelease) View.VISIBLE else View.GONE

        val hasSummary = release.summary.isNotBlank()
        b.itemChangelogSummary.visibility = if (hasSummary) View.VISIBLE else View.GONE
        if (hasSummary) {
            markwon.setMarkdown(b.itemChangelogSummary, release.summary)
            b.itemChangelogSummary.textSize = 13f
        }

        val canExpand = release.sections.isNotEmpty()
        b.itemChangelogMore.visibility = if (canExpand) View.VISIBLE else View.GONE
        showSections(holder, release, release.tag in expanded)

        b.itemChangelogMore.setOnClickListener {
            if (!expanded.remove(release.tag)) expanded.add(release.tag)
            showSections(holder, release, release.tag in expanded)
        }
    }

    private fun showSections(holder: ViewHolder, release: ChangelogRelease, open: Boolean) {
        val b = holder.binding
        b.itemChangelogMore.setText(if (open) R.string.changelog_see_less else R.string.changelog_see_more)
        b.itemChangelogSections.removeAllViews()
        b.itemChangelogSections.visibility = if (open) View.VISIBLE else View.GONE
        if (!open) return

        release.sections.forEachIndexed { index, section ->
            val body = TextView(context).apply {
                markwon.setMarkdown(this, section.items.joinToString("\n") { "- $it" })
                textSize = 12.5f
                alpha = 0.7f
                visibility = if (index == 0) View.VISIBLE else View.GONE
            }
            val header = TextView(context).apply {
                typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
                textSize = 14f
                setPadding(0, 28, 0, 28)
                text = headerText(section, body.visibility == View.VISIBLE)
                setOnClickListener {
                    val show = body.visibility != View.VISIBLE
                    body.visibility = if (show) View.VISIBLE else View.GONE
                    text = headerText(section, show)
                }
            }
            b.itemChangelogSections.addView(header)
            b.itemChangelogSections.addView(body)
        }
    }

    private fun headerText(section: ChangelogSection, open: Boolean): String =
        "${section.title} (${section.items.size})  ${if (open) "–" else "+"}"
}
