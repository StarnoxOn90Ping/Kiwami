package nox.kiwami.settings

import nox.kiwami.settings.reset.ResetOption
import nox.kiwami.settings.reset.PageReset
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import com.google.android.material.color.MaterialColors
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.databinding.ActivitySettingsThemeBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.reloadActivity
import nox.kiwami.settings.definition.SettingRows
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.definition.ThemeDefinitions
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.Logger
import eltos.simpledialogfragment.SimpleDialog
import eltos.simpledialogfragment.color.SimpleColorDialog

class SettingsThemeActivity : AppCompatActivity(), SimpleDialog.OnDialogResultListener {
    private lateinit var binding: ActivitySettingsThemeBinding
    private var reload = PrefManager.getCustomVal("reload", true)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        val context = this
        binding = ActivitySettingsThemeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.apply {
            val preview = HomeSettingsPreview(context)
            preview.insertInto(settingsThemeLayout)
            settingsThemeLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }
            onBackPressedDispatcher.addCallback(context) {
                if (reload) {
                    val packageName = context.packageName
                    val mainIntent = Intent.makeRestartActivityTask(
                        packageManager.getLaunchIntentForPackage(packageName)!!.component
                    )
                    val component =
                        ComponentName(packageName, SettingsActivity::class.qualifiedName!!)
                    try {
                        startActivity(Intent().setComponent(component))
                    } catch (e: Exception) {
                        startActivity(mainIntent)
                    }
                    finishAndRemoveTask()
                    reload = false
                } else {
                    finish()
                }
            }
            themeSettingsBack.setOnClickListener {
                onBackPressedDispatcher.onBackPressed()
            }
            SettingsCardStyle.card(modeRow, true, true)
            val modes = listOf(settingsUiAuto, settingsUiLight, settingsUiDark)
            val active = PrefManager.getVal<Int>(PrefName.DarkMode)
            modes.forEachIndexed { index, button ->
                button.isSelected = index == active
                if (button.isSelected) {
                    button.background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(preview.primary)
                        cornerRadius = SettingsCardStyle.dp(button, 24).toFloat()
                    }
                    button.setTextColor(MaterialColors.getColor(button, com.google.android.material.R.attr.colorOnPrimary))
                }
            }
            fun uiTheme(mode: Int) {
                if (mode == active) return
                PrefManager.setVal(PrefName.DarkMode, mode)
                reload()
            }

            settingsUiAuto.setOnClickListener {
                uiTheme(0)
            }

            settingsUiLight.setOnClickListener {
                uiTheme(1)
            }

            settingsUiDark.setOnClickListener {
                uiTheme(2)
            }

            val themeString: String = PrefManager.getVal(PrefName.Theme)
            val selected = ThemeManager.Companion.Theme.fromString(themeString)
            themeSwitcherValue.text = selected.label
            SettingsCardStyle.card(themeSwitcher, true, true)
            themeSwitcher.setOnClickListener {
                showPalette(selected, preview) { choice ->
                    PrefManager.setVal(PrefName.Theme, choice.theme)
                    reload()
                }
            }

            focusMediaSetting(binding.root, mediaSearchTarget())
            val highlightKey = intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)
            val resets = PageReset(context, SettingsPage.THEME, listOf(
                ResetOption(PrefName.Theme, getString(R.string.theme)),
                ResetOption(PrefName.DarkMode, getString(R.string.defaults_mode))
            ))
            resets.bind(themeSwitcher, PrefName.Theme)
            listOf(settingsUiLight, settingsUiDark, settingsUiAuto).forEach {
                resets.bind(it, PrefName.DarkMode)
            }
            settingsRecyclerView.apply {
                adapter = SettingsAdapter(
                    SettingRows.build(context, SettingsPage.THEME) {
                        onSwitch(ThemeDefinitions.oledThemeVariant) { reload() }
                        onSwitch(ThemeDefinitions.useSystemFont) { reload() }
                        onSwitch(ThemeDefinitions.useMaterialYou) { isChecked ->
                            if (isChecked) PrefManager.setVal(PrefName.UseCustomTheme, false)
                            reload()
                        }
                        onSwitch(ThemeDefinitions.useCustomTheme) { isChecked ->
                            if (isChecked) PrefManager.setVal(PrefName.UseMaterialYou, false)
                            reload()
                        }
                        onClick(ThemeDefinitions.colorPicker) {
                            val originalColor: Int = PrefManager.getVal(PrefName.CustomThemeInt)

                            class CustomColorDialog : SimpleColorDialog() {
                                override fun onPositiveButtonClick() {
                                    reload()
                                    super.onPositiveButtonClick()
                                }
                            }

                            val tag = "colorPicker"
                            CustomColorDialog().title(R.string.custom_theme)
                                .colorPreset(originalColor)
                                .colors(context, SimpleColorDialog.MATERIAL_COLOR_PALLET)
                                .allowCustom(true).showOutline(
                                    androidx.core.graphics.ColorUtils.setAlphaComponent(
                                        com.google.android.material.color.MaterialColors.getColor(
                                            binding.root, com.google.android.material.R.attr.colorOnSurface
                                        ), 70
                                    )
                                ).gridNumColumn(5)
                                .choiceMode(SimpleColorDialog.SINGLE_CHOICE).neg()
                                .show(context, tag)
                        }
                    },
                    highlightKey = highlightKey
                ).withDefaults(resets)
                layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
                setHasFixedSize(true)
            }
        }
    }

    override fun onResult(dialogTag: String, which: Int, extras: Bundle): Boolean {
        if (which == SimpleDialog.OnDialogResultListener.BUTTON_POSITIVE) {
            if (dialogTag == "colorPicker") {
                val color = extras.getInt(SimpleColorDialog.COLOR)
                PrefManager.setVal(PrefName.CustomThemeInt, color)
                Logger.log("Custom Theme: $color")
            }
        }
        return true
    }

    fun reload() {
        PrefManager.setCustomVal("reload", true)
        Handler(Looper.getMainLooper()).postDelayed({
            reloadActivity()
            finishAndRemoveTask()
        }, 100)
    }
}
