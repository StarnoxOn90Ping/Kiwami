package nox.kiwami

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentCallbacks2
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import nox.kiwami.media.CarouselLogoResolver
import nox.kiwami.media.images.CustomMediaImages
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import nox.kiwami.addons.download.DownloadAddonManager
import nox.kiwami.connections.mal.MalAuth
import nox.kiwami.media.images.ImageSources
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.connections.comments.CommentsAPI
import nox.kiwami.connections.crashlytics.CrashlyticsInterface
import nox.kiwami.connections.discord.Discord
import nox.kiwami.connections.discord.RPC
import nox.kiwami.connections.discord.RPCManager
import nox.kiwami.download.DownloadsManager
import nox.kiwami.notifications.TaskScheduler
import nox.kiwami.util.DisabledReports
import nox.kiwami.parsers.AnimeSources
import nox.kiwami.parsers.MangaSources
import nox.kiwami.parsers.NovelSources
import nox.kiwami.parsers.novel.NovelExtensionManager
import nox.kiwami.settings.SettingsActivity
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.util.FinalExceptionHandler
import nox.kiwami.util.Logger
import com.google.android.material.color.DynamicColors
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nox.kiwami.core.metro.GraphProvider
import nox.kiwami.di.AppGraph
import nox.kiwami.di.injekt.MetroInteropModule
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.createGraphFactory
import logcat.AndroidLogcatLogger
import logcat.LogPriority
import logcat.LogcatLogger
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get


@SuppressLint("StaticFieldLeak")
class App : Application(), GraphProvider<AppGraph>, coil3.SingletonImageLoader.Factory {

    override fun newImageLoader(context: android.content.Context) =
        nox.kiwami.media.images.createImageLoader(context)

    override val graph: AppGraph by lazy {
        createGraphFactory<AppGraph.Factory>().create(context = this)
    }

    @Inject lateinit var interopModule: MetroInteropModule

    private lateinit var animeExtensionManager: AnimeExtensionManager
    private lateinit var mangaExtensionManager: MangaExtensionManager
    private lateinit var novelExtensionManager: NovelExtensionManager
    private lateinit var downloadAddonManager: DownloadAddonManager

    init {
        instance = this
    }

    val mFTActivityLifecycleCallbacks = FTActivityLifecycleCallbacks()

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        PrefManager.init(this)
        graph.inject(this)
        Injekt.importModule(interopModule)

        val crashlytics =
            nox.kiwami.connections.crashlytics.CrashlyticsFactory.createCrashlytics()
        Injekt.addSingletonFactory<CrashlyticsInterface> { crashlytics }
        crashlytics.initialize(this)
        Logger.init(this)
        Thread.setDefaultUncaughtExceptionHandler(FinalExceptionHandler())
        Logger.log(Log.WARN, "App: Logging started")


        val useMaterialYou: Boolean = PrefManager.getVal(PrefName.UseMaterialYou)
        if (useMaterialYou) {
            DynamicColors.applyToActivitiesIfAvailable(this)
        }
        registerActivityLifecycleCallbacks(mFTActivityLifecycleCallbacks)
        nox.kiwami.home.pill.WatchTimeTracker.install(this)

        crashlytics.setCrashlyticsCollectionEnabled(!DisabledReports)

        val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        applicationScope.launch(Dispatchers.IO) {
            crashlytics.setCustomKey("device Info", SettingsActivity.getDeviceInfo())
            setupNotificationChannels()
        }

        initializeNetwork()
        val lowRam = getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        val catalogSlots = Semaphore(if (lowRam) 1 else 2)
        applicationScope.launch(Dispatchers.IO) {
            try {
                CustomMediaImages.warmIndex()
            } catch (e: Exception) {
                Logger.log(e)
            }
        }

        if (!LogcatLogger.isInstalled) {
            LogcatLogger.install(AndroidLogcatLogger(LogPriority.WARN))
        }

