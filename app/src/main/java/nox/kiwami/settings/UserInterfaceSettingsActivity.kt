package nox.kiwami.settings

import nox.kiwami.settings.reset.PageReset
import nox.kiwami.settings.reset.ResetOption
import nox.kiwami.settings.definition.SettingsPage
import android.os.Bundle
import nox.kiwami.media.images.CustomMediaImages
import nox.kiwami.media.images.ImagePrioritySheet
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import nox.kiwami.R
import nox.kiwami.databinding.ActivityUserInterfaceSettingsBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import androidx.core.view.children
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.toPx
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.customAlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch

class UserInterfaceSettingsActivity : AppCompatActivity() {
    lateinit var binding: ActivityUserInterfaceSettingsBinding
    private val ui = "ui_settings"
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ThemeManager(this).applyTheme()
        binding = ActivityUserInterfaceSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initActivity(this)
        val homePreview = HomeSettingsPreview(this)
        homePreview.insertInto(binding.uiSettingsContainer)
        binding.uiSettingsContainer.addView(androidx.compose.ui.platform.ComposeView(this).apply {
            id = R.id.continue_layout_picker
            setContent { nox.kiwami.ui.theme.KiwamiTheme { nox.kiwami.home.ContinuePicker() } }
        }, 2, LinearLayout.LayoutParams(-1, -2))
        val presets = nox.kiwami.settings.presets.PresetSheets(this)
        val presetButton = binding.presetRow
        presetButton.setOnClickListener { presets.open() }
        val options = binding.uiOptions
        SettingsCardStyle.card(options, true, true)
        options.clipToOutline = true
        val rows = options.children.toList()
        for (row in rows.drop(1).asReversed()) {
            if (row is android.widget.Button || row is LinearLayout || row === binding.startupTab ||
                row === binding.resetAnimationSpeed) {
                val divider = View(this)
                divider.setBackgroundColor(SettingsCardStyle.surfaceColor(divider))
                options.addView(divider, options.indexOfChild(row),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1.toPx).apply {
                        setMargins(16.toPx, 0, 16.toPx, 0)
                    })
            }
        }
        val highlight = nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY
        if (intent.getStringExtra(highlight) == getString(R.string.settings_presets)) {
            intent.removeExtra(highlight)
            presetButton.post { presets.open() }
        }
        binding.uiSettingsContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }

        focusMediaSetting(binding.root, mediaSearchTarget())
        val resets = PageReset(this, SettingsPage.UI, listOf(
            ResetOption(PrefName.HomeLayoutOrder, getString(R.string.defaults_order)),
            ResetOption(PrefName.AnimationSpeed, getString(R.string.animation_speed)),
            ResetOption(PrefName.TrendingScroller, getString(R.string.trending_scroller)),
        ))
        with(binding) {
            imageSourcesEnabled.isChecked = PrefManager.getVal(PrefName.ImageSourcesEnabled)
            imageSourcesEnabled.setOnCheckedChangeListener { _, checked ->
                PrefManager.setVal(PrefName.ImageSourcesEnabled, checked)
            }
            resets.bind(imageSourcesEnabled, PrefName.ImageSourcesEnabled)
            coverOrder.setOnClickListener {
                ImagePrioritySheet.newInstance(CustomMediaImages.Kind.COVER).show(supportFragmentManager, "image_priority")
            }
            bannerOrder.setOnClickListener {
                ImagePrioritySheet.newInstance(CustomMediaImages.Kind.BANNER).show(supportFragmentManager, "image_priority")
            }
            resets.bind(startupTab, PrefName.DefaultStartUpTab)
            resets.bind(uiSettingsHomeLayout, PrefName.HomeLayout)
            resets.bind(uiSettingsSmallView, PrefName.SmallView)
            resets.bind(uiSettingsAiringDot, PrefName.AiringDotPosition)
            layoutAnimeChoice.visibility = if (PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)) View.VISIBLE else View.GONE
            listOf(settingsEpList, settingsEpCompact, settingsEpGrid).forEach {
                resets.bind(it, PrefName.AnimeDefaultView)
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

            layoutMangaChoice.visibility = if (PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)) View.VISIBLE else View.GONE
            listOf(settingsChpList, settingsChpCompact).forEach {
                resets.bind(it, PrefName.MangaDefaultView)
            }
            var previousChp: View = when (PrefManager.getVal<Int>(PrefName.MangaDefaultView)) {
                0 -> settingsChpList
                1 -> settingsChpCompact
                else -> settingsChpList
            }
            previousChp.alpha = 1f
            fun uiChp(mode: Int, current: View) {
                previousChp.alpha = 0.33f
                previousChp = current
                current.alpha = 1f
                PrefManager.setVal(PrefName.MangaDefaultView, mode)
            }

            settingsChpList.setOnClickListener {
                uiChp(0, it)
            }

            settingsChpCompact.setOnClickListener {
                uiChp(1, it)
            }


            resets.bind(uiSettingsEpisodeNumbers, PrefName.EpisodeNumbersStyle)
            resets.bind(uiSettingsClearLogo, PrefName.CarouselClearLogo)
            resets.bind(uiSettingsImmersive, PrefName.ImmersiveMode)
            resets.bind(uiSettingsBannerAnimation, PrefName.BannerAnimations)
            resets.bind(uiSettingsLayoutAnimation, PrefName.LayoutAnimations)
            resets.bind(uiSettingsWatchedShimmer, PrefName.WatchedShimmer)
            resets.bind(uiSettingsTrendingScroller, PrefName.TrendingScroller)
            resets.bind(resetAnimationSpeed, PrefName.AnimationSpeed)
            uiSettingsContainer.addView(resets.footer())
        }

        binding.uiSettingsBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        val tabs = arrayOf(getString(R.string.anime), getString(R.string.home), getString(R.string.manga))
        fun startupTab() = PrefManager.getVal<Int>(PrefName.DefaultStartUpTab).coerceIn(tabs.indices)
        fun updateStartup() {
            binding.startupTab.text = getString(R.string.settings_startup_value, getString(R.string.startUpTab), tabs[startupTab()])
        }
        updateStartup()
        binding.startupTab.setOnClickListener {
            customAlertDialog().apply {
                setTitle(R.string.startUpTab)
                singleChoiceItems(tabs, startupTab()) { selected ->
                    PrefManager.setVal(PrefName.DefaultStartUpTab, selected)
                    updateStartup()
                    initActivity(this@UserInterfaceSettingsActivity)
                }
                show()
            }
        }
        binding.uiSettingsHomeLayout.setOnClickListener {
            val currentVisibility = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout).toMutableList()
            var currentOrder = PrefManager.getVal<List<Int>>(PrefName.HomeLayoutOrder).toMutableList()
            val views = resources.getStringArray(R.array.home_layouts)
            val fixedIndices = listOf(7, 9)

            if (currentVisibility.size < views.size) {
                repeat(views.size - currentVisibility.size) { currentVisibility.add(true) }
            } else if (currentVisibility.size > views.size) {
                currentVisibility.subList(views.size, currentVisibility.size).clear()
            }

            val reorderable = views.indices.filter { it !in fixedIndices }
            if (currentOrder.isEmpty()) {
                currentOrder = reorderable.toMutableList()
            } else {
                val sanitizedOrder = currentOrder.filter { it in reorderable }.distinct().toMutableList()
                val missing = reorderable.filterNot { it in sanitizedOrder }
                sanitizedOrder.addAll(missing)
                currentOrder = sanitizedOrder
            }

            val displayList = fixedIndices.toMutableList()
            displayList.addAll(currentOrder.filter { it !in fixedIndices })

            val preview = HomeLayoutPreview(this, views)
            fun updatePreview(focus: Int?) {
                preview.update(displayList, fixedIndices, currentVisibility, focus)
            }
            updatePreview(null)
            val recyclerView = RecyclerView(this).apply {
                layoutManager = LinearLayoutManager(this@UserInterfaceSettingsActivity)
                setPadding(0, 4.toPx, 0, 0)
                clipToPadding = false
            }
            val adapter = HomeLayoutAdapter(displayList, views, currentVisibility, fixedIndices.size) {
                updatePreview(it)
            }
            recyclerView.adapter = adapter

            val itemTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
            ) {
                override fun onMove(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder
                ): Boolean {
                    val fromPos = viewHolder.bindingAdapterPosition
                    val toPos = target.bindingAdapterPosition

                    if (fromPos < fixedIndices.size || toPos < fixedIndices.size) return false

                    val item = displayList.removeAt(fromPos)
                    displayList.add(toPos, item)
                    adapter.notifyItemMoved(fromPos, toPos)
                    updatePreview(item)
                    return true
                }

                override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

                override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                    super.clearView(recyclerView, viewHolder)
                    viewHolder.itemView.elevation = 0f
                }

                override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                    super.onSelectedChanged(viewHolder, actionState)
                    if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                        viewHolder?.itemView?.elevation = 8f
                    }
                }
            })
            itemTouchHelper.attachToRecyclerView(recyclerView)

            customAlertDialog().apply {
                setTitle(getString(R.string.home_layout_show))
                val content = LinearLayout(this@UserInterfaceSettingsActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(preview, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(16.toPx, 4.toPx, 16.toPx, 0) })
                    addView(recyclerView, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ))
                }
                setCustomView(content)
                setPosButton(R.string.ok) {
                    PrefManager.setVal(PrefName.HomeLayout, currentVisibility)
                    PrefManager.setVal(PrefName.HomeLayoutOrder, displayList.drop(fixedIndices.size))
                    homePreview.render()
                    PrefManager.setCustomVal("reload", true)
                }
                setNegButton(R.string.cancel, null)
                show()
            }
        }

        binding.uiSettingsSmallView.isChecked = PrefManager.getVal(PrefName.SmallView)
        binding.uiSettingsSmallView.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.SmallView, isChecked)
            homePreview.render()
            PrefManager.setCustomVal("reload", true)
        }

        binding.uiSettingsAiringDot.setOnClickListener {
            val positions = arrayOf(
                getString(R.string.airing_dot_top_left),
                getString(R.string.airing_dot_top_right),
                getString(R.string.airing_dot_bottom_left)
            )
            previewChoice(R.string.airing_dot_position, positions, PrefName.AiringDotPosition, AppearancePreview::showPosition)
        }

        binding.uiSettingsEpisodeNumbers.setOnClickListener {
            val styles = arrayOf(
                getString(R.string.episode_numbers_plain),
                getString(R.string.episode_numbers_bar),
                getString(R.string.episode_numbers_chips),
                getString(R.string.episode_numbers_segments),
                getString(R.string.episode_numbers_status)
            )
            previewChoice(R.string.episode_numbers_style, styles, PrefName.EpisodeNumbersStyle, AppearancePreview::showStyle)
        }

        binding.uiSettingsClearLogo.isChecked = PrefManager.getVal(PrefName.CarouselClearLogo)
        binding.uiSettingsClearLogo.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.CarouselClearLogo, isChecked)
            PrefManager.setCustomVal("reload", true)
        }

        binding.uiSettingsImmersive.isChecked = PrefManager.getVal(PrefName.ImmersiveMode)
        binding.uiSettingsImmersive.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.ImmersiveMode, isChecked)
            PrefManager.setCustomVal("reload", true)
        }
        binding.uiSettingsBannerAnimation.isChecked = PrefManager.getVal(PrefName.BannerAnimations)
        binding.uiSettingsBannerAnimation.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.BannerAnimations, isChecked)
            PrefManager.setCustomVal("reload", true)
        }

        binding.uiSettingsLayoutAnimation.isChecked = PrefManager.getVal(PrefName.LayoutAnimations)
        binding.uiSettingsLayoutAnimation.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.LayoutAnimations, isChecked)
            PrefManager.setCustomVal("reload", true)
        }

        binding.uiSettingsWatchedShimmer.isChecked = PrefManager.getVal(PrefName.WatchedShimmer)
        binding.uiSettingsWatchedShimmer.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.WatchedShimmer, isChecked)
        }

        binding.uiSettingsTrendingScroller.isChecked = PrefManager.getVal(PrefName.TrendingScroller)
        binding.uiSettingsTrendingScroller.setOnCheckedChangeListener { _, isChecked ->
            PrefManager.setVal(PrefName.TrendingScroller, isChecked)
        }


        val map = mapOf(
            2f to 0.5f,
            1.75f to 0.625f,
            1.5f to 0.75f,
            1.25f to 0.875f,
            1f to 1f,
            0.75f to 1.25f,
            0.5f to 1.5f,
            0.25f to 1.75f,
            0f to 0f
        )
        val mapReverse = map.map { it.value to it.key }.toMap()
        binding.uiSettingsAnimationSpeed.value =
            mapReverse[PrefManager.getVal(PrefName.AnimationSpeed)] ?: 1f
        binding.uiSettingsAnimationSpeed.addOnChangeListener { _, value, _ ->
            PrefManager.setVal(PrefName.AnimationSpeed, map[value] ?: 1f)
            PrefManager.setCustomVal("reload", true)
        }
    }

    private fun previewChoice(
        title: Int,
        options: Array<String>,
        key: PrefName,
        render: AppearancePreview.(Int) -> Unit
    ) {
        val current = PrefManager.getVal<Int>(key)
        var selected = current
        val preview = AppearancePreview(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        preview.insertInto(content, 0)
        customAlertDialog().apply {
            setTitle(title)
            setCustomView(content)
            singleChoiceItems(options, current, dismissOnSelect = false) { index ->
                selected = index
                preview.render(index)
            }
            setPosButton(R.string.ok) {
                if (selected != current) {
                    PrefManager.setVal(key, selected)
                    PrefManager.setCustomVal("reload", true)
                }
            }
            setNegButton(R.string.cancel, null)
            show()
        }
    }

    inner class HomeLayoutAdapter(
        private val displayList: MutableList<Int>,
        private val views: Array<String>,
        private val currentVisibility: MutableList<Boolean>,
        private val fixedCount: Int,
        private val onVisibilityChanged: (Int) -> Unit
    ) : RecyclerView.Adapter<HomeLayoutAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val dragHandle: ImageView = view.findViewById(R.id.itemHomeLayoutDragHandle)
            val title: TextView = view.findViewById(R.id.itemHomeLayoutTitle)
            val switch: MaterialSwitch = view.findViewById(R.id.itemHomeLayoutSwitch)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_home_layout, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val originalIndex = displayList[position]
            holder.title.text = views[originalIndex]
            
            holder.switch.setOnCheckedChangeListener(null)
            holder.switch.isChecked = currentVisibility[originalIndex]
            holder.switch.setOnCheckedChangeListener { _, isChecked ->
                currentVisibility[originalIndex] = isChecked
                onVisibilityChanged(originalIndex)
            }

            if (position < fixedCount) {
                holder.dragHandle.visibility = View.INVISIBLE
            } else {
                holder.dragHandle.visibility = View.VISIBLE
            }
        }

        override fun getItemCount(): Int = displayList.size
    }
}
