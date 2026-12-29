package nox.kiwami

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnticipateInterpolator
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.doOnAttach
import androidx.core.view.updateLayoutParams
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import nox.kiwami.home.MainFeedPage
import nox.kiwami.home.MainFeed
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistHomeViewModel
import nox.kiwami.databinding.ActivityMainBinding
import nox.kiwami.databinding.DialogUserAgentBinding
import nox.kiwami.databinding.SplashScreenBinding
import nox.kiwami.home.AnimeFragment
import nox.kiwami.home.HomeFragment
import nox.kiwami.home.LoginFragment
import nox.kiwami.home.MangaFragment
import nox.kiwami.home.HomePanel
import nox.kiwami.home.MainNavigation
import nox.kiwami.home.OfflinePill
import nox.kiwami.media.MediaDetailsActivity
import nox.kiwami.notifications.TaskScheduler
import nox.kiwami.others.AppUpdater
import nox.kiwami.ui.CustomBottomDialog
import nox.kiwami.calc.CalcActivity
import nox.kiwami.profile.ProfileActivity
import nox.kiwami.profile.activity.FeedActivity
import nox.kiwami.profile.notification.NotificationActivity
import nox.kiwami.settings.AddRepositoryBottomSheet
import nox.kiwami.settings.ExtensionsActivity
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefManager.asLiveBool
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.settings.saving.SharedPreferenceBooleanLiveData
import nox.kiwami.settings.saving.internal.PreferenceKeystore
import nox.kiwami.settings.saving.internal.PreferencePackager
import nox.kiwami.themes.ThemeManager
import nox.kiwami.util.Logger
import nox.kiwami.util.customAlertDialog
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar
import eu.kanade.domain.source.service.SourcePreferences
import io.noties.markwon.Markwon
import io.noties.markwon.SoftBreakAddsNewLinePlugin
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.util.lang.launchIO
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.Serializable


