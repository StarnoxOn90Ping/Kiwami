package nox.kiwami.settings

import nox.kiwami.settings.reset.PageReset
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.reset.ResetOption
import android.os.Bundle
import android.text.format.Formatter
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.slider.Slider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsQuickLoadBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.cache.SmartCache
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog

class QuickLoadSettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsQuickLoadBinding

    private var usage = ""
    private var usageJob: kotlinx.coroutines.Job? = null
    private var masterItem: Settings? = null
    private var suppressMasterSwitch = false
    private val subItems = ArrayList<Settings>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        binding = ActivitySettingsQuickLoadBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.quickLoadLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = statusBarHeight
            bottomMargin = navBarHeight
        }
        binding.quickLoadBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        usage = getString(R.string.loading)
        setupRecyclerView()
        refreshUsage()
    }

    private fun sizeLabel(mb: Float): String =
        if (mb >= 1000f) "1 GB" else "${mb.toInt()} MB"

    private fun buildUsage(): String {
        if (!SmartCache.isEnabled()) return "Off. Nothing is being saved."
        val info = SmartCache.infoBytes(this)
        val images = SmartCache.imageBytes(this)
        val total = Formatter.formatFileSize(this, info + images)
        return "$total used of ${sizeLabel(SmartCache.limitMb().toFloat())}\n" +
            "Media details: ${Formatter.formatFileSize(this, info)}\n" +
            "Images: ${Formatter.formatFileSize(this, images)}"
    }

    private fun refreshUsage() {
        usageJob?.cancel()
        usageJob = lifecycleScope.launch(Dispatchers.IO) {
            val text = buildUsage()
            withContext(Dispatchers.Main) {
                if (text != usage) {
                    usage = text
                    binding.quickLoadRecyclerView.adapter?.notifyItemChanged(1, text)
                }
            }
        }
    }

    private fun refreshList() {
        val on = SmartCache.isEnabled()
        subItems.forEach { it.isVisible = on }
        masterItem?.isChecked = on
        binding.quickLoadRecyclerView.adapter?.notifyDataSetChanged()
    }

    private fun inBackground(work: () -> Unit, message: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            work()
            withContext(Dispatchers.Main) {
                toast(message)
                refreshUsage()
            }
        }
    }

    private fun toggle(
        name: String,
        desc: String,
        icon: Int,
        pref: PrefName,
        onChange: (Boolean) -> Unit = {}
    ) = Settings(
        type = 2,
        name = name,
        desc = desc,
        icon = icon,
        resetKey = pref,
        isChecked = PrefManager.getVal(pref),
        switch = { isChecked, _ ->
            PrefManager.setVal(pref, isChecked)
            onChange(isChecked)
        }
    )

    private fun setupRecyclerView() {
        val context = this

        val master = Settings(
            type = 2,
            name = getString(R.string.quick_load),
            desc = getString(R.string.quick_load_desc),
            icon = R.drawable.ic_round_auto_awesome_24,
            isChecked = SmartCache.isEnabled(),
            switch = { isChecked, view ->
                if (isChecked) {
                    context.customAlertDialog().apply {
                        setTitle("Turn on Quick Load?")
                        setMessage(
                            "The first time, this downloads the covers and banners of your list " +
                                "and your saved Home rows, which can use a good amount of data. " +
                                "Wi-Fi is recommended.\n\nSaved content stays on your device " +
                                "until you turn this off, which deletes it again."
                        )
                        setCancelable(false)
                        setPosButton("Turn on") {
                            PrefManager.setVal(PrefName.SmartCacheEnabled, true)
                            SmartCache.onEnabled()
                            toast("Quick Load is on. The image cache size fully applies after restarting the app.")
                            refreshList()
                            refreshUsage()
                        }
                        setNegButton("Cancel") {
                            suppressMasterSwitch = true
                            view.settingsButton.isChecked = false
                            suppressMasterSwitch = false
                        }
                        show()
                    }
                } else if (!suppressMasterSwitch) {
                    PrefManager.setVal(PrefName.SmartCacheEnabled, false)
                    usageJob?.cancel()
                    usage = "Deleting…"
                    refreshList()
                    lifecycleScope.launch(Dispatchers.IO) {
                        SmartCache.clearAll(context)
                        withContext(Dispatchers.Main) {
                            toast("Quick Load is off and its saved data was deleted")
                            refreshUsage()
                        }
                    }
                }
            }
        ).also { masterItem = it }

        val usageItem = Settings(
            type = 1,
            name = getString(R.string.index_storage_used),
            desc = "",
            icon = R.drawable.ic_round_folder_24,
            attach = { b ->
                b.settingsDesc.minLines = if (SmartCache.isEnabled()) 3 else 1
                b.settingsDesc.text = usage
            },
            onClick = {}
        )

        val limitItem = Settings(
            type = 1,
            name = getString(R.string.index_storage_limit),
            resetKey = PrefName.SmartCacheLimitMb,
            desc = "",
            icon = R.drawable.ic_round_folder_24,
            attach = { b ->
                b.settingsDesc.text = "Limit for saved images: " +
                    sizeLabel(SmartCache.limitMb().toFloat())
                b.attachView.removeAllViews()
                val steps = (SmartCache.MAX_MB - SmartCache.MIN_MB) / SmartCache.STEP_MB
                val snapped = SmartCache.MIN_MB + SmartCache.STEP_MB *
                    ((SmartCache.limitMb() - SmartCache.MIN_MB).toFloat() / SmartCache.STEP_MB)
                        .toInt().coerceIn(0, steps)
                val slider = Slider(context).apply {
                    valueFrom = SmartCache.MIN_MB.toFloat()
                    valueTo = SmartCache.MAX_MB.toFloat()
                    stepSize = SmartCache.STEP_MB.toFloat()
                    value = snapped.toFloat()
                    setLabelFormatter { v -> sizeLabel(v) }
                    addOnChangeListener { _, v, fromUser ->
                        if (fromUser) b.settingsDesc.text = "Limit for saved images: " + sizeLabel(v)
                    }
                    addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                        override fun onStartTrackingTouch(slider: Slider) {}
                        override fun onStopTrackingTouch(slider: Slider) {
                            PrefManager.setVal(PrefName.SmartCacheLimitMb, slider.value.toInt())
                            SmartCache.onLimitChanged()
                            toast("Saved. The image cache size fully applies after restarting the app.")
                            refreshUsage()
                        }
                    })
                }
                b.attachView.addView(
                    slider,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
            },
            onClick = {}
        )

        val mediaSwitch = toggle(
            getString(R.string.index_media_details),
            "Save details pages you open",
            R.drawable.ic_round_info_24,
            PrefName.QuickLoadMedia
        ) { checked ->
            if (!checked) inBackground({ SmartCache.clearMedia() }, "Media details cleared")
        }

        val imagesSwitch = toggle(
            getString(R.string.index_images),
            "Save covers and banners",
            R.drawable.ic_round_image_search_24,
            PrefName.QuickLoadImages
        ) { checked ->
            if (checked) {
                PinnedImages.requestSync()
            } else {
                inBackground({ SmartCache.clearImages(context) }, "Images cleared")
            }
        }

        val keepLibrary = toggle(
            getString(R.string.index_keep_my_library_images),
            "Never re-download covers and banners of your lists",
            R.drawable.ic_round_image_search_24,
            PrefName.QuickLoadKeepLibraryImages
        ) { checked ->
            if (checked) {
                PinnedImages.requestSync()
            } else {
                inBackground({ PinnedImages.clear() }, "Library images cleared")
            }
        }

        val wifiOnly = toggle(
            getString(R.string.index_pin_images_on_wi_fi_only),
            "Skip saving library images on mobile data",
            R.drawable.ic_round_folder_24,
            PrefName.QuickLoadPinOnWifiOnly
        ) { checked -> if (!checked) PinnedImages.requestSync() }

        val clearMedia = Settings(
            type = 1,
            name = getString(R.string.index_clear_media_details),
            desc = "Delete saved details pages",
            icon = R.drawable.ic_round_delete_24,
            onClick = { inBackground({ SmartCache.clearMedia() }, "Media details cleared") }
        )

        val clearImages = Settings(
            type = 1,
            name = getString(R.string.index_clear_images),
            desc = "Delete saved covers and banners",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                inBackground({ SmartCache.clearImages(context) }, "Images cleared")
            }
        )

        val clearAll = Settings(
            type = 1,
            name = getString(R.string.index_clear_all),
            desc = "Delete everything Quick Load has saved",
            icon = R.drawable.ic_round_delete_24,
            onClick = {
                context.customAlertDialog().apply {
                    setTitle("Clear all saved content?")
                    setMessage("Quick Load stays on and will save content again as you browse.")
                    setPosButton("Clear") {
                        inBackground({ SmartCache.clearAll(context) }, "Quick Load data cleared")
                    }
                    setNegButton("Cancel")
                    show()
                }
            }
        )

        subItems.addAll(
            listOf(
                limitItem, mediaSwitch, imagesSwitch, keepLibrary,
                wifiOnly, clearMedia, clearImages, clearAll
            )
        )
        val on = SmartCache.isEnabled()
        subItems.forEach { it.isVisible = on }

        val list = arrayListOf(master, usageItem)
        list.addAll(subItems)

        binding.quickLoadRecyclerView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            val options = list.mapNotNull { row -> row.resetKey?.let { ResetOption(it, row.name) } }
            adapter = SettingsAdapter(list, this@QuickLoadSettingsActivity.intent.getStringExtra(
                nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY
            )).withDefaults(
                PageReset(this@QuickLoadSettingsActivity, SettingsPage.QUICK_LOAD, options)
            )
            itemAnimator = null
        }
    }
}
