package nox.kiwami.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsAnimeBinding
import nox.kiwami.download.DownloadsManager
import nox.kiwami.initActivity
import nox.kiwami.media.MediaType
import nox.kiwami.media.anime.ExternalPlayer
import nox.kiwami.media.anime.ExternalPlayerLauncher
import nox.kiwami.navBarHeight
import nox.kiwami.restartApp
import nox.kiwami.settings.definition.AnimeDefinitions
import nox.kiwami.settings.definition.SettingRows
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class SettingsAnimeActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsAnimeBinding
    private fun externalPlayerSummary(context: Context): String {
        val player = ExternalPlayerLauncher.selected()
        return context.getString(
            R.string.external_player_summary,
            player?.displayName ?: context.getString(R.string.external_player_off)
        )
    }

    private fun showExternalPlayerDialog(context: Context, onChanged: () -> Unit) {
        val players = ExternalPlayer.entries
        val names = (listOf(context.getString(R.string.external_player_off)) +
                players.map { it.displayName }).toTypedArray()
        val current = ExternalPlayerLauncher.selected()
        context.customAlertDialog().apply {
            setTitle(R.string.external_player)
            singleChoiceItems(names, (current?.let { players.indexOf(it) + 1 }) ?: 0) { index ->
                val chosen = players.getOrNull(index - 1)
                PrefManager.setVal(PrefName.ExternalPlayer, chosen?.id ?: ExternalPlayer.OFF)
                if (chosen != null && !ExternalPlayerLauncher.isInstalled(context, chosen)) {
                    toast(context.getString(R.string.external_player_not_installed, chosen.displayName))
                }
                onChanged()
            }
            show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        val context = this
        binding = ActivitySettingsAnimeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.apply {

            settingsAnimeLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }
            animeSettingsBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
            val highlightKey = intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
            settingsRecyclerView.adapter = SettingsAdapter(
                SettingRows.build(context, SettingsPage.ANIME) {
                    onClick(AnimeDefinitions.playerSettings) {
                        startActivity(Intent(context, PlayerSettingsActivity::class.java))
                    }
                    description(AnimeDefinitions.externalPlayer) {
                        externalPlayerSummary(context)
                    }
                    onClick(AnimeDefinitions.externalPlayer) { item ->
                        showExternalPlayerDialog(context) {
                            item.settingsDesc.text = externalPlayerSummary(context)
                        }
                    }
                    onClick(AnimeDefinitions.purgeAnimeDownloads) {
                        context.customAlertDialog().apply {
                            setTitle(R.string.purge_anime_downloads)
                            setMessage(R.string.purge_confirm, getString(R.string.anime))
                            setPosButton(R.string.yes, onClick = {
                                val downloadsManager = Injekt.get<DownloadsManager>()
                                downloadsManager.purgeDownloads(MediaType.ANIME)
                            })
                            setNegButton(R.string.no)
                            show()
                        }
                    }
                    description(AnimeDefinitions.defaultAnimeExtension) {
                        DefaultSourceDialog.summary(context, true)
                    }
                    onClick(AnimeDefinitions.defaultAnimeExtension) { item ->
                        DefaultSourceDialog.show(context, true) {
                            item.settingsDesc.text = DefaultSourceDialog.summary(context, true)
                        }
                    }
                    description(AnimeDefinitions.preferredDownloadResolutions) {
                        PrefManager.getVal<List<String>>(PrefName.PreferredDownloadResolutions).joinToString(", ")
                    }
                    onClick(AnimeDefinitions.preferredDownloadResolutions) {
                        ResolutionPriorityDialog.show(context, null) {
                            (settingsRecyclerView.adapter as? SettingsAdapter)?.notifyDataSetChanged()
                        }
                    }
                    onSwitch(AnimeDefinitions.includeList) { restartApp() }
                },
                highlightKey = highlightKey
            )
            settingsRecyclerView.apply {
                layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
                setHasFixedSize(true)
            }

            var previousEp: View = when (PrefManager.getVal<Int>(PrefName.AnimeDefaultView)) {
                0 -> settingsEpList
                1 -> settingsEpGrid
                2 -> settingsEpCompact
                else -> settingsEpList
            }
            previousEp.alpha = 1f
            fun uiEp(mode: Int, current: View) {
                previousEp.alpha = 0.33f
                previousEp = current
                current.alpha = 1f
                PrefManager.setVal(PrefName.AnimeDefaultView, mode)
            }

            settingsEpList.setOnClickListener {
                uiEp(0, it)
            }

            settingsEpGrid.setOnClickListener {
                uiEp(1, it)
            }

            settingsEpCompact.setOnClickListener {
                uiEp(2, it)
            }

        }
    }
}

