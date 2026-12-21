package nox.kiwami.settings

import android.content.Intent
import android.os.Build.BRAND
import android.os.Build.DEVICE
import android.os.Build.SUPPORTED_ABIS
import android.os.Build.VERSION.CODENAME
import android.os.Build.VERSION.RELEASE
import android.os.Build.VERSION.SDK_INT
import android.os.Bundle
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.BuildConfig
import nox.kiwami.Mapper
import nox.kiwami.R
import nox.kiwami.client
import nox.kiwami.copyToClipboard
import nox.kiwami.databinding.ActivitySettingsBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.openLinkInBrowser
import nox.kiwami.others.AppUpdater
import nox.kiwami.setSafeOnClickListener
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.startMainActivity
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast
import nox.kiwami.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive


class SettingsActivity : AppCompatActivity() {
    lateinit var binding: ActivitySettingsBinding
    private var cursedCounter = 0
    private var isOutdatedBuild = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val context = this
        binding.apply {
            settingsVersion.apply {
                text = getString(R.string.version_current, BuildConfig.VERSION_NAME)

                setSafeOnClickListener {
                    if (isOutdatedBuild) {
                        openLinkInBrowser("https://github.com/StarnoxOn90Ping/Kiwami/releases/latest")
                    } else {
                        toggleOmegaCursed()
                    }
                }

                setOnLongClickListener {
                    copyToClipboard(getDeviceInfo(), false)
                    toast(getString(R.string.copied_device_info))
                    return@setOnLongClickListener true
                }
            }
            checkIfOutdated()
            settingsContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }

            onBackPressedDispatcher.addCallback(context) {
                if (settingsSearchBarText.text?.isNotBlank() == true) {
                    settingsSearchBarText.setText("")
                } else if (PrefManager.getCustomVal("reload", false)) {
                    startMainActivity(context)
                    PrefManager.setCustomVal("reload", false)
                } else {
                    finish()
                }
            }

            settingsBack.setOnClickListener {
                if (settingsSearchBarText.text?.isNotBlank() == true) {
                    settingsSearchBarText.setText("")
                } else {
                    onBackPressedDispatcher.onBackPressed()
                }
            }

            val mainAdapter = SettingsAdapter(
                arrayListOf(
                    sectionHeader(R.string.settings_group_library),
                    pageRow(R.string.accounts, R.string.accounts_desc, R.drawable.ic_settings_accounts, SettingsAccountActivity::class.java),
                    pageRow(R.string.linking_settings, R.string.linking_settings_desc, R.drawable.ic_settings_linking, LinkingSettingsActivity::class.java),
                    pageRow(R.string.settings_library_title, R.string.settings_library_desc, R.drawable.ic_round_library_books_24, SettingsCommonActivity::class.java),

                    sectionHeader(R.string.settings_group_appearance),
                    pageRow(R.string.theme, R.string.theme_desc, R.drawable.ic_settings_theme, SettingsThemeActivity::class.java),
                    pageRow(R.string.ui_settings, R.string.ui_settings_desc, R.drawable.ic_settings_ui, UserInterfaceSettingsActivity::class.java),

                    sectionHeader(R.string.settings_group_watching),
                    pageRow(R.string.anime, R.string.anime_desc, R.drawable.ic_settings_anime, SettingsAnimeActivity::class.java),
                    pageRow(R.string.player_settings, R.string.player_settings_desc, R.drawable.ic_round_video_settings_24, PlayerSettingsActivity::class.java),

                    sectionHeader(R.string.settings_group_reading),
                    pageRow(R.string.manga, R.string.manga_desc, R.drawable.ic_settings_manga, SettingsMangaActivity::class.java),
                    pageRow(R.string.reader_settings, R.string.reader_settings_desc, R.drawable.ic_round_reader_settings, ReaderSettingsActivity::class.java),

                    sectionHeader(R.string.settings_group_downloads),
                    pageRow(R.string.label_data_storage, R.string.label_data_storage_desc, R.drawable.ic_settings_data, nox.kiwami.settings.data.SettingsDataActivity::class.java),
                    pageRow(R.string.quick_load, R.string.quick_load_desc, R.drawable.ic_settings_quickload, QuickLoadSettingsActivity::class.java),

                    sectionHeader(R.string.notifications),
                    pageRow(R.string.notifications, R.string.notifications_desc, R.drawable.ic_settings_notifications, SettingsNotificationActivity::class.java),

                    sectionHeader(R.string.settings_group_privacy),
                    pageRow(R.string.settings_privacy_title, R.string.settings_privacy_desc, R.drawable.ic_round_lock_24, SettingsCommonActivity::class.java),

                    sectionHeader(R.string.addons),
                    pageRow(R.string.addons, R.string.addons_desc, R.drawable.ic_settings_addons, SettingsAddonActivity::class.java),

                    sectionHeader(R.string.streak_settings),
                    pageRow(R.string.streak_settings, R.string.streak_settings_desc, R.drawable.ic_settings_streak, StreakSettingsActivity::class.java),

                    sectionHeader(R.string.about),
                    pageRow(R.string.about, R.string.about_desc, R.drawable.ic_settings_about, SettingsAboutActivity::class.java)
                ),
                grouped = true
            )

