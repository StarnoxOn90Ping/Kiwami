package nox.kiwami.settings

import nox.kiwami.settings.saving.PrefName
import android.content.Intent
import android.graphics.drawable.GradientDrawable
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
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.google.android.material.color.MaterialColors
import nox.kiwami.BuildConfig
import nox.kiwami.Mapper
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.settings.profile.LocalProfileImages
import nox.kiwami.settings.profile.ProfileImageSheet
import nox.kiwami.client
import nox.kiwami.copyToClipboard
import nox.kiwami.databinding.ActivitySettingsBinding
import nox.kiwami.databinding.ItemSettingsShortcutBinding
import nox.kiwami.initActivity
import nox.kiwami.navBarHeight
import nox.kiwami.openLinkInBrowser
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.startMainActivity
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toPx
import nox.kiwami.toast
import nox.kiwami.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive


class SettingsActivity : AppCompatActivity(), ProfileImageSheet.Listener {
    lateinit var binding: ActivitySettingsBinding
    private lateinit var refreshPages: () -> Unit
    private lateinit var refreshSearch: (String) -> Unit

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

                setOnLongClickListener {
                    copyToClipboard(getDeviceInfo(), false)
                    toast(getString(R.string.copied_device_info))
                    return@setOnLongClickListener true
                }
            }
            checkIfOutdated()
            setupInsets()
            styleHeader()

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

            val goBack = View.OnClickListener {
                if (settingsSearchBarText.text?.isNotBlank() == true) {
                    settingsSearchBarText.setText("")
                } else {
                    onBackPressedDispatcher.onBackPressed()
                }
            }
            settingsBack.setOnClickListener(goBack)
            settingsResultsBack.setOnClickListener(goBack)

            fun pages() = SettingsAdapter(
                arrayListOf(
                    pageRow(R.string.linking_settings, R.string.settings_short_linking, R.drawable.ic_settings_linking, LinkingSettingsActivity::class.java),
                    pageRow(R.string.settings_library_title, R.string.settings_library_desc, R.drawable.ic_round_library_books_24, SettingsLibraryActivity::class.java),
                    spacer(),
                    pageRow(R.string.ui_settings, R.string.settings_short_ui, R.drawable.ic_settings_ui, UserInterfaceSettingsActivity::class.java),
                    spacer(),
                    *(if (PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)) arrayOf(
                        pageRow(R.string.settings_watching, R.string.settings_short_anime, R.drawable.ic_settings_anime, SettingsAnimeActivity::class.java),
                        pageRow(R.string.settings_reading, R.string.settings_short_manga, R.drawable.ic_settings_manga, SettingsMangaActivity::class.java),
                        pageRow(R.string.reader_settings, R.string.media_reader_summary, R.drawable.ic_round_reader_settings, ReaderSettingsActivity::class.java),
                        spacer()
                    ) else emptyArray<Settings>()),
                    pageRow(R.string.quick_load, R.string.settings_short_quick_load, R.drawable.ic_settings_quickload, QuickLoadSettingsActivity::class.java),
                    pageRow(R.string.settings_privacy_title, R.string.settings_privacy_desc, R.drawable.ic_round_lock_24, SettingsPrivacyActivity::class.java),
                    spacer(),
                    pageRow(R.string.notifications, R.string.settings_short_notifications, R.drawable.ic_settings_notifications, SettingsNotificationActivity::class.java),
                    pageRow(R.string.addons, R.string.settings_short_addons, R.drawable.ic_settings_addons, SettingsAddonActivity::class.java),
                    pageRow(R.string.streak_settings, R.string.settings_short_streaks, R.drawable.ic_settings_streak, StreakSettingsActivity::class.java),
                    pageRow(R.string.about, R.string.settings_short_about, R.drawable.ic_settings_about, SettingsAboutActivity::class.java)
                ).apply { removeAll { !it.isVisible } },
                grouped = true
            )

            var mainAdapter = pages()
            var extensions = PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)
            refreshPages = {
                val enabled = PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)
                if (enabled != extensions) {
                    extensions = enabled
                    mainAdapter = pages()
                    if (settingsSearchBarText.text.isNullOrBlank()) settingsRecyclerView.adapter = mainAdapter
                }
            }
            val searchAdapter = nox.kiwami.settings.search.SettingsSearchAdapter(emptyList())

            settingsRecyclerView.apply {
                adapter = mainAdapter
                layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
                setHasFixedSize(true)
            }

            refreshSearch = { query ->
                if (query.isNotEmpty()) {
                    val results = nox.kiwami.settings.search.SettingsRegistry.search(context, query)
                    if (results.isNotEmpty()) {
                        searchAdapter.updateResults(results)
                        settingsRecyclerView.adapter = searchAdapter
                        settingsRecyclerView.visibility = View.VISIBLE
                        settingsEmptyLayout.visibility = View.GONE
                        settingsResultsTitle.text = resources.getQuantityString(
                            R.plurals.settings_results_count, results.size, results.size
                        )
                    } else {
                        settingsRecyclerView.visibility = View.GONE
                        settingsEmptyLayout.visibility = View.VISIBLE
                        settingsResultsTitle.setText(R.string.no_settings_found)
                    }
                    settingsFooterLayout.visibility = View.GONE
                    settingsHeaderGroup.visibility = View.GONE
                    if (settingsResultsBar.visibility != View.VISIBLE) {
                        settingsResultsBar.alpha = 0f
                        settingsResultsBar.visibility = View.VISIBLE
                        settingsResultsBar.animate().alpha(1f).setDuration(200L).start()
                    }
                    settingsScroll.updatePadding(top = statusBarHeight + 58.toPx)
                } else {
                    settingsRecyclerView.adapter = mainAdapter
                    settingsRecyclerView.visibility = View.VISIBLE
                    settingsEmptyLayout.visibility = View.GONE
                    settingsFooterLayout.visibility = View.VISIBLE
                    settingsHeaderGroup.visibility = View.VISIBLE
                    settingsResultsBar.visibility = View.GONE
                    settingsScroll.updatePadding(top = 0)
                }
                settingsScroll.scrollTo(0, 0)
                updateClearButton(query.isNotEmpty())
                settingsRecyclerView.alpha = 0.4f
                settingsRecyclerView.animate().alpha(1f).setDuration(160L).start()
            }
            settingsSearchBarText.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s?.toString()?.trim() ?: ""
                    refreshSearch(query)
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })

            setupSearchBar()

            loginDiscord.setOnClickListener {
                openLinkInBrowser(getString(R.string.discord))
            }
            loginGithub.setOnClickListener {
                openLinkInBrowser(getString(R.string.github))
            }


            bindProfile()
            popLogo(settingsLogo)
            val openProfileSheet = View.OnClickListener {
                ProfileImageSheet().show(supportFragmentManager, "profile_images")
            }
            settingsLogo.setOnClickListener(openProfileSheet)
            settingsProfileEdit.setOnClickListener(openProfileSheet)
        }
    }

    override fun onProfileImagesChanged() {
        bindProfile()
    }

    private fun bindProfile() {
        loadProfileImage()
        loadBanner()
        binding.settingsUserName.text =
            Anilist.username?.takeIf { it.isNotBlank() } ?: getString(R.string.settings_guest)
    }

    private fun loadBanner() {
        val banner = LocalProfileImages.get(this, LocalProfileImages.Kind.BANNER)
        if (banner != null) {
            Glide.with(this).load(banner).centerCrop().into(binding.settingsBanner)
        } else {
            Glide.with(this).clear(binding.settingsBanner)
            binding.settingsBanner.setImageDrawable(defaultBanner())
        }
    }

    private fun themeColor(attr: Int): Int = MaterialColors.getColor(binding.root, attr)

    private fun defaultBanner(): GradientDrawable {
        val background = themeColor(android.R.attr.colorBackground)
        val primary = themeColor(androidx.appcompat.R.attr.colorPrimary)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ColorUtils.blendARGB(background, primary, 0.4f),
                ColorUtils.blendARGB(background, primary, 0.14f),
                background
            )
        )
    }

    private fun styleHeader() {
        val background = themeColor(android.R.attr.colorBackground)
        binding.apply {
            settingsBannerFade.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(background, 90),
                    ColorUtils.setAlphaComponent(background, 0),
                    background
                )
            )
            settingsBack.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(background, 140))
            }
            settingsAvatarRing.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(background)
            }
            settingsBottomFade.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(ColorUtils.setAlphaComponent(background, 0), background)
            )
            SettingsCardStyle.card(settingsShortcuts, top = true, bottom = true)
        }
    }

    private var clearShown = false
    private var pillStroke: GradientDrawable? = null

    private fun updateClearButton(show: Boolean) {
        if (show == clearShown) return
        clearShown = show
        val clear = binding.settingsSearchClear
        clear.animate().cancel()
        if (show) {
            clear.alpha = 0f
            clear.scaleX = 0.4f
            clear.scaleY = 0.4f
            clear.visibility = View.VISIBLE
            clear.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220L)
                .setInterpolator(OvershootInterpolator()).start()
            val icon = binding.settingsSearchIcon
            icon.animate().cancel()
            icon.scaleX = 0.75f
            icon.scaleY = 0.75f
            icon.animate().scaleX(1f).scaleY(1f).setDuration(260L)
                .setInterpolator(OvershootInterpolator(3f)).start()
        } else {
            clear.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(140L)
                .withEndAction { if (!clearShown) clear.visibility = View.GONE }.start()
        }
    }

    private fun setupSearchBar() {
        val background = themeColor(android.R.attr.colorBackground)
        val onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface)
        val primary = themeColor(androidx.appcompat.R.attr.colorPrimary)
        val idleStroke = ColorUtils.setAlphaComponent(primary, 80)
        val pill = binding.settingsSearchPill
        val stroke = GradientDrawable().apply {
            setColor(ColorUtils.blendARGB(background, onSurface, 0.10f))
            cornerRadius = 28.toPx.toFloat()
            setStroke(1.toPx, idleStroke)
        }
        pillStroke = stroke
        pill.background = stroke
        pill.elevation = 8.toPx.toFloat()

        pill.translationY = 90.toPx.toFloat()
        pill.alpha = 0f
        pill.animate().translationY(0f).alpha(1f).setStartDelay(150L).setDuration(480L)
            .setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()

        binding.settingsSearchBarText.setOnFocusChangeListener { _, focused ->
            val fromWidth = if (focused) 1f else 2f
            val toWidth = if (focused) 2f else 1f
            val fromColor = if (focused) idleStroke else primary
            val toColor = if (focused) primary else idleStroke
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 220L
                addUpdateListener {
                    val t = it.animatedFraction
                    stroke.setStroke(
                        ((fromWidth + (toWidth - fromWidth) * t) * resources.displayMetrics.density).toInt(),
                        ColorUtils.blendARGB(fromColor, toColor, t)
                    )
                }
                start()
            }
            pill.animate().setStartDelay(0L).translationZ(if (focused) 8.toPx.toFloat() else 0f)
                .scaleX(if (focused) 1.015f else 1f).scaleY(if (focused) 1.015f else 1f)
                .setDuration(220L).start()
            binding.settingsSearchIcon.animate().cancel()
            binding.settingsSearchIcon.animate().scaleX(if (focused) 1.15f else 1f)
                .scaleY(if (focused) 1.15f else 1f).setDuration(220L)
                .setInterpolator(OvershootInterpolator()).start()
        }

        binding.settingsSearchBarText.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                view.clearFocus()
                androidx.core.view.WindowCompat.getInsetsController(window, view)
                    .hide(WindowInsetsCompat.Type.ime())
                true
            } else {
                false
            }
        }

        binding.settingsSearchClear.setOnClickListener {
            binding.settingsSearchBarText.setText("")
        }
    }

    private fun buildShortcuts() {
        val extensions = PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled)
        val downloads = extensions && PrefManager.getVal<Boolean>(PrefName.DownloaderEnabled)
        val container = binding.settingsShortcuts
        container.removeAllViews()
        val items = listOf(
            Triple(R.string.settings_shortcut_accounts, R.drawable.ic_settings_accounts, SettingsAccountActivity::class.java),
            Triple(R.string.settings_shortcut_theme, R.drawable.ic_settings_theme, SettingsThemeActivity::class.java),
            if (extensions) {
                Triple(R.string.settings_shortcut_player, R.drawable.ic_round_video_settings_24, PlayerSettingsActivity::class.java)
            } else {
                Triple(R.string.settings_library_title, R.drawable.ic_round_library_books_24, SettingsLibraryActivity::class.java)
            },
            Triple(
                if (downloads) R.string.settings_shortcut_downloads else R.string.settings_shortcut_data,
                if (downloads) R.drawable.ic_download_24 else R.drawable.ic_settings_data,
                nox.kiwami.settings.data.SettingsDataActivity::class.java
            )
        )
        items.forEach { (label, icon, target) ->
            val item = ItemSettingsShortcutBinding.inflate(layoutInflater, container, false)
            item.shortcutLabel.setText(label)
            item.shortcutIcon.setImageResource(icon)
            item.shortcutIcon.imageTintList =
                android.content.res.ColorStateList.valueOf(themeColor(androidx.appcompat.R.attr.colorPrimary))
            SettingsCardStyle.tile(item.shortcutIcon, true)
            item.root.setOnClickListener { startActivity(Intent(this, target)) }
            container.addView(item.root)
        }
    }

    private fun setupInsets() {
        binding.apply {
            settingsBannerBox.updateLayoutParams<ViewGroup.LayoutParams> {
                height = 128.toPx + statusBarHeight
            }
            settingsBack.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight + 8.toPx
            }
            settingsResultsBar.updatePadding(top = statusBarHeight + 8.toPx)
            applyBottomInset(0)
            ViewCompat.setOnApplyWindowInsetsListener(settingsContainer) { _, insets ->
                applyBottomInset(insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
                insets
            }
        }
    }

    private fun applyBottomInset(imeBottom: Int) {
        val bottom = maxOf(navBarHeight, imeBottom)
        binding.apply {
            settingsSearchContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = bottom + 16.toPx
            }
            settingsBottomFade.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = imeBottom
            }
            settingsScroll.updatePadding(bottom = bottom + 112.toPx)
        }
    }

    private fun spacer() = Settings(
        type = 4,
        name = "",
        desc = "",
        icon = 0
    )

    private fun loadProfileImage() {
        val custom = LocalProfileImages.get(this, LocalProfileImages.Kind.AVATAR)
        val source: Any = custom ?: Anilist.avatar ?: R.drawable.kiwami_icon_round
        Glide.with(this).load(source).circleCrop().into(binding.settingsLogo)
    }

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
                            binding.settingsVersion.setOnClickListener {
                                openLinkInBrowser("https://github.com/StarnoxOn90Ping/Kiwami/releases/latest")
                            }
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
        refreshPages()
        buildShortcuts()
        val query = binding.settingsSearchBarText.text?.toString()?.trim().orEmpty()
        if (query.isNotEmpty()) refreshSearch(query)
        bindProfile()
    }
}
