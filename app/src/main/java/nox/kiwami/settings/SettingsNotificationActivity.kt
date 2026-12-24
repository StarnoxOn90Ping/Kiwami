package nox.kiwami.settings

import nox.kiwami.settings.definition.NotificationDefinitions
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.definition.SettingDefinition
import android.app.AlarmManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.api.NotificationType
import nox.kiwami.media.Media
import nox.kiwami.notifications.TaskScheduler
import nox.kiwami.notifications.anilist.AnilistNotificationWorker
import nox.kiwami.notifications.comment.CommentNotificationWorker
import nox.kiwami.notifications.subscription.SubscriptionHelper
import nox.kiwami.notifications.subscription.SubscriptionNotificationWorker
import nox.kiwami.openSettings
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toast
import nox.kiwami.util.customAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class SettingsNotificationActivity : SettingsDetailActivity() {
    override val page = SettingsPage.NOTIFICATIONS
    private var isImportingLists = false
    private var isImportingStatuses = false

    private fun canUseAlarms() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    private val alarmPermission = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        if (canUseAlarms()) updateScheduler(true)
        showNotifications()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showNotifications()
    }

    private fun showNotifications() {
        val context = this
        val list = binding.settingsRecyclerView
        list.adapter = detailAdapter(page) {
            controlledSwitch(NotificationDefinitions.hideNotificationDot, {
                !PrefManager.getVal<Boolean>(PrefName.ShowNotificationRedDot)
            }) { checked, _ -> PrefManager.setVal(PrefName.ShowNotificationRedDot, !checked) }
            fun interval(definition: SettingDefinition, intervals: List<Int>) {
                val key = requireNotNull(definition.key)
                val options = intervals.map { minutes ->
                    if (minutes <= 0) getString(R.string.do_not_update)
                    else buildList {
                        if (minutes >= 60) add("${minutes / 60} hrs")
                        if (minutes % 60 != 0) add("${minutes % 60} mins")
                    }.joinToString(" ")
                }.toTypedArray()
                fun current() = PrefManager.getVal<Int>(key).coerceIn(options.indices)
                description(definition) { options[current()] }
                onClick(definition) {
                    context.customAlertDialog().apply {
                        setTitle(definition.title)
                        singleChoiceItems(options, current()) { index ->
                            PrefManager.setVal(key, index)
                            list.adapter?.notifyDataSetChanged()
                            reschedule()
                        }
                        show()
                    }
                }
            }
            interval(NotificationDefinitions.subscriptionsCheckingTime, SubscriptionNotificationWorker.checkIntervals.map { it.toInt() })
            interval(NotificationDefinitions.anilistChecks, AnilistNotificationWorker.checkIntervals.map { it.toInt() })
            interval(NotificationDefinitions.commentNotificationCheckingTime, CommentNotificationWorker.checkIntervals.map { it.toInt() })
            onLongClick(NotificationDefinitions.subscriptionsCheckingTime) { reschedule() }
            onLongClick(NotificationDefinitions.checking) { openSettings(context, null) }
            onClick(NotificationDefinitions.viewSubscriptions) {
                val subscriptions = SubscriptionHelper.getSubscriptions()
                SubscriptionsBottomDialog.newInstance(subscriptions).show(
                    supportFragmentManager,
                    "subscriptions"
                )
            }
            onClick(NotificationDefinitions.importLists) {
                if (isImportingLists) {
                    toast(getString(R.string.loading))
                    return@onClick
                }
                isImportingLists = true
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val userId = (Anilist.userid
                            ?: PrefManager.getVal<String>(PrefName.AnilistUserId).toIntOrNull())
                        if (userId == null) {
                            withContext(Dispatchers.Main) { toast(getString(R.string.login_to_anilist_first)) }
                            withContext(Dispatchers.Main) { isImportingLists = false }
                            return@launch
                        }

                        val animeLists = Anilist.query.getMediaLists(true, userId)
                        val mangaLists = Anilist.query.getMediaLists(false, userId)

                        val selectableLists = linkedMapOf<String, ArrayList<Media>>()
                        fun addSelectableLists(prefix: String, lists: MutableMap<String, ArrayList<Media>>) {
                            lists.forEach { (name, media) ->
                                if (name != "All" && name != "Favourites" && media.isNotEmpty()) {
                                    selectableLists["$prefix • $name"] = media
                                }
                            }
                        }
                        addSelectableLists(getString(R.string.anime), animeLists)
                        addSelectableLists(getString(R.string.manga), mangaLists)

                        if (selectableLists.isEmpty()) {
                            withContext(Dispatchers.Main) { toast(getString(R.string.no_lists_available_to_import)) }
                            withContext(Dispatchers.Main) { isImportingLists = false }
                            return@launch
                        }

                        val titles = selectableLists.keys.toTypedArray()
                        val selected = BooleanArray(titles.size) { false }
                        withContext(Dispatchers.Main) {
                            context.customAlertDialog().apply {
                                setTitle(R.string.select_lists_to_import)
                                multiChoiceItems(titles, selected) {}
                                setPosButton(R.string.import_action) {
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        val existingIds = SubscriptionHelper.getSubscriptions().keys.toMutableSet()
                                        var importedCount = 0
                                        titles.forEachIndexed { index, title ->
                                            if (selected[index]) {
                                                selectableLists[title]?.forEach { media ->
                                                    if (!existingIds.contains(media.id)) {
                                                        existingIds.add(media.id)
                                                        importedCount++
                                                        SubscriptionHelper.saveSubscription(media, true)
                                                    }
                                                }
                                            }
                                        }
                                        withContext(Dispatchers.Main) {
                                            toast(
                                                getString(
                                                    R.string.imported_subscriptions_count,
                                                    importedCount
                                                )
                                            )
                                            isImportingLists = false
                                        }
                                    }
                                }
                                setOnCancelListener { isImportingLists = false }
                                setNegButton(R.string.cancel) { isImportingLists = false }
                                show()
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) { isImportingLists = false }
                    }
                }
            }
            onClick(NotificationDefinitions.importStatuses) {
                if (isImportingStatuses) {
                    toast(getString(R.string.loading))
                    return@onClick
                }
                isImportingStatuses = true
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val userId = (Anilist.userid
                            ?: PrefManager.getVal<String>(PrefName.AnilistUserId).toIntOrNull())
                        if (userId == null) {
                            withContext(Dispatchers.Main) { toast(getString(R.string.login_to_anilist_first)) }
                            withContext(Dispatchers.Main) { isImportingStatuses = false }
                            return@launch
                        }

                        val animeLists = Anilist.query.getMediaLists(true, userId)
                        val mangaLists = Anilist.query.getMediaLists(false, userId)
                        val animeAll = animeLists["All"] ?: arrayListOf()
                        val mangaAll = mangaLists["All"] ?: arrayListOf()

                        if (animeAll.isEmpty() && mangaAll.isEmpty()) {
                            withContext(Dispatchers.Main) { toast(getString(R.string.no_lists_available_to_import)) }
                            withContext(Dispatchers.Main) { isImportingStatuses = false }
                            return@launch
                        }

                        val statusKeys = resources.getStringArray(R.array.status)
                        val animeStatuses = resources.getStringArray(R.array.status_anime)
                        val mangaStatuses = resources.getStringArray(R.array.status_manga)
                        val count = minOf(
                            statusKeys.size,
                            animeStatuses.size,
                            mangaStatuses.size
                        )
                        val titles = ArrayList<String>(count * 2)
                        val statusMeta = ArrayList<Pair<Boolean, String>>(count * 2)
                        repeat(count) { index ->
                            titles.add("${getString(R.string.anime)} • ${animeStatuses[index]}")
                            statusMeta.add(true to statusKeys[index])
                            titles.add("${getString(R.string.manga)} • ${mangaStatuses[index]}")
                            statusMeta.add(false to statusKeys[index])
                        }
                        val selected = BooleanArray(titles.size) { false }

                        withContext(Dispatchers.Main) {
                            context.customAlertDialog().apply {
                                setTitle(R.string.select_statuses_to_import)
                                multiChoiceItems(titles.toTypedArray(), selected) {}
                                setPosButton(R.string.import_action) {
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        val animeSelected = mutableSetOf<String>()
                                        val mangaSelected = mutableSetOf<String>()
                                        statusMeta.forEachIndexed { index, (isAnime, status) ->
                                            if (selected[index]) {
                                                if (isAnime) animeSelected.add(status)
                                                else mangaSelected.add(status)
                                            }
                                        }
                                        val existingIds =
                                            SubscriptionHelper.getSubscriptions().keys.toMutableSet()
                                        var importedCount = 0
                                        fun importMedia(
                                            list: List<Media>,
                                            statuses: Set<String>
                                        ) {
                                            list.forEach { media ->
                                                if (media.userStatus != null &&
                                                    statuses.contains(media.userStatus)
                                                ) {
                                                    if (!existingIds.contains(media.id)) {
                                                        existingIds.add(media.id)
                                                        importedCount++
                                                        SubscriptionHelper.saveSubscription(media, true)
                                                    }
                                                }
                                            }
                                        }
                                        importMedia(animeAll, animeSelected)
                                        importMedia(mangaAll, mangaSelected)
                                        withContext(Dispatchers.Main) {
                                            toast(
                                                getString(
                                                    R.string.imported_subscriptions_count,
                                                    importedCount
                                                )
                                            )
                                            isImportingStatuses = false
                                        }
                                    }
                                }
                                setOnCancelListener { isImportingStatuses = false }
                                setNegButton(R.string.cancel) { isImportingStatuses = false }
                                show()
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) { isImportingStatuses = false }
                    }
                }
            }
            onClick(NotificationDefinitions.filters) {
                val types = NotificationType.entries.map { it.name }
                val filtered = PrefManager.getVal<Set<String>>(PrefName.AnilistFilteredTypes)
                val selected = types.map { it in filtered }.toBooleanArray()
                context.customAlertDialog().apply {
                    setTitle(R.string.anilist_notification_filters)
                    val labels = types.map { name ->
                        name.replace("_", " ").lowercase().replaceFirstChar { it.titlecase(Locale.ROOT) }
                    }
                    multiChoiceItems(labels.toTypedArray(), selected) { checked ->
                        val excluded = types.filterIndexed { index, _ -> checked[index] }.toSet()
                        PrefManager.setVal(PrefName.AnilistFilteredTypes, excluded)
                    }
                    show()
                }
            }

            controlledSwitch(NotificationDefinitions.alarm, {
                PrefManager.getVal<Boolean>(PrefName.UseAlarmManager)
            }) { enabled, view ->
                if (enabled) {
                    context.customAlertDialog().apply {
                        setTitle(R.string.use_alarm_manager)
                        setMessage(R.string.use_alarm_manager_confirm)
                        setPosButton(R.string.use) {
                            if (canUseAlarms()) {
                                updateScheduler(true)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                val request = Intent(
                                    android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    android.net.Uri.parse("package:$packageName")
                                )
                                if (request.resolveActivity(packageManager) != null) {
                                    alarmPermission.launch(request)
                                } else {
                                    view.settingsButton.isChecked = false
                                }
                            }
                        }
                        setNegButton(R.string.cancel) { view.settingsButton.isChecked = false }
                        setOnCancelListener { view.settingsButton.isChecked = false }
                        show()
                    }
                } else if (PrefManager.getVal<Boolean>(PrefName.UseAlarmManager)) {
                    updateScheduler(false)
                }
            }
        }
    }

    private fun updateScheduler(enabled: Boolean) {
        TaskScheduler.create(this, !enabled).cancelAllTasks()
        PrefManager.setVal(PrefName.UseAlarmManager, enabled)
        reschedule()
    }

    private fun reschedule() {
        TaskScheduler.create(this, PrefManager.getVal(PrefName.UseAlarmManager)).scheduleAllTasks(this)
    }
}
