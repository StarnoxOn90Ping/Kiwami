package nox.kiwami.settings

import android.content.Context
import android.content.SharedPreferences
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.children
import nox.kiwami.settings.saving.internal.Location
import nox.kiwami.toPx

internal abstract class MediaSettingsPreview(context: Context, location: Location) :
    FrameLayout(context), SharedPreferences.OnSharedPreferenceChangeListener {

    private val preferences = context.getSharedPreferences(location.location, Context.MODE_PRIVATE)

    init {
        SettingsCardStyle.card(this, true, true)
        clipToOutline = true
        isSaveFromParentEnabled = false
    }

    fun install(container: LinearLayout, options: LinearLayout) {
        container.addView(this, container.indexOfChild(options), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 200.toPx
        ).apply { setMargins(16.toPx, 8.toPx, 16.toPx, 14.toPx) })
        SettingsCardStyle.card(options, true, true)
        options.clipToOutline = true
        options.setPadding(0, 6.toPx, 0, 6.toPx)
        dividers(options)
    }

    protected fun dividers(group: LinearLayout) {
        val rows = group.children.toList()
        for (row in rows.drop(1).asReversed()) {
            if (row is android.widget.Button || row is LinearLayout) {
                val line = View(context)
                line.setBackgroundColor(SettingsCardStyle.surfaceColor(line))
                group.addView(line, group.indexOfChild(row), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1.toPx
                ).apply { marginStart = 18.toPx })
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        preferences.registerOnSharedPreferenceChangeListener(this)
        render()
    }

    override fun onDetachedFromWindow() {
        preferences.unregisterOnSharedPreferenceChangeListener(this)
        super.onDetachedFromWindow()
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        post { if (isAttachedToWindow) render() }
    }

    protected abstract fun render()
}