        applicationScope.launch(Dispatchers.IO) {
            animeExtensionManager = Injekt.get()
            launch {
                delay(1500)
                catalogSlots.withPermit { animeExtensionManager.findAvailableExtensions() }
            }
            AnimeSources.init(animeExtensionManager.installedExtensionsFlow, animeExtensionManager)
        }
        applicationScope.launch(Dispatchers.IO) {
            mangaExtensionManager = Injekt.get()
            launch {
                delay(1500)
                catalogSlots.withPermit { mangaExtensionManager.findAvailableExtensions() }
            }
            MangaSources.init(mangaExtensionManager.installedExtensionsFlow, mangaExtensionManager)
        }
        applicationScope.launch(Dispatchers.IO) {
            novelExtensionManager = Injekt.get()
            launch {
                delay(1500)
                catalogSlots.withPermit { novelExtensionManager.findAvailableExtensions() }
            }
            NovelSources.init(novelExtensionManager.allInstalledExtensionsFlow)
        }
        applicationScope.launch(Dispatchers.IO) {
            downloadAddonManager = Injekt.get()
            downloadAddonManager.init()
            if (PrefManager.getVal<Int>(PrefName.CommentsEnabled) == 1) {
                CommentsAPI.fetchAuthToken(this@App)
            }

            val useAlarmManager = PrefManager.getVal<Boolean>(PrefName.UseAlarmManager)
            val scheduler = TaskScheduler.create(this@App, useAlarmManager)
            try {
                scheduler.scheduleAllTasks(this@App)
            } catch (e: IllegalStateException) {
                Logger.log("Failed to schedule tasks")
                Logger.log(e)
            }
            try {
                nox.kiwami.settings.data.AutoBackupWorker.schedule(
                    this@App,
                    PrefManager.getVal(PrefName.AutoBackupInterval)
                )
            } catch (e: Exception) {
                Logger.log("Failed to schedule auto backup: ${e.message}")
            }
            try {
                nox.kiwami.connections.sync.AnilistSyncWorker.enqueueFlush(this@App)
            } catch (e: Exception) {
                Logger.log("Failed to schedule anilist sync: ${e.message}")
            }
            try {
                if (MalAuth.isLoggedIn) {
                    MalSyncWorker.enqueueFlush(this@App)
                }
            } catch (e: Exception) {
                Logger.log("Failed to schedule mal sync: ${e.message}")
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            try {
                ImageSources.load()
            } catch (e: Exception) {
                Logger.log("Failed to load image sources: ${e.message}")
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            delay(10000)
            nox.kiwami.data.anime.AniskipCsvFallback.getInstance(this@App).syncIfNeeded()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            CarouselLogoResolver.clearCache()
            nox.kiwami.connections.anilist.MediaDetailsCache.trimMemory()
        }
    }

    private fun setupNotificationChannels() {
        try {
            Notifications.createChannels(this)
        } catch (e: Exception) {
            Logger.log("Failed to modify notification channels")
            Logger.log(e)
        }
    }

    fun updateDiscordPresence(activity: Activity) {
        val rpcEnabled = PrefManager.getVal(PrefName.rpcEnabled, true)
        if (!rpcEnabled || Discord.token == null) {
            return
        }

        val incognito = PrefManager.getVal(PrefName.Incognito, false)
        if (incognito) {
            return
        }

        val activityName = activity.javaClass.simpleName
        if (activityName == "ExoplayerView" || activityName == "MangaReaderActivity" || activityName == "NovelReaderActivity") {
            return
        }

        var details = "Browsing"
        var state = "In Menus"
        var largeImage: RPC.Link? = RPC.Link("Kiwami", Discord.small_Image)

        when {
            activityName == "MainActivity" -> {
                details = "Browsing Home"
            }
            activityName == "MediaDetailsActivity" -> {
                details = "Browsing Info"
                runCatching {
                    val mediaDetailsActivity = activity as? nox.kiwami.media.MediaDetailsActivity
                    val media = mediaDetailsActivity?.media
                    if (media != null) {
                        details = if (media.anime != null) "Browsing Anime Info" else "Browsing Manga Info"
                        state = media.userPreferredName
                        media.cover?.let {
                            if (it.isNotEmpty()) {
                                largeImage = RPC.Link(media.userPreferredName, it)
                            }
                        }
                    }
                }
            }
            activityName == "SearchActivity" -> {
                details = "Searching Media"
            }
            activityName == "ProfileActivity" -> {
                details = "Viewing Profile"
            }
            activityName.contains("Settings", ignoreCase = true) -> {
                details = "Adjusting Settings"
            }
            else -> {
                details = "Browsing"
            }
        }

        val rpcData = RPC.Companion.RPCData(
            applicationId = Discord.application_Id,
            type = RPC.Type.PLAYING,
            activityName = "Kiwami",
            details = details,
            state = state,
            largeImage = largeImage,
            buttons = mutableListOf()
        )
        RPCManager.setPresence(activity, rpcData)
    }

    inner class FTActivityLifecycleCallbacks : ActivityLifecycleCallbacks {
        var currentActivity: Activity? = null
        var lastActivity: String? = null
        private var startedActivityCount = 0

        override fun onActivityCreated(p0: Activity, p1: Bundle?) {
            lastActivity = p0.javaClass.simpleName
        }

        override fun onActivityStarted(p0: Activity) {
            currentActivity = p0
            startedActivityCount++
        }

        override fun onActivityResumed(p0: Activity) {
            currentActivity = p0
            updateDiscordPresence(p0)
            applySystemFont(p0)
        }

        override fun onActivityPaused(p0: Activity) {}

        override fun onActivityStopped(p0: Activity) {
            startedActivityCount--
            if (startedActivityCount == 0) {
                RPCManager.clearPresence(p0)
                DownloadsManager.flushPending()
            }
        }

        override fun onActivitySaveInstanceState(p0: Activity, p1: Bundle) {}
        override fun onActivityDestroyed(p0: Activity) {
            if (currentActivity === p0) {
                currentActivity = null
            }
        }
    }

    companion object {
        var instance: App? = null

        var context: Context? = null
        fun currentContext(): Context? {
            return instance?.mFTActivityLifecycleCallbacks?.currentActivity ?: context
        }

        fun currentActivity(): Activity? {
            return instance?.mFTActivityLifecycleCallbacks?.currentActivity
        }
    }
}