class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var incognitoLiveData: SharedPreferenceBooleanLiveData
    private val scope = lifecycleScope
    private var load = false
    private var offlineMode = false


    @kotlin.OptIn(DelicateCoroutinesApi::class)
    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!isTaskRoot && intent.hasCategory(Intent.CATEGORY_LAUNCHER) && intent.action == Intent.ACTION_MAIN) {
            finish()
            return
        }

        if (!PrefManager.getVal<Boolean>(PrefName.OnboardingDone)) {
            startActivity(
                Intent(this, nox.kiwami.onboarding.OnboardingActivity::class.java)
            )
            finish()
            return
        }

        ThemeManager(this).applyTheme()

        val fragment = intent.getStringExtra("FRAGMENT_CLASS_NAME")

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (!CalcActivity.hasPermission) {
            val pin: String = PrefManager.getVal(PrefName.AppPassword)
            if (pin.isNotEmpty()) {
                ContextCompat.startActivity(
                    this@MainActivity,
                    Intent(this@MainActivity, CalcActivity::class.java)
                        .putExtra("code", pin)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
                    null
                )
                finish()
                return
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            TaskScheduler.scheduleSingleWork(this@MainActivity)
        }
        lifecycleScope.launch(Dispatchers.IO) {
            nox.kiwami.notifications.airing.AiringAlarmScheduler.restoreAll(applicationContext)
        }

        if (Intent.ACTION_VIEW == intent.action) {
            handleViewIntent(intent)
        }


        val offset = try {
            val statusBarHeightId = resources.getIdentifier("status_bar_height", "dimen", "android")
            resources.getDimensionPixelSize(statusBarHeightId)
        } catch (e: Exception) {
            statusBarHeight
        }
        val layoutParams = binding.incognito.layoutParams as ViewGroup.MarginLayoutParams
        layoutParams.topMargin = 11 * offset / 12
        binding.incognito.layoutParams = layoutParams

        incognitoLiveData = PrefManager.getLiveVal(
            PrefName.Incognito,
            false
        ).asLiveBool()
        incognitoLiveData.observe(this) {
            if (it) {
                val slideDownAnim = ObjectAnimator.ofFloat(
                    binding.incognito,
                    View.TRANSLATION_Y,
                    -(200f + statusBarHeight),
                    0f
                )
                slideDownAnim.duration = 200
                slideDownAnim.start()
                binding.incognito.visibility = View.VISIBLE
            } else {
                val slideUpAnim = ObjectAnimator.ofFloat(
                    binding.incognito,
                    View.TRANSLATION_Y,
                    0f,
                    -(200f + statusBarHeight)
                )
                slideUpAnim.duration = 200
                slideUpAnim.start()
                Handler(Looper.getMainLooper()).postDelayed({
                    binding.incognito.visibility = View.GONE
                }, 200)
            }
        }

        incognitoNotification(this)

        var doubleBackToExitPressedOnce = false
        onBackPressedDispatcher.addCallback(this) {
            if (doubleBackToExitPressedOnce) {
                finish()
            }
            doubleBackToExitPressedOnce = true
            snackString(this@MainActivity.getString(R.string.back_to_exit)).apply {
                this?.addCallback(object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                    override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                        super.onDismissed(transientBottomBar, event)
                        doubleBackToExitPressedOnce = false
                    }
                })
            }
        }

        binding.root.isMotionEventSplittingEnabled = false

        lifecycleScope.launch {
            val splash = SplashScreenBinding.inflate(layoutInflater)
            binding.root.addView(splash.root)
            splash.splashImage.play()

            kotlinx.coroutines.withTimeoutOrNull(2000L) {
                delay(650)
                while (currentFeed.value == null || !binding.mainFeed.isLaidOut) delay(32)
            }

            ObjectAnimator.ofFloat(
                splash.root,
                View.TRANSLATION_Y,
                0f,
                -splash.root.height.toFloat()
            ).apply {
                interpolator = AnticipateInterpolator()
                duration = 200L
                doOnEnd { binding.root.removeView(splash.root) }
                start()
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.remove()
            }
        }


        binding.root.doOnAttach {
            initActivity(this)
            lifecycleScope.launch {
                kotlinx.coroutines.android.awaitFrame()
                val updates = withContext(Dispatchers.IO) {
                    val preferences: SourcePreferences = Injekt.get()
                    preferences.animeExtensionUpdatesCount().get() > 0 ||
                        preferences.mangaExtensionUpdatesCount().get() > 0
                }
                if (updates && !isFinishing) {
                    snackString(R.string.extension_updates_available)
                        ?.setDuration(Snackbar.LENGTH_SHORT)
                        ?.setAction(R.string.review) {
                            startActivity(Intent(this@MainActivity, ExtensionsActivity::class.java))
                        }
                }
            }
            window.navigationBarColor = ContextCompat.getColor(this, android.R.color.transparent)
            val restored = savedInstanceState?.getInt("mainPage", -1)?.takeIf { it in 0..2 }
            selectedOption = restored ?: when {
                intent.getBooleanExtra("goToHome", false) -> 1
                fragment == AnimeFragment::class.java.name -> 0
                fragment == MangaFragment::class.java.name -> 2
                fragment != null -> 1
                else -> PrefManager.getVal<Int>(PrefName.DefaultStartUpTab).coerceIn(0, 2)
            }
            offlineMode = !isOnline(this) || Anilist.anilistDisabledSignal
            Anilist.getSavedToken()
            val navbar = nox.kiwami.home.WaveNavigation()
            navbar.initialize(selectedOption, offlineMode)
            bottomBar = navbar
            val sideButtons = nox.kiwami.home.HomeSideButtons(this)
            sideButtons.attach()
            @Suppress("DEPRECATION")
            (savedInstanceState?.getParcelable<Intent>("homeDestination")
                ?: supportFragmentManager.findFragmentByTag(nox.kiwami.media.DETAIL_SESSION)
                    ?.arguments?.getParcelable<Intent>("destination")
                ?: supportFragmentManager.findFragmentByTag("home.library")
                    ?.arguments?.getParcelable<Intent>("destination"))?.let {
                navbar.layer = nox.kiwami.home.HomeLayer(it, restored = true)
            }
            binding.mainProgressBar.visibility = View.GONE
            binding.mainFeed.setContent {
                nox.kiwami.ui.theme.KiwamiTheme {
                    androidx.compose.foundation.layout.Box {
                        nox.kiwami.home.HomeBackdrop(navbar) { MainFeed(currentFeed.value, disconnectedFeed.value) }
                        MainNavigation(navbar, sideButtons) {
                            navbar.layer?.let { layer ->
                                androidx.compose.runtime.key(layer) {
                                    HomePanel(navbar, layer, (currentFeed.value as? HomeFragment)?.header)
                                }
                            }
                        }
                    }
                }
            }
            navbar.onTabSelected = { index ->
                selectedOption = index
                scheduleFeed()
            }
            feedsReady = true
            displayFeed()
            OfflinePill(this, navbar, offlineMode) { disconnected ->
                offlineMode = disconnected
                displayFeed()
                if (!disconnected) {
                    val home: AnilistHomeViewModel by viewModels()
                    lifecycleScope.launch(Dispatchers.IO) { home.loadMain(this@MainActivity) }
                    Refresh.activity[1]?.postValue(true)
                }
            }.attach()
        }

        var launched = false
        intent.extras?.let { extras ->
            val fragmentToLoad = extras.getString("FRAGMENT_TO_LOAD")
            val mediaId = extras.getInt("mediaId", -1)
            val commentId = extras.getInt("commentId", -1)
            val activityId = extras.getInt("activityId", -1)

            if (fragmentToLoad != null && mediaId != -1 && commentId != -1) {
                val detailIntent = Intent(this, MediaDetailsActivity::class.java).apply {
                    putExtra("FRAGMENT_TO_LOAD", fragmentToLoad)
                    putExtra("mediaId", mediaId)
                    putExtra("commentId", commentId)
                }
                launched = true
                startActivity(detailIntent)
            } else if (fragmentToLoad == "FEED" && activityId != -1) {
                val feedIntent = Intent(this, FeedActivity::class.java).apply {
                    putExtra("FRAGMENT_TO_LOAD", "NOTIFICATIONS")
                    putExtra("activityId", activityId)
                }
                launched = true
                startActivity(feedIntent)
            } else if (fragmentToLoad == "NOTIFICATIONS" && activityId != -1) {
                Logger.log("MainActivity, onCreate: $activityId")
                val notificationIntent = Intent(this, NotificationActivity::class.java).apply {
                    putExtra("activityId", activityId)
                }
                launched = true
                startActivity(notificationIntent)
            }
        }
        val model: AnilistHomeViewModel by viewModels()

        if (!load && !launched) {
            scope.launch(Dispatchers.IO) {
                model.loadMain(this@MainActivity)
                val id = intent.extras?.getInt("mediaId", 0)?.takeIf { it != 0 }
                    ?: intent.extras?.getInt("media", 0) ?: 0
                val cont = intent.extras?.getBoolean("continue") ?: false
                val mediaType = intent.extras?.getString("mediaType")
                if (id != 0) {
                    val media = withContext(Dispatchers.IO) {
                        Anilist.query.getMedia(id, mediaType)
                    }
                    if (media != null) {
                        media.cameFromContinue = cont
                        startActivity(
                            Intent(this@MainActivity, MediaDetailsActivity::class.java)
                                .putExtra("media", media as Serializable)
                        )
                    } else {
                        snackString(this@MainActivity.getString(R.string.anilist_not_found))
                    }
                }
                val username = intent.extras?.getString("username")
                if (username != null) {
                    val nameInt = username.toIntOrNull()
                    if (nameInt != null) {
                        startActivity(
                            Intent(this@MainActivity, ProfileActivity::class.java)
                                .putExtra("userId", nameInt)
                        )
                    } else {
                        startActivity(
                            Intent(this@MainActivity, ProfileActivity::class.java)
                                .putExtra("username", username)
                        )
                    }
                }
            }
            load = true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!(PrefManager.getVal(PrefName.AllowOpeningLinks) as Boolean)) {
                CustomBottomDialog.newInstance().apply {
                    title = "Allow Kiwami to automatically open Anilist Links?"
                    val md = "Open settings & click +Add Links & select Anilist urls"
                    addView(TextView(this@MainActivity).apply {
                        val markWon =
                            Markwon.builder(this@MainActivity)
                                .usePlugin(SoftBreakAddsNewLinePlugin.create()).build()
                        markWon.setMarkdown(this, md)
                    })

                    setNegativeButton(this@MainActivity.getString(R.string.no)) {
                        PrefManager.setVal(PrefName.AllowOpeningLinks, true)
                        dismiss()
                    }

                    setPositiveButton(this@MainActivity.getString(R.string.yes)) {
                        PrefManager.setVal(PrefName.AllowOpeningLinks, true)
                        tryWith(true) {
                            startActivity(
                                Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS)
                                    .setData(Uri.parse("package:$packageName"))
                            )
                        }
                        dismiss()
                    }
                }.show(supportFragmentManager, "dialog")
            }
        }
        if (PrefManager.getVal<Boolean>(PrefName.CheckUpdate)) {
            lifecycleScope.launch(Dispatchers.IO) {
                AppUpdater.check(this@MainActivity)
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            nox.kiwami.changelog.WhatsNew.maybeShow(this@MainActivity)
        }
    }

    override fun onRestart() {
        super.onRestart()
        window.navigationBarColor = ContextCompat.getColor(this, android.R.color.transparent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("mainPage", selectedOption)
        bottomBarOrNull?.layer?.let {
            val tag = if (it.library) "home.library" else nox.kiwami.media.DETAIL_SESSION
            if (it.menu != null || supportFragmentManager.findFragmentByTag(tag) == null) {
                outState.putParcelable("homeDestination", it.destination)
            }
        }
        super.onSaveInstanceState(outState)
    }

    private fun handleViewIntent(intent: Intent) {
        val uri: Uri? = intent.data
        try {
            if (uri == null) {
                throw Exception("Uri is null")
            }
            val isRepoHost = uri.host == "add-repo" || uri.host == "extension-store"
            val schemeLower = uri.scheme?.lowercase() ?: ""
            if (isRepoHost && (schemeLower == "tachiyomi" || schemeLower == "aniyomi" || schemeLower == "novelyomi" || schemeLower == "mihon" || schemeLower == "kiwami")) {
                val url = uri.getQueryParameter("url") ?: throw Exception("No url for repo import")
                val (prefName, name) = when (schemeLower) {
                    "tachiyomi", "mihon" -> PrefName.MangaExtensionRepos to "Manga"
                    "aniyomi" -> PrefName.AnimeExtensionRepos to "Anime"
                    "novelyomi" -> PrefName.NovelExtensionRepos to "Novel"
                    "kiwami" -> {
                        val type = uri.getQueryParameter("type")?.lowercase()
                        when (type) {
                            "anime" -> PrefName.AnimeExtensionRepos to "Anime"
                            "novel" -> PrefName.NovelExtensionRepos to "Novel"
                            else -> PrefName.MangaExtensionRepos to "Manga"
                        }
                    }
                    else -> throw Exception("Invalid scheme")
                }
                val savedRepos: Set<String> = PrefManager.getVal(prefName)
                val newRepos = savedRepos.toMutableSet()
                AddRepositoryBottomSheet.addRepoWarning(this) {
                    newRepos.add(url)
                    PrefManager.setVal(prefName, newRepos)
                    toast("$name Extension Repo added")
                }
                return
            }
            if (uri.scheme.equals("kiwami", ignoreCase = true)) {
                startActivity(Intent(this, nox.kiwami.connections.anilist.UrlMedia::class.java).setData(uri))
                return
            }
            if (intent.type == null) return
            val jsonString =
                contentResolver.openInputStream(uri)?.readBytes()
                    ?: throw Exception("Error reading file")
            val name =
                DocumentFile.fromSingleUri(this, uri)?.name ?: "settings"
            if (name.endsWith(".sani")) {
                passwordAlertDialog { password ->
                    if (password != null) {
                        val salt = jsonString.copyOfRange(0, 16)
                        val encrypted = jsonString.copyOfRange(16, jsonString.size)
                        val decryptedJson = try {
                            PreferenceKeystore.decryptWithPassword(
                                password,
                                encrypted,
                                salt
                            )
                        } catch (e: Exception) {
                            toast("Incorrect password")
                            return@passwordAlertDialog
                        }
                        if (PreferencePackager.unpack(decryptedJson)) {
                            val newIntent = Intent(this, this.javaClass)
                            this.finish()
                            startActivity(newIntent)
                        }
                    } else {
                        toast("Password cannot be empty")
                    }
                }
            } else if (name.endsWith(".ani")) {
                val decryptedJson = jsonString.toString(Charsets.UTF_8)
                if (PreferencePackager.unpack(decryptedJson)) {
                    val newIntent = Intent(this, this.javaClass)
                    this.finish()
                    startActivity(newIntent)
                }
            } else {
                toast("Invalid file type")
            }
        } catch (e: Exception) {
            Logger.log(e)
            toast("Error importing settings")
        }
    }

    private fun passwordAlertDialog(callback: (CharArray?) -> Unit) {
        val password = CharArray(16).apply { fill('0') }

        val dialogView = DialogUserAgentBinding.inflate(layoutInflater).apply {
            userAgentTextBox.hint = "Password"
            subtitle.visibility = View.VISIBLE
            subtitle.text = getString(R.string.enter_password_to_decrypt_file)
        }
        customAlertDialog().apply {
            setTitle("Enter Password")
            setCustomView(dialogView.root)
            setPosButton(R.string.yes) {
                val editText = dialogView.userAgentTextBox
                if (editText.text?.isNotBlank() == true) {
                    editText.text?.toString()?.trim()?.toCharArray(password)
                    callback(password)
                } else {
                    toast("Password cannot be empty")
                }
            }
            setNegButton(R.string.cancel) {
                password.fill('0')
                callback(null)
            }
            show()
        }
    }

    internal val panelThemes by lazy { nox.kiwami.themes.ThemeManager(this) }
    private val libraryCache by viewModels<nox.kiwami.media.user.LibraryCache>()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            libraryCache.clearSnapshots()
            panelThemes.clearDetailContext()
        }
    }

    private val currentFeed = androidx.compose.runtime.mutableStateOf<MainFeedPage?>(null)
    private val disconnectedFeed = androidx.compose.runtime.mutableStateOf(false)
    private var feedsReady = false
    private var pendingFeed = false

    override fun onResumeFragments() {
        super.onResumeFragments()
        if (pendingFeed) displayFeed()
    }

    private var switchFeed: kotlinx.coroutines.Job? = null

    private fun scheduleFeed() {
        switchFeed?.cancel()
        switchFeed = lifecycleScope.launch {
            kotlinx.coroutines.android.awaitFrame()
            switchFeed = null
            if (!isFinishing && !isDestroyed) displayFeed()
        }
    }

    private fun displayFeed() {
        switchFeed?.cancel()
        switchFeed = null
        if (!feedsReady) return
        val manager = supportFragmentManager
        if (manager.isDestroyed) return
        pendingFeed = manager.isStateSaved
        if (pendingFeed) return
        val index = if (offlineMode) 1 else selectedOption
        val login = index == 1 && Anilist.token.isNullOrEmpty() && !Anilist.getSavedToken() &&
            !MalAuth.isLoggedIn && !PrefManager.getVal<Boolean>(PrefName.GuestMode)
        val tag = when {
            login -> "main-login"
            offlineMode -> "main-offline"
            else -> "main-feed-$index"
        }
        val existing = manager.findFragmentByTag(tag)
        if (existing != null && existing === currentFeed.value && disconnectedFeed.value == offlineMode &&
            existing.lifecycle.currentState == Lifecycle.State.RESUMED) return
        val target = existing ?: when {
            login -> LoginFragment()
            index == 0 -> AnimeFragment()
            index == 2 -> MangaFragment()
            else -> HomeFragment()
        }
        val tx = manager.beginTransaction().setReorderingAllowed(true)
        for (page in manager.fragments) {
            if (page === target) continue
            if (page.tag == "main-login") tx.remove(page)
            else if (page is MainFeedPage) {
                if (offlineMode || page.tag == "main-offline" || login) tx.remove(page)
                else tx.setMaxLifecycle(page, Lifecycle.State.CREATED)
            }
        }
        if (existing == null) {
            if (login) tx.add(R.id.loginHost, target, tag) else tx.add(target, tag)
        }
        tx.setMaxLifecycle(target, Lifecycle.State.RESUMED)
        nox.kiwami.util.renderTrace("Kiwami.feed.activate") { tx.commitNow() }
        binding.loginHost.visibility = if (login) View.VISIBLE else View.GONE
        disconnectedFeed.value = offlineMode
        currentFeed.value = target as? MainFeedPage
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("goToHome", false)) {
            selectedOption = 1
            if (offlineMode) {
                bottomBarOrNull?.initialize(1, true)
                displayFeed()
            } else {
                bottomBarOrNull?.selectTabAt(1)
                if (currentFeed.value !is HomeFragment) displayFeed()
            }
        }
        if (Intent.ACTION_VIEW == intent.action) {
            handleViewIntent(intent)
        }
        handleIncomingExtras(intent)
    }

    private fun handleIncomingExtras(targetIntent: Intent) {
        targetIntent.extras?.let { extras ->
            val fragmentToLoad = extras.getString("FRAGMENT_TO_LOAD")
            val mediaId = extras.getInt("mediaId", -1)
            val commentId = extras.getInt("commentId", -1)
            val activityId = extras.getInt("activityId", -1)

            if (fragmentToLoad != null && mediaId != -1 && commentId != -1) {
                val detailIntent = Intent(this, MediaDetailsActivity::class.java).apply {
                    putExtra("FRAGMENT_TO_LOAD", fragmentToLoad)
                    putExtra("mediaId", mediaId)
                    putExtra("commentId", commentId)
                }
                startActivity(detailIntent)
                return
            } else if (fragmentToLoad == "FEED" && activityId != -1) {
                val feedIntent = Intent(this, FeedActivity::class.java).apply {
                    putExtra("FRAGMENT_TO_LOAD", "NOTIFICATIONS")
                    putExtra("activityId", activityId)
                }
                startActivity(feedIntent)
                return
            } else if (fragmentToLoad == "NOTIFICATIONS" && activityId != -1) {
                val notificationIntent = Intent(this, NotificationActivity::class.java).apply {
                    putExtra("activityId", activityId)
                }
                startActivity(notificationIntent)
                return
            }

            val id = extras.getInt("mediaId", 0).takeIf { it != 0 }
                ?: extras.getInt("media", 0)
            val cont = extras.getBoolean("continue", false)
            val mediaType = extras.getString("mediaType")
            if (id > 0) {
                scope.launch(Dispatchers.IO) {
                    val media = Anilist.query.getMedia(id, mediaType)
                    if (media != null) {
                        media.cameFromContinue = cont
                        startActivity(
                            Intent(this@MainActivity, MediaDetailsActivity::class.java)
                                .putExtra("media", media as java.io.Serializable)
                        )
                    } else {
                        snackString(this@MainActivity.getString(R.string.anilist_not_found))
                    }
                }
            }
            val username = extras.getString("username")
            if (username != null) {
                val nameInt = username.toIntOrNull()
                if (nameInt != null) {
                    startActivity(
                        Intent(this@MainActivity, ProfileActivity::class.java)
                            .putExtra("userId", nameInt)
                    )
                } else {
                    startActivity(
                        Intent(this@MainActivity, ProfileActivity::class.java)
                            .putExtra("username", username)
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        clearBottomBar()
    }
}
