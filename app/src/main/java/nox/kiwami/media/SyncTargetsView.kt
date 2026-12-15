package nox.kiwami.media

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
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
    private val status = TextView(context)
    private var job: Job? = null

    private val idle = MaterialColors.getColor(
        context,
        com.google.android.material.R.attr.colorOnBackground,
        Color.WHITE
    )
    private val accent = MaterialColors.getColor(
        context,
        androidx.appcompat.R.attr.colorPrimary,
        Color.WHITE
    )

    init {
        orientation = VERTICAL
        background = ResourcesCompat.getDrawable(resources, R.drawable.bg_editor_box, context.theme)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(context).apply {
            setText(R.string.editor_sync_to)
            textSize = 11f
            alpha = 0.7f
            typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        header.addView(status.apply {
            textSize = 13f
            setTextColor(accent)
            typeface = ResourcesCompat.getFont(context, R.font.poppins_semi_bold)
        })
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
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
        val active = mutableListOf<Boolean>()
        if (TrackerAccounts.anilistConnected) {
            addTile(context.getString(R.string.editor_sync_al), context.getString(R.string.anilist), GREEN, true, null)
            active += true
        }
        if (state.connected) active += addMalTile(anilistId, scope, state)
        isVisible = row.childCount > 0

        val malSwitchable = state.connected && state.link?.remoteId != null
        val allOn = active.all { it }
        status.setText(if (allOn) R.string.editor_sync_all_on else R.string.editor_sync_some_off)
        status.isClickable = malSwitchable
        status.setOnClickListener(
            if (malSwitchable) {
                View.OnClickListener { toggle(scope, anilistId, state.link?.syncEnabled != true) }
            } else {
                null
            }
        )
    }

    private fun addMalTile(anilistId: Int, scope: CoroutineScope, state: LinkUiState): Boolean {
        val short = context.getString(R.string.editor_sync_mal)
        val full = context.getString(R.string.link_sheet_title)
        val link = state.link
        if (link?.remoteId == null) {
            addTile(short, full, GREY, false, null)
            return false
        }
        if (!link.syncEnabled) {
            addTile(short, full, GREY, false) { toggle(scope, anilistId, true) }
            return false
        }
        val tint = when {
            state.badge == SyncBadge.Failed -> RED
            state.badge == SyncBadge.Waiting || state.badge == SyncBadge.Queued -> AMBER
            link.state == LinkState.Doubtful -> AMBER
            else -> GREEN
        }
        addTile(short, full, tint, true) { toggle(scope, anilistId, false) }
        return true
    }

    private fun toggle(scope: CoroutineScope, anilistId: Int, enabled: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) { LinkActions.setSync(anilistId, enabled) }
        }
    }

    private fun addTile(label: String, name: String, tint: Int, active: Boolean, onClick: (() -> Unit)?) {
        val tile = FrameLayout(context).apply {
            minimumWidth = dp(52)
            contentDescription = name
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(ColorUtils.setAlphaComponent(idle, if (active) 30 else 16))
            }
            if (onClick != null) setOnClickListener { onClick() }
        }
        tile.addView(TextView(context).apply {
            text = label
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(ColorUtils.setAlphaComponent(idle, if (active) 230 else 120))
            typeface = ResourcesCompat.getFont(context, R.font.poppins_bold)
            setPadding(dp(12), 0, dp(12), dp(6))
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        tile.addView(View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(tint)
            }
        }, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(5)
        })
        row.addView(tile, LayoutParams(LayoutParams.WRAP_CONTENT, dp(44)).apply {
            marginEnd = dp(8)
        })
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val GREEN = 0xFF5FD068.toInt()
        const val AMBER = 0xFFF2C14E.toInt()
        const val RED = 0xFFFF6B6B.toInt()
        const val GREY = 0xFF6B6B6B.toInt()
    }
}
