package nox.kiwami.settings.reset

import androidx.core.widget.NestedScrollView
import androidx.core.view.doOnPreDraw
import androidx.core.view.children
import nox.kiwami.settings.definition.DataDefinitions
import android.content.SharedPreferences
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.snackbar.Snackbar
import nox.kiwami.R
import nox.kiwami.cache.SmartCache
import nox.kiwami.incognitoNotification
import nox.kiwami.notifications.TaskScheduler
import nox.kiwami.settings.data.AutoBackupWorker
import nox.kiwami.settings.definition.SettingDefinitions
import nox.kiwami.settings.definition.SettingsPage
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toPx

internal class ResetHistory : ViewModel() {
    var undo: Map<ResetOption, Any> = emptyMap()
    var expires = 0L
    var showingIn: Int? = null
    var scrollY: Int? = null
    var guard: Map<ResetOption, Any> = emptyMap()
}

internal class PageReset(
    private val activity: AppCompatActivity,
    private val page: SettingsPage,
    extra: List<ResetOption> = emptyList(),
    private val choices: Map<PrefName, Array<String>> = emptyMap(),
    private val section: () -> Int = { 0 }
) {
    private val history = ViewModelProvider(activity)[ResetHistory::class.java]
    private val options = (extra + SettingDefinitions.forPage(page).mapNotNull { definition ->
        if (definition == DataDefinitions.autoDeleteDownloads && definition.isAvailable()) {
            return@mapNotNull ResetOption.autoDelete(activity.getString(definition.title))
        }
        val key = definition.key ?: return@mapNotNull null
        if (!definition.isAvailable() || key == PrefName.DownloadsDir ||
            key == PrefName.NSFWExtension || key == PrefName.AdultOnly || key == PrefName.SmartCacheEnabled) {
            return@mapNotNull null
        }
        val tab = if (definition.category == R.string.manga || definition.category == R.string.novels)
            definition.category else 0
        ResetOption(key, activity.getString(definition.title), definition.focusView, tab)
    }).associateBy { it.key }

    private val root get() = requireNotNull(activity.findViewById<ViewGroup>(android.R.id.content))
    private val button = activity.resetButton()
    private val hint = TextView(activity).apply {
        gravity = Gravity.CENTER
        alpha = 0.7f
        textSize = 13f
    }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }

    private fun scrollContainer() = root.children.filterIsInstance<NestedScrollView>().firstOrNull()

    init {
        root.doOnPreDraw {
            history.scrollY?.let { y ->
                scrollContainer()?.scrollTo(0, y)
                history.scrollY = null
            }
        }
        root.post { offerUndo() }
    }

    private fun pageTitle() = activity.getString(section().takeIf { it != 0 } ?: page.title)

    private fun scoped() = options.values.filter { it.section == section() }

    fun refresh() {
        button.isEnabled = scoped().any { it.current() != it.default }
        button.alpha = if (button.isEnabled) 1f else 0.38f
        hint.text = activity.getString(R.string.defaults_scope, pageTitle())
    }

    fun footer(): LinearLayout {
        (button.parent as? ViewGroup)?.removeView(button)
        (hint.parent as? ViewGroup)?.removeView(hint)
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(16.toPx, 20.toPx, 16.toPx, 24.toPx)
        button.setOnClickListener { review(null) }
        box.addView(button, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        box.addView(hint, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val stores = options.values.map { PrefManager.getPrefLocation(it.location) }.distinct()
        box.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                stores.forEach { it.registerOnSharedPreferenceChangeListener(listener) }
                refresh()
            }

            override fun onViewDetachedFromWindow(v: View) {
                stores.forEach { it.unregisterOnSharedPreferenceChangeListener(listener) }
            }
        })
        refresh()
        return box
    }

    fun bindControls(parent: View, container: LinearLayout) {
        options.values.forEach { option ->
            if (option.viewId != 0) parent.findViewById<View>(option.viewId)?.let {
                if (it !is android.widget.EditText && it !is com.google.android.material.slider.Slider) {
                    bind(it, requireNotNull(option.key))
                }
            }
        }
        container.addView(footer())
    }

    fun bind(view: View, key: PrefName) {
        if (key !in options) return
        view.setOnLongClickListener {
            review(options.getValue(key))
            true
        }
    }

    fun longPress(key: PrefName?, other: (() -> Unit)?): (() -> Unit)? {
        if (key == null || key !in options) return other
        return {
            if (other == null) review(options.getValue(key))
            else androidx.appcompat.app.AlertDialog.Builder(activity)
                .setTitle(options.getValue(key).title)
                .setItems(arrayOf(activity.getString(R.string.defaults_button),
                    activity.getString(if (key == PrefName.SubscriptionCheckingNotifications)
                        R.string.defaults_open_notifications else R.string.defaults_reschedule))) { _, index ->
                    if (index == 0) review(options.getValue(key)) else other()
                }.show()
        }
    }

    fun reviewAutoDelete() {
        options[null]?.let { review(it) }
    }

    private fun review(selected: ResetOption?) {
        val key = selected?.key
        activity.currentFocus?.clearFocus()
        val requested = when (key) {
            null -> if (selected == null) scoped() else listOf(selected)
            PrefName.HomeLayout, PrefName.HomeLayoutOrder ->
                listOfNotNull(options[PrefName.HomeLayout], options[PrefName.HomeLayoutOrder])
            PrefName.ExtensionsEnabled -> listOfNotNull(options[key], options[PrefName.DownloaderEnabled])
            PrefName.CursedSpeeds, PrefName.DefaultSpeed -> {
                if (PrefManager.getVal<Boolean>(PrefName.CursedSpeeds)) {
                    listOfNotNull(options[PrefName.CursedSpeeds], options[PrefName.DefaultSpeed])
                } else listOf(options.getValue(key))
            }
            else -> listOf(options.getValue(key))
        }
        val snapshot = requested.associate { it.key to it.current() }
        val changes = requested.filter {
            snapshot[it.key] != it.default ||
                (it.key == PrefName.DefaultSpeed && snapshot[PrefName.CursedSpeeds] == true)
        }
        if (changes.isEmpty()) {
            Snackbar.make(root, R.string.defaults_unchanged, Snackbar.LENGTH_SHORT).show()
            return
        }
        val comparisons = changes.map {
            val before = activity.resetValue(it.key, snapshot.getValue(it.key), choices)
            val after = if (it.key == PrefName.DefaultSpeed) "1×" else activity.resetValue(it.key, it.default, choices)
            Comparison(it.title, before, after)
        }
        val single = selected != null && comparisons.size == 1
        val title = if (single) comparisons.single().title else pageTitle()
        val note = when {
            page == SettingsPage.READER && key == null -> R.string.defaults_shared_hint
            page == SettingsPage.READER && changes.first().section == 0 -> R.string.defaults_shared
            page == SettingsPage.QUICK_LOAD -> R.string.defaults_keep
            page in listOf(SettingsPage.UI, SettingsPage.THEME, SettingsPage.PRIVACY,
                SettingsPage.ADDONS, SettingsPage.NETWORK, SettingsPage.ANIME, SettingsPage.MANGA) -> R.string.defaults_notice
            else -> null
        }
        activity.showResetSheet(title, comparisons, single, note?.let { activity.getString(it) }) {
            if (requested.any { it.current() != snapshot[it.key] }) {
                stale()
            } else {
                val previous = changes.associateWith { snapshot.getValue(it.key) }
                history.undo = previous
                history.guard = requested.associateWith { it.default }
                history.expires = SystemClock.elapsedRealtime() + 10000L
                history.showingIn = null
                applyChanges(previous, false)
            }
        }
    }

    private fun stale() {
        Snackbar.make(root, R.string.defaults_stale, Snackbar.LENGTH_LONG).show()
    }

    private fun offerUndo() {
        val previous = history.undo
        val remaining = history.expires - SystemClock.elapsedRealtime()
        if (activity.isFinishing || activity.isDestroyed || previous.isEmpty() ||
            history.showingIn == activity.hashCode()) return
        if (remaining <= 0) {
            history.undo = emptyMap()
            return
        }
        history.showingIn = activity.hashCode()
        Snackbar.make(root, R.string.defaults_done, remaining.toInt()).apply {
            setAction(R.string.defaults_undo) {
                if (history.undo !== previous) return@setAction
                history.undo = emptyMap()
                if (history.guard.any { (option, expected) -> option.current() != expected }) stale()
                else applyChanges(previous, true)
            }
            addCallback(object : Snackbar.Callback() {
                override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                    if (!activity.isChangingConfigurations && history.undo === previous &&
                        history.showingIn == activity.hashCode()) history.undo = emptyMap()
                }
            })
            show()
        }
    }

    private fun applyChanges(changes: Map<ResetOption, Any>, undo: Boolean) {
        val previous = changes.keys.mapNotNull { it.key }
        changes.forEach { (option, value) -> option.write(if (undo) value else null) }
        if (PrefName.Incognito in previous) incognitoNotification(activity)
        if (PrefName.AutoBackupInterval in previous) {
            AutoBackupWorker.schedule(activity, PrefManager.getVal(PrefName.AutoBackupInterval))
        }
        if (page == SettingsPage.NOTIFICATIONS) {
            val alarms = PrefManager.getVal<Boolean>(PrefName.UseAlarmManager)
            if (PrefName.UseAlarmManager in previous) TaskScheduler.create(activity, !alarms).cancelAllTasks()
            TaskScheduler.create(activity, alarms).scheduleAllTasks(activity)
        }
        if (page == SettingsPage.QUICK_LOAD && SmartCache.isEnabled()) SmartCache.onLimitChanged()
        history.scrollY = scrollContainer()?.scrollY
        root.isSaveFromParentEnabled = false
        activity.recreate()
    }
}
