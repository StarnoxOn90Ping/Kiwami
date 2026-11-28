package nox.kiwami.util

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

data class EpisodeNumbers(
    val watched: Int?,
    val aired: Int?,
    val total: Int?,
    val isManga: Boolean = false
)

class EpisodeNumbersView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {


    init {
        orientation = VERTICAL
    }

    fun bind(plainProgress: View, plainTotal: View, numbers: EpisodeNumbers) {
        removeAllViews()
        val handled = when (PrefManager.getVal<Int>(PrefName.EpisodeNumbersStyle)) {
            else -> false
        }
        plainProgress.isVisible = !handled
        plainTotal.isVisible = !handled
        isVisible = handled
    }
}
