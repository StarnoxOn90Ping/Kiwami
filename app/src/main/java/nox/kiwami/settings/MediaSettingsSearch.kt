package nox.kiwami.settings

import android.app.Activity
import android.graphics.Rect
import android.view.View
import androidx.core.view.doOnPreDraw
import androidx.core.widget.NestedScrollView
import nox.kiwami.R
import nox.kiwami.settings.definition.SettingDefinition
import nox.kiwami.settings.definition.SettingDefinitions
import nox.kiwami.settings.search.SettingsSearchAdapter

internal fun Activity.mediaSearchTarget(): SettingDefinition? {
    val id = intent.getStringExtra(SettingsSearchAdapter.EXTRA_HIGHLIGHT_KEY) ?: return null
    return SettingDefinitions.find(id)?.takeIf { it.target == javaClass && it.focusView != 0 }
}

internal fun focusMediaSetting(scroll: NestedScrollView, target: SettingDefinition?) {
    if (target == null) return
    scroll.doOnPreDraw {
        val options = scroll.findViewById<View>(R.id.mediaOptions) ?: scroll
        val view = options.findViewById<View>(target.focusView) ?: return@doOnPreDraw
        val bounds = Rect()
        view.getDrawingRect(bounds)
        scroll.offsetDescendantRectToMyCoords(view, bounds)
        scroll.scrollTo(0, (bounds.centerY() - scroll.height / 2).coerceAtLeast(0))
        val original = view.alpha
        view.alpha = 0.3f
        view.animate().alpha(original).setDuration(650).start()
    }
}
