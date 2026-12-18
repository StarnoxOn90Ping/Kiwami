package nox.kiwami.settings

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import nox.kiwami.blurImage
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.home.LoginSheetFragment
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.discord.Discord
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.connections.mal.MalConfig
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.databinding.ActivitySettingsAccountsBinding
import nox.kiwami.initActivity
import nox.kiwami.loadImage
import nox.kiwami.navBarHeight
import nox.kiwami.openLinkInBrowser
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.snackString
import nox.kiwami.startMainActivity
import nox.kiwami.statusBarHeight
import nox.kiwami.themes.ThemeManager
import kotlinx.coroutines.launch

class SettingsAccountActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsAccountsBinding
    private var highlightKey: String? = null
    private val restartMainActivity = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = startMainActivity(this@SettingsAccountActivity)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)

        binding = ActivitySettingsAccountsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        highlightKey =
            intent.getStringExtra(nox.kiwami.settings.search.SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY)

        binding.apply {
            settingsAccountsLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = statusBarHeight
                bottomMargin = navBarHeight
            }
            accountSettingsBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
            settingsRecyclerView.layoutManager =
                LinearLayoutManager(this@SettingsAccountActivity, LinearLayoutManager.VERTICAL, false)
        }

        refreshPills()
        refreshSettingsList()

        if (Discord.token != null) {
            lifecycleScope.launch {
                if (Discord.refreshProfile()) refreshPills()
            }
        }
    }

    private var malProfileRequested = false

    private fun refreshPills() {
        val context = this
        binding.apply {
            if (Anilist.token != null) {
                settingsAnilistLogin.setText(R.string.logout)
                settingsAnilistLogin.setOnClickListener {
                    Anilist.removeSavedToken()
                    restartMainActivity.isEnabled = true
                    refreshPills()
                    refreshSettingsList()
                }
                settingsAnilistUsername.visibility = View.VISIBLE
                settingsAnilistUsername.text = Anilist.username
                settingsAnilistAvatar.loadImage(Anilist.avatar)
                settingsAnilistAvatar.setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    val anilistLink = getString(
                        R.string.anilist_link,
                        PrefManager.getVal<String>(PrefName.AnilistUserName)
                    )
                    openLinkInBrowser(anilistLink)
                }

                if (Anilist.bg != null) {
                    settingsAnilistBanner.visibility = View.VISIBLE
                    settingsAnilistScrim.visibility = View.VISIBLE
                    settingsAnilistBanner.loadImage(Anilist.bg)
                } else {
                    settingsAnilistBanner.visibility = View.GONE
                    settingsAnilistScrim.visibility = View.GONE
                }
            } else {
                settingsAnilistAvatar.setImageResource(R.drawable.ic_round_person_24)
                settingsAnilistAvatar.setOnClickListener(null)
                settingsAnilistUsername.visibility = View.GONE
                settingsAnilistBanner.visibility = View.GONE
                settingsAnilistScrim.visibility = View.GONE
                settingsAnilistLogin.setText(R.string.login)
                settingsAnilistLogin.setOnClickListener {
                    LoginSheetFragment.newInstance(false).show(supportFragmentManager, "login_sheet")
                }
            }

            if (Discord.token != null) {
                val id = PrefManager.getVal(PrefName.DiscordId, null as String?)
                val avatar = PrefManager.getVal(PrefName.DiscordAvatar, null as String?)
                val banner = PrefManager.getVal(PrefName.DiscordBanner, null as String?)
                val bannerColor = PrefManager.getVal(PrefName.DiscordBannerColor, null as String?)
                val username = PrefManager.getVal(PrefName.DiscordUserName, null as String?)

                settingsDiscordLogo.visibility = View.VISIBLE
                settingsDiscordUsername.visibility = View.VISIBLE
                settingsDiscordUsername.text =
                    username?.takeIf { it.isNotBlank() } ?: getString(R.string.username)
                settingsDiscordLogin.setText(R.string.logout)
                settingsDiscordLogin.setOnClickListener {
                    Discord.removeSavedToken(context)
                    restartMainActivity.isEnabled = true
                    refreshPills()
                    refreshSettingsList()
                }

                val avatarUrl = Discord.avatarUrl(id, avatar)
                if (avatarUrl != null) {
                    ImageViewCompat.setImageTintList(settingsDiscordAvatar, null)
                    settingsDiscordAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
                    settingsDiscordAvatar.loadImage(avatarUrl)
                    settingsDiscordAvatar.setOnClickListener {
                        it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        openLinkInBrowser(getString(R.string.discord_link, id))
                    }
                } else {
                    showAvatarPlaceholder()
                    settingsDiscordAvatar.setOnClickListener(null)
                }

                val bannerUrl = Discord.bannerUrl(id, banner)
                val color = bannerColor?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { Color.parseColor(it) }.getOrNull() }
                when {
                    bannerUrl != null -> {
                        settingsDiscordBannerColor.visibility = View.GONE
                        settingsDiscordBanner.visibility = View.VISIBLE
                        settingsDiscordScrim.visibility = View.VISIBLE
                        settingsDiscordBanner.loadImage(bannerUrl)
                    }

                    color != null -> {
                        settingsDiscordBanner.visibility = View.GONE
                        settingsDiscordBannerColor.setBackgroundColor(color)
                        settingsDiscordBannerColor.visibility = View.VISIBLE
                        settingsDiscordScrim.visibility = View.VISIBLE
                    }

                    else -> {
                        settingsDiscordBanner.visibility = View.GONE
                        settingsDiscordBannerColor.visibility = View.GONE
                        settingsDiscordScrim.visibility = View.GONE
                    }
                }
            } else {
                settingsDiscordLogo.visibility = View.VISIBLE
                settingsDiscordUsername.visibility = View.GONE
                settingsDiscordBanner.visibility = View.GONE
                settingsDiscordBannerColor.visibility = View.GONE
                settingsDiscordScrim.visibility = View.GONE
                showAvatarPlaceholder()
                settingsDiscordAvatar.setOnClickListener(null)
                settingsDiscordLogin.setText(R.string.login)
                settingsDiscordLogin.setOnClickListener {
                    Discord.warning(context).show(supportFragmentManager, "dialog")
                }
            }

            if (MalConfig.isConfigured) {
                settingsMalCard.visibility = View.VISIBLE
                if (MalAuth.isLoggedIn) {
                    settingsMalLogin.setText(R.string.logout)
                    settingsMalLogin.setOnClickListener {
                        MalAuth.logout()
                        MalProfile.clear()
                        restartMainActivity.isEnabled = true
                        refreshPills()
                        refreshSettingsList()
                    }
                    settingsMalUsername.visibility = View.VISIBLE
                    settingsMalUsername.text = MalProfile.name ?: getString(R.string.mal_title)
                    val picture = MalProfile.picture
                    if (picture != null) {
                        settingsMalAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
                        settingsMalAvatar.loadImage(picture)
                        settingsMalBanner.visibility = View.VISIBLE
                        settingsMalScrim.visibility = View.VISIBLE
                        blurImage(settingsMalBanner, picture)
                    } else {
                        settingsMalAvatar.setImageResource(R.drawable.ic_round_person_24)
                        settingsMalBanner.visibility = View.GONE
                        settingsMalScrim.visibility = View.GONE
                    }
                    if (MalProfile.name == null && !malProfileRequested) {
                        malProfileRequested = true
                        lifecycleScope.launch {
                            val loaded = withContext(Dispatchers.IO) { MalProfile.refresh() }
                            if (loaded) refreshPills()
                        }
                    }
                } else {
                    settingsMalAvatar.setImageResource(R.drawable.ic_round_person_24)
                    settingsMalUsername.visibility = View.GONE
                    settingsMalBanner.visibility = View.GONE
                    settingsMalScrim.visibility = View.GONE
                    settingsMalLogin.setText(R.string.login)
                    settingsMalLogin.setOnClickListener {
                        MalAuth.startLogin(context)
                    }
                }
            } else {
                settingsMalCard.visibility = View.GONE
            }
        }
    }

    private fun showAvatarPlaceholder() {
        binding.settingsDiscordAvatar.apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(R.drawable.ic_round_person_24)
            ImageViewCompat.setImageTintList(this, null)
        }
    }

    private fun refreshSettingsList() {
        val context = this
        val key = highlightKey
        highlightKey = null
        binding.settingsRecyclerView.adapter = SettingsAdapter(
            arrayListOf(
                Settings(
                    type = 1,
                    name = getString(R.string.anilist_settings),
                    desc = getString(R.string.alsettings_desc),
                    icon = R.drawable.ic_anilist,
                    onClick = {
                        lifecycleScope.launch {
                            Anilist.query.getUserData()
                            startActivity(Intent(context, AnilistSettingsActivity::class.java))
                        }
                    },
                    isActivity = true,
                    isVisible = Anilist.token != null
                ),
                Settings(
                    type = 1,
                    name = getString(R.string.mal_settings),
                    desc = getString(R.string.mal_settings_desc),
                    icon = R.drawable.ic_round_sync_24,
                    onClick = {
                        startActivity(Intent(context, MalSettingsActivity::class.java))
                    },
                    isActivity = true,
                    isVisible = MalConfig.isConfigured && MalAuth.isLoggedIn
                ),
                Settings(
                    type = 1,
                    name = getString(R.string.transfer_settings),
                    desc = getString(R.string.transfer_settings_desc),
                    icon = R.drawable.swap_horizontal_circle_24,
                    onClick = {
                        startActivity(Intent(context, TransferSettingsActivity::class.java))
                    },
                    isActivity = true,
                    isVisible = MalConfig.isConfigured && MalAuth.isLoggedIn
                ),
                Settings(
                    type = 1,
                    name = getString(R.string.discord_settings),
                    desc = getString(R.string.discord_settings_desc),
                    icon = R.drawable.ic_discord,
                    onClick = {
                        startActivity(Intent(context, DiscordSettingsActivity::class.java))
                    },
                    isActivity = true
                ),
                Settings(
                    type = 2,
                    name = getString(R.string.comments_button),
                    desc = getString(R.string.comments_button_desc),
                    icon = R.drawable.ic_round_comment_24,
                    isChecked = PrefManager.getVal<Int>(PrefName.CommentsEnabled) == 1,
                    switch = { isChecked, _ ->
                        PrefManager.setVal(PrefName.CommentsEnabled, if (isChecked) 1 else 2)
                        reload()
                    },
                    isVisible = Anilist.token != null
                ),
            ),
            highlightKey = key
        )
    }

    fun reload() {
        snackString(getString(R.string.restart_app_extra))
    }
}