object ResolutionPriorityDialog {
    val ALL_RESOLUTIONS = listOf("2160p", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p")

    private fun number(res: String) = Regex("""\d+""").find(res)?.value?.toIntOrNull() ?: 0

    private fun buildList(saved: List<String>): MutableList<String> {
        val list = saved.toMutableList()
        ALL_RESOLUTIONS.filter { it !in list }.forEach { missing ->
            val idx = list.indexOfFirst { number(it) < number(missing) }
            if (idx >= 0) list.add(idx, missing) else list.add(missing)
        }
        return list
    }

    fun show(
        context: android.content.Context,
        extensionName: String? = null,
        onUpdated: ((List<String>) -> Unit)? = null
    ) {
        val items = buildList(PrefManager.getPreferredDownloadResolutions(extensionName))

        val listAdapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<ResViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ResViewHolder(
                android.view.LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_resolution_priority, parent, false)
            )

            override fun getItemCount() = items.size

            override fun onBindViewHolder(holder: ResViewHolder, position: Int) {
                holder.position.text = "${position + 1}."
                holder.name.text = items[position]
            }
        }

        val touchHelper = androidx.recyclerview.widget.ItemTouchHelper(
            object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
                androidx.recyclerview.widget.ItemTouchHelper.UP or
                        androidx.recyclerview.widget.ItemTouchHelper.DOWN, 0
            ) {
                override fun isLongPressDragEnabled() = true

                override fun onMove(
                    recyclerView: androidx.recyclerview.widget.RecyclerView,
                    viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder,
                    target: androidx.recyclerview.widget.RecyclerView.ViewHolder
                ): Boolean {
                    val from = viewHolder.bindingAdapterPosition
                    val to = target.bindingAdapterPosition
                    if (from < 0 || to < 0) return false
                    items.add(to, items.removeAt(from))
                    listAdapter.notifyItemMoved(from, to)
                    return true
                }

                override fun onSwiped(
                    viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder,
                    direction: Int
                ) {
                }

                override fun onSelectedChanged(
                    viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder?,
                    actionState: Int
                ) {
                    super.onSelectedChanged(viewHolder, actionState)
                    if (actionState == androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG) {
                        viewHolder?.itemView?.alpha = 0.6f
                    }
                }

                override fun clearView(
                    recyclerView: androidx.recyclerview.widget.RecyclerView,
                    viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder
                ) {
                    super.clearView(recyclerView, viewHolder)
                    viewHolder.itemView.alpha = 1f
                    recyclerView.post { listAdapter.notifyDataSetChanged() }
                }
            })

        val recycler = androidx.recyclerview.widget.RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            this.adapter = listAdapter
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        touchHelper.attachToRecyclerView(recycler)

        val density = context.resources.displayMetrics.density
        val hint = android.widget.TextView(context).apply {
            setText(R.string.resolution_priority_hint)
            textSize = 13f
            setTextColor(
                androidx.core.content.ContextCompat.getColor(context, android.R.color.darker_gray)
            )
        }
        val content = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val pad = (20 * density).toInt()
            setPadding(pad, (8 * density).toInt(), pad, 0)
            addView(hint)
            addView(
                recycler,
                android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * density).toInt() }
            )
        }
        val scroll = android.widget.ScrollView(context).apply { addView(content) }

        context.customAlertDialog().apply {
            setTitle(R.string.preferred_download_resolutions)
            setCustomView(scroll)
            setPosButton(R.string.ok) {
                val toSave = items.toList()
                PrefManager.setPreferredDownloadResolutions(extensionName, toSave)
                onUpdated?.invoke(toSave)
            }
            setNeutralButton(R.string.reset) {
                PrefManager.setPreferredDownloadResolutions(extensionName, ALL_RESOLUTIONS)
                onUpdated?.invoke(ALL_RESOLUTIONS)
            }
            setNegButton(R.string.cancel)
            show()
        }
    }

    private class ResViewHolder(view: View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
        val position: android.widget.TextView = view.findViewById(R.id.resolutionPosition)
        val name: android.widget.TextView = view.findViewById(R.id.resolutionName)
    }
}

object DefaultSourceDialog {
    fun show(
        context: android.content.Context,
        anime: Boolean,
        onUpdated: () -> Unit
    ) {
        val pref = if (anime) PrefName.DefaultAnimeSource else PrefName.DefaultMangaSource
        val special = setOf("Local", "Downloaded")
        val names = (if (anime) nox.kiwami.parsers.AnimeSources.list else nox.kiwami.parsers.MangaSources.list)
            .map { it.name }
            .filter { it !in special }
        val current = PrefManager.getVal<String>(pref)
        val items = (listOf(context.getString(R.string.default_extension_none)) + names).toTypedArray()
        val selected = names.indexOf(current).let { if (it < 0) 0 else it + 1 }
        context.customAlertDialog().apply {
            setTitle(if (anime) R.string.default_anime_extension else R.string.default_manga_extension)
            singleChoiceItems(items, selected) { which ->
                PrefManager.setVal(pref, if (which == 0) "" else names[which - 1])
                onUpdated()
            }
            setNegButton(R.string.cancel)
            show()
        }
    }

    fun summary(context: android.content.Context, anime: Boolean): String {
        val name = PrefManager.getVal<String>(if (anime) PrefName.DefaultAnimeSource else PrefName.DefaultMangaSource)
        return name.ifBlank { context.getString(R.string.default_extension_none) }
    }
}
