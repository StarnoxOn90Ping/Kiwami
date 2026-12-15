package nox.kiwami.connections.links

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import nox.kiwami.databinding.ViewLinkBarBinding
import nox.kiwami.loadImage
import nox.kiwami.R
import nox.kiwami.connections.tracking.MalTracker

enum class LinkBarAction { Confirm, Link, Check, RetrySync }

class LinkBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private data class Content(
        val title: String,
        val sub: String,
        val tint: Int,
        val action: LinkBarAction? = null,
        @StringRes val label: Int? = null,
        val pulse: Boolean = false
    )

    private val binding = ViewLinkBarBinding.inflate(LayoutInflater.from(context), this, true)
    private val density = resources.displayMetrics.density
    private val avatars = mutableListOf<TrackerAvatarView>()
    private var action: LinkBarAction? = null
    private var shownCover: String? = null

    var onAction: ((LinkBarAction) -> Unit)? = null

    init {
        isClickable = true
        isFocusable = true
        binding.linkBarAction.setOnClickListener { action?.let { onAction?.invoke(it) } }
    }

    fun render(state: LinkUiState, extras: List<TrackerChip> = emptyList()) {
        if (!state.connected) {
            isVisible = false
            return
        }
        isVisible = true
        val content = contentFor(state)
        val chips = extras + TrackerChip(
            MalTracker.id, str(R.string.link_bar_badge), MAL_BRAND, content.tint, content.pulse
        )
        applyTint(worstTint(chips), content.tint)
        binding.linkBarTitle.text = content.title
        contentDescription = "${content.title}, ${content.sub}"
        showCover(state.link?.remoteCover?.takeIf { it.isNotBlank() })

        action = content.action
        binding.linkBarAction.isVisible = content.action != null
        content.label?.let { binding.linkBarAction.setText(it) }
        showChips(chips)
    }

    private fun showChips(chips: List<TrackerChip>) {
        val container = binding.linkBarAvatars
        while (avatars.size < chips.size) {
            val view = TrackerAvatarView(context)
            avatars.add(view)
            container.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        while (avatars.size > chips.size) container.removeView(avatars.removeAt(avatars.lastIndex))
        chips.forEachIndexed { index, chip ->
            val view = avatars[index]
            (view.layoutParams as LinearLayout.LayoutParams).marginStart = if (index == 0) 0 else -dp(6f).toInt()
            view.bind(chip.label, chip.brand, chip.tint, chip.pulse)
        }
    }

    private fun worstTint(chips: List<TrackerChip>): Int = chips.maxBy { severity(it.tint) }.tint

    private fun severity(tint: Int): Int = when (tint) {
        RED -> 4
        AMBER -> 3
        SLATE -> 2
        GREEN -> 1
        else -> 0
    }

    private fun showCover(url: String?) {
        if (url == shownCover) return
        shownCover = url
        if (url == null) binding.linkBarCover.setImageDrawable(null) else binding.linkBarCover.loadImage(url)
    }

    private fun contentFor(state: LinkUiState): Content {
        val link = state.link
        val failure = state.failure
        return when {
            link == null && failure != null -> Content(
                str(R.string.link_status_failed), str(failure.message), SLATE,
                LinkBarAction.Check, R.string.link_bar_action_retry
            )

            link == null -> Content(
                str(R.string.link_bar_unchecked_title), str(R.string.link_bar_unchecked_sub), GREY,
                LinkBarAction.Check, R.string.link_bar_action_check
            )

            link.state == LinkState.Skipped -> Content(
                str(R.string.link_bar_skipped_title), str(R.string.link_bar_skipped_sub), GREY
            )

            link.state == LinkState.Mismatch || link.remoteId == null -> Content(
                str(R.string.link_bar_mismatch_title), str(R.string.link_bar_mismatch_sub), RED,
                LinkBarAction.Link, R.string.link_bar_action_link, true
            )

            link.state == LinkState.Doubtful -> Content(
                link.remoteTitle ?: "#${link.remoteId}", str(R.string.link_bar_doubtful), AMBER,
                LinkBarAction.Confirm, R.string.link_bar_action_confirm, true
            )

            else -> matchedContent(state, link.remoteTitle ?: "#${link.remoteId}", link)
        }
    }

    private fun matchedContent(state: LinkUiState, title: String, link: TrackerLink): Content =
        when {
            state.badge == SyncBadge.Failed -> Content(
                title, str(R.string.link_bar_sync_failed), RED,
                LinkBarAction.RetrySync, R.string.link_bar_action_retry, true
            )

            state.badge == SyncBadge.Waiting -> Content(title, str(R.string.link_bar_sync_waiting), GREEN)
            !state.syncEnabled || !link.syncEnabled -> Content(title, str(R.string.link_bar_sync_off), GREEN)
            state.badge == SyncBadge.Queued -> Content(title, str(R.string.link_bar_sync_queued), GREEN)
            else -> Content(title, str(R.string.link_bar_in_sync), GREEN)
        }

    private fun applyTint(tint: Int, actionTint: Int) {
        binding.linkBarRoot.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(ColorUtils.setAlphaComponent(tint, 46), ColorUtils.setAlphaComponent(tint, 10))
        ).apply {
            cornerRadius = dp(16f)
            setStroke(dp(1f).toInt(), ColorUtils.setAlphaComponent(tint, 115))
        }
        binding.linkBarAction.background = GradientDrawable().apply {
            cornerRadius = dp(14f)
            setColor(actionTint)
        }
    }

    private fun str(@StringRes id: Int) = context.getString(id)

    private fun dp(value: Float) = value * density

    private companion object {
        val GREEN = 0xFF5FD068.toInt()
        val AMBER = 0xFFF2C14E.toInt()
        val RED = 0xFFFF6B6B.toInt()
        val GREY = 0xFF9E9E9E.toInt()
        val SLATE = 0xFF78909C.toInt()
        val MAL_BRAND = 0xFF2E51A2.toInt()
    }
}