            val searchAdapter = nox.kiwami.settings.search.SettingsSearchAdapter(emptyList())

            settingsRecyclerView.apply {
                adapter = mainAdapter
                layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
                setHasFixedSize(true)
            }

            settingsSearchBarText.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s?.toString()?.trim() ?: ""
                    if (query.isNotEmpty()) {
                        val results = nox.kiwami.settings.search.SettingsRegistry.search(context, query)
                        if (results.isNotEmpty()) {
                            searchAdapter.updateResults(results)
                            settingsRecyclerView.adapter = searchAdapter
                            settingsRecyclerView.visibility = View.VISIBLE
                            settingsEmptyLayout.visibility = View.GONE
                        } else {
                            settingsRecyclerView.visibility = View.GONE
                            settingsEmptyLayout.visibility = View.VISIBLE
                        }
                        settingsFooterLayout.visibility = View.GONE
                        settingsSearchBar.setEndIconDrawable(R.drawable.ic_round_close_24)
                        settingsSearchBar.setEndIconOnClickListener {
                            settingsSearchBarText.setText("")
                        }
                    } else {
                        settingsRecyclerView.adapter = mainAdapter
                        settingsRecyclerView.visibility = View.VISIBLE
                        settingsEmptyLayout.visibility = View.GONE
                        settingsFooterLayout.visibility = View.VISIBLE
                        settingsSearchBar.setEndIconDrawable(R.drawable.ic_round_search_24)
                        settingsSearchBar.setEndIconOnClickListener(null)
                    }
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })

            loginDiscord.setOnClickListener {
                openLinkInBrowser(getString(R.string.discord))
            }
            loginGithub.setOnClickListener {
                openLinkInBrowser(getString(R.string.github))
            }


            popLogo(settingsLogo)
            val array = resources.getStringArray(R.array.tips)

            settingsLogo.setOnLongClickListener {
                lifecycleScope.launch(Dispatchers.IO) {
                    AppUpdater.check(this@SettingsActivity, true)
                }
                true
            }
            settingsLogo.setSafeOnClickListener {
                cursedCounter++
                popLogo(settingsLogo)
                if (cursedCounter % 16 == 0) {
                    val oldVal: Boolean = PrefManager.getVal(PrefName.OC)
                    if (!oldVal) {
                        toast(R.string.omega_cursed)
                    } else {
                        toast(R.string.omega_freed)
                    }
                    PrefManager.setVal(PrefName.OC, !oldVal)
                } else {
                    snackString(array[(Math.random() * array.size).toInt()], context)
                }

            }
        }
    }

    private fun sectionHeader(@StringRes title: Int) = Settings(
        type = 3,
        name = getString(title),
        desc = "",
        icon = 0
    )

    private fun pageRow(
        @StringRes title: Int,
        @StringRes desc: Int,
        @DrawableRes icon: Int,
        target: Class<*>
    ) = Settings(
        type = 1,
        name = getString(title),
        desc = getString(desc),
        icon = icon,
        onClick = { startActivity(Intent(this, target)) },
        isActivity = true
    )

    private fun popLogo(view: View) {
        view.scaleX = 0.7f
        view.scaleY = 0.7f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(400L)
            .setInterpolator(OvershootInterpolator())
            .start()
    }

    private fun toggleOmegaCursed() {
        cursedCounter++
        if (cursedCounter % 16 != 0) return
        val oldVal: Boolean = PrefManager.getVal(PrefName.OC)
        toast(if (oldVal) R.string.omega_freed else R.string.omega_cursed)
        PrefManager.setVal(PrefName.OC, !oldVal)
    }

    private fun checkIfOutdated() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val res = client.get("https://api.github.com/repos/StarnoxOn90Ping/Kiwami/releases/latest")
                if (res.code == 200) {
                    val json = Mapper.json.parseToJsonElement(res.text).jsonObject
                    val tagName = json["tag_name"]?.jsonPrimitive?.contentOrNull
                    if (tagName != null && isOutdated(tagName, BuildConfig.VERSION_NAME)) {
                        withContext(Dispatchers.Main) {
                            binding.settingsVersion.text = getString(
                                R.string.version_current_outdated,
                                BuildConfig.VERSION_NAME
                            )
                            isOutdatedBuild = true
                        }
                    }
                }
            } catch (e: Exception) {
                Logger.log("Failed to check Kiwami releases: ${e.message}")
            }
        }
    }

    private fun isOutdated(latestTag: String, currentVersion: String): Boolean {
        val latest = latestTag.removePrefix("v").trim()
        val current = currentVersion.removePrefix("v").trim()
        if (latest == current) return false

        val latestBase = latest.substringBefore("+").substringBefore("-").trim()
        val currentBase = current.substringBefore("+").substringBefore("-").trim()

        val lParts = latestBase.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = currentBase.split(".").mapNotNull { it.toIntOrNull() }

        if (lParts.isNotEmpty() && cParts.isNotEmpty()) {
            val maxLen = maxOf(lParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val l = lParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
        }

        val latestHash = when {
            "+" in latest -> latest.substringAfter("+").substringBefore("-").trim()
            lParts.isEmpty() && latest.isNotBlank() -> latest.substringBefore("-").trim()
            else -> ""
        }
        val currentHash = when {
            "+" in current -> current.substringAfter("+").substringBefore("-").trim()
            cParts.isEmpty() && current.isNotBlank() -> current.substringBefore("-").trim()
            else -> ""
        }

        if (latestHash.isNotEmpty() && currentHash.isNotEmpty()) {
            return !(latestHash.startsWith(currentHash) || currentHash.startsWith(latestHash))
        }

        return latestHash.isNotEmpty() && currentHash.isEmpty()
    }

    companion object {
        fun getDeviceInfo(): String {
            return """
                Kiwami Version: ${BuildConfig.VERSION_NAME}
                Device: $BRAND $DEVICE
                Architecture: ${getArch()}
                OS Version: $CODENAME $RELEASE ($SDK_INT)
            """.trimIndent()
        }

        private fun getArch(): String {
            SUPPORTED_ABIS.forEach {
                when (it) {
                    "arm64-v8a" -> return "aarch64"
                    "armeabi-v7a" -> return "arm"
                    "x86_64" -> return "x86_64"
                    "x86" -> return "i686"
                }
            }
            return System.getProperty("os.arch") ?: System.getProperty("os.product.cpu.abi")
            ?: "Unknown Architecture"
        }
    }

    override fun onResume() {
        ThemeManager(this).applyTheme()
        super.onResume()
    }
}
