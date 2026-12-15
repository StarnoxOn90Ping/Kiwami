package nox.kiwami.media

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.R
import nox.kiwami.connections.links.LinkActions
import nox.kiwami.connections.links.LinkState
import nox.kiwami.connections.links.LinkStateHolder
import nox.kiwami.connections.links.LinkUiState
import nox.kiwami.connections.links.SyncBadge
import nox.kiwami.connections.tracking.TrackerAccounts

class SyncTargetsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val row = LinearLayout(context)
    private val note = TextView(context)
    private var job: Job? = null

    init {
        orientation = VERTICAL
        addView(TextView(context).apply {
            setText(R.string.editor_sync_to)
            textSize = 11f
            alpha = 0.7f
            typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
        })
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        addView(note.apply {
            textSize = 12f
            alpha = 0.7f
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
    }

    fun bind(anilistId: Int, scope: CoroutineScope) {
        job?.cancel()
        val holder = LinkStateHolder(anilistId)
        job = scope.launch {
            holder.state.collect { render(anilistId, scope, it) }
        }
    }

    override fun onDetachedFromWindow() {
        job?.cancel()
        super.onDetachedFromWindow()
    }

    private fun render(anilistId: Int, scope: CoroutineScope, state: LinkUiState) {
        row.removeAllViews()
        if (TrackerAccounts.anilistConnected) {
            addChip(context.getString(R.string.anilist), GREEN, null)
        }
        if (state.connected) addMalChip(anilistId, scope, state)
        isVisible = row.childCount > 0
        note.setText(if (row.childCount > 0) R.string.editor_sync_note else R.string.editor_sync_none)
    }

    private fun addMalChip(anilistId: Int, scope: CoroutineScope, state: LinkUiState) {
        val name = context.getString(R.string.link_sheet_title)
        val link = state.link
        if (link?.remoteId == null) {
            addChip("$name · ${context.getString(R.string.editor_sync_not_linked)}", GREY, null)
            return
        }
        if (!link.syncEnabled) {
            addChip("$name · ${context.getString(R.string.editor_sync_off)}", GREY) {
                toggle(scope, anilistId, true)
            }
            return
        }
        val tint = when {
            state.badge == SyncBadge.Failed -> RED
            state.badge == SyncBadge.Waiting || state.badge == SyncBadge.Queued -> AMBER
            link.state == LinkState.Doubtful -> AMBER
            else -> GREEN
        }
        addChip(name, tint) { toggle(scope, anilistId, false) }
    }

    private fun toggle(scope: CoroutineScope, anilistId: Int, enabled: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) { LinkActions.setSync(anilistId, enabled) }
        }
    }

    private fun addChip(label: String, tint: Int, onClick: (() -> Unit)?) {
        val chip = TextView(context).apply {
            text = label
            textSize = 12f
            setTextColor(tint)
            typeface = ResourcesCompat.getFont(context, R.font.poppins_bold)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(ColorUtils.setAlphaComponent(tint, 46))
            }
            if (onClick != null) setOnClickListener { onClick() }
        }
        row.addView(chip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(8)
        })
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val GREEN = 0xFF5FD068.toInt()
        const val AMBER = 0xFFF2C14E.toInt()
        const val RED = 0xFFFF6B6B.toInt()
        const val GREY = 0xFF9E9E9E.toInt()
    }
}
