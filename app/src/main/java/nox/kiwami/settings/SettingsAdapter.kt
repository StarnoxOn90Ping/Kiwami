package nox.kiwami.settings

import nox.kiwami.settings.reset.PageReset
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import nox.kiwami.databinding.ItemSettingsBinding
import nox.kiwami.databinding.ItemSettingsHeaderBinding
import nox.kiwami.databinding.ItemSettingsSwitchBinding
import nox.kiwami.setAnimation

class SettingsAdapter(
    private val settings: ArrayList<Settings>,
    var highlightKey: String? = null,
    private val grouped: Boolean = true,
    private val detail: Boolean = true,
    private val compact: Boolean = false
) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var reset: PageReset? = null

    internal fun withDefaults(controller: PageReset): SettingsAdapter {
        reset = controller
        return this
    }

    inner class SettingsViewHolder(val binding: ItemSettingsBinding) :
        RecyclerView.ViewHolder(binding.root)

    inner class SettingsSwitchViewHolder(val binding: ItemSettingsSwitchBinding) :
        RecyclerView.ViewHolder(binding.root) {
        val label: TextView = if (detail) {
            val button = binding.settingsButton
            val column = button.parent as LinearLayout
            column.removeView(button)
            column.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            binding.settingsLayout.addView(
                button,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            button.text = null
            TextView(button.context).apply {
                typeface = button.typeface
                setTextColor(button.textColors)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                column.addView(this, 0)
            }
        } else binding.settingsButton
    }

    inner class SettingsHeaderViewHolder(val binding: ItemSettingsHeaderBinding) :
        RecyclerView.ViewHolder(binding.root)

    private fun dp(view: View, value: Int): Int = SettingsCardStyle.dp(view, value)

    private fun isRow(index: Int): Boolean =
        index in settings.indices && settings[index].isVisible && settings[index].type < 3 &&
            (!compact || settings[index].type == 1)

    private fun applyCard(card: View, position: Int) {
        if (compact && settings[position].type == 2) {
            card.minimumHeight = dp(card, 64)
            return
        }
        val top = !isRow(position - 1)
        val bottom = !isRow(position + 1)
        SettingsCardStyle.card(card, top, bottom, if (detail) 18 else 66)
        card.minimumHeight = dp(card, if (compact) 54 else if (detail) 84 else 60)
    }

    private fun applyTile(icon: View, layoutRoot: View) {
        if (detail) {
            icon.visibility = View.GONE
            val x = dp(icon, 18)
            val y = dp(icon, if (compact) 6 else 16)
            layoutRoot.setPadding(x, y, x, y)
            return
        }
        SettingsCardStyle.tile(icon, false)
        icon.setPadding(dp(icon, 8), dp(icon, 8), dp(icon, 8), dp(icon, 8))
        icon.layoutParams = LinearLayout.LayoutParams(dp(icon, 36), dp(icon, 36)).apply {
            marginStart = dp(icon, 16)
            marginEnd = dp(icon, 14)
            topMargin = dp(icon, 12)
            bottomMargin = dp(icon, 12)
        }
        layoutRoot.setPadding(0, 0, dp(layoutRoot, 14), 0)
    }

    private fun applyRowText(title: TextView, desc: TextView) {
        if (detail) {
            title.textSize = 17f
            desc.textSize = 14f
            desc.alpha = 0.82f
            desc.setPaddingRelative(0, dp(desc, 3), dp(desc, 8), 0)
            return
        }
        title.textSize = 15f
        desc.textSize = 12f
        desc.maxLines = 1
        desc.ellipsize = TextUtils.TruncateAt.END
        desc.setPadding(0, 0, 0, 0)
    }

    private fun rowParams(view: View, position: Int): RecyclerView.LayoutParams {
        val topMargin = when {
            !grouped -> dp(view, 24)
            else -> 0
        }
        return RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { this.topMargin = topMargin }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            5 -> object : RecyclerView.ViewHolder(LinearLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT)
            }) {}
            1 -> SettingsViewHolder(
                ItemSettingsBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
            )

            2 -> SettingsSwitchViewHolder(
                ItemSettingsSwitchBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
            )

            4 -> object : RecyclerView.ViewHolder(
                View(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        SettingsCardStyle.dp(this, 12)
                    )
                }
            ) {}

            3 -> SettingsHeaderViewHolder(
                ItemSettingsHeaderBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
            )

            else -> SettingsViewHolder(
                ItemSettingsBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (position == settings.size) {
            val box = holder.itemView as LinearLayout
            box.removeAllViews()
            box.addView(requireNotNull(reset).footer(), ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT)
            return
        }
        val settings = settings[position]
        val holdAction = reset?.longPress(settings.resetKey, settings.onLongClick) ?: settings.onLongClick
        when (settings.type) {
            3 -> {
                (holder as SettingsHeaderViewHolder).binding.settingsHeaderTitle.text = settings.name
            }

            1 -> {
                val b = (holder as SettingsViewHolder).binding
                setAnimation(b.root.context, b.root)

                if (highlightKey != null && settings.name.equals(highlightKey, ignoreCase = true)) {
                    b.root.alpha = 0.3f
                    b.root.animate().alpha(1f).setDuration(600).start()
                }

                b.settingsTitle.text = settings.name
                b.settingsDesc.text = settings.desc
                b.settingsIcon.setImageDrawable(
                    ContextCompat.getDrawable(
                        b.root.context, settings.icon
                    )
                )
                b.settingsLayout.setOnClickListener {
                    settings.onClick?.invoke(b)
                }
                b.settingsLayout.setOnLongClickListener {
                    holdAction?.invoke()
                    true
                }
                if (settings.isVisible) {
                    b.settingsLayout.visibility = View.VISIBLE
                    b.settingsLayout.layoutParams = rowParams(b.root, position)
                } else {
                    b.settingsLayout.visibility = View.GONE
                    b.settingsLayout.layoutParams = RecyclerView.LayoutParams(0, 0)
                }
                if (grouped) {
                    applyCard(b.settingsLayout, position)
                    applyTile(b.settingsIcon, b.settingsLayout)
                    applyRowText(b.settingsTitle, b.settingsDesc)
                    b.settingsIconRight.layoutParams =
                        LinearLayout.LayoutParams(dp(b.root, 20), dp(b.root, 20))
                }
                if (compact) {
                    b.settingsDesc.visibility = View.GONE
                    val column = b.settingsTitle.parent as LinearLayout
                    column.minimumHeight = 0
                    b.settingsTitle.textSize = 16f
                }
                b.settingsIconRight.visibility =
                    if (settings.isActivity || (detail && settings.onClick != null)) View.VISIBLE else View.GONE
                b.attachView.visibility = if (settings.attach != null) View.VISIBLE else View.GONE
                settings.attach?.invoke(b)
            }

            2 -> {
                val switchHolder = holder as SettingsSwitchViewHolder
                val b = switchHolder.binding
                setAnimation(b.root.context, b.root)

                if (highlightKey != null && settings.name.equals(highlightKey, ignoreCase = true)) {
                    b.root.alpha = 0.3f
                    b.root.animate().alpha(1f).setDuration(600).start()
                }

                switchHolder.label.text = settings.name
                if (detail) b.settingsButton.contentDescription = settings.name
                b.settingsDesc.text = settings.desc
                b.settingsIcon.setImageDrawable(
                    ContextCompat.getDrawable(
                        b.root.context, settings.icon
                    )
                )
                if (grouped) {
                    applyCard(b.settingsLayout, position)
                    applyTile(b.settingsIcon, b.settingsLayout)
                    applyRowText(switchHolder.label, b.settingsDesc)
                }
                if (compact) {
                    switchHolder.label.textSize = 16f
                    b.settingsDesc.visibility = if (settings.attachToSwitch == null) View.GONE else View.VISIBLE
                }
                b.settingsButton.setOnCheckedChangeListener(null)
                b.settingsButton.isChecked = settings.isChecked
                b.settingsButton.setOnLongClickListener(null)
                b.settingsButton.isLongClickable = holdAction != null
                holdAction?.let { hold ->
                    b.settingsButton.setOnLongClickListener {
                        hold()
                        true
                    }
                }
                b.settingsButton.setOnCheckedChangeListener { _, isChecked ->
                    if (detail) settings.isChecked = isChecked
                    settings.switch?.invoke(isChecked, b)
                }
                b.settingsLayout.setOnLongClickListener {
                    holdAction?.invoke()
                    true
                }
                if (settings.isVisible) {
                    b.settingsLayout.visibility = View.VISIBLE
                    b.settingsLayout.layoutParams = rowParams(b.root, position)
                } else {
                    b.settingsLayout.visibility = View.GONE
                    b.settingsLayout.layoutParams = RecyclerView.LayoutParams(0, 0)
                }
                if (detail) {
                    b.settingsLayout.setOnClickListener {
                        if (b.settingsButton.isEnabled) b.settingsButton.performClick()
                    }
                }
                b.settingsExtraIcon.visibility = View.GONE
                settings.attachToSwitch?.invoke(b)
                if (detail) switchHolder.label.isEnabled = b.settingsButton.isEnabled
            }
        }
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        if (!highlightKey.isNullOrBlank()) {
            recyclerView.post {
                val index = settings.indexOfFirst {
                    it.name.equals(highlightKey, ignoreCase = true)
                }
                if (index >= 0) {
                    val row = recyclerView.findViewHolderForAdapterPosition(index)?.itemView
                    if (detail && row != null && !recyclerView.isNestedScrollingEnabled) {
                        row.requestRectangleOnScreen(android.graphics.Rect(0, 0, row.width, row.height))
                    } else {
                        (recyclerView.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager)
                            ?.scrollToPositionWithOffset(index, 0)
                    }
                }
            }
        }
    }

    override fun getItemCount(): Int = settings.size + if (reset == null) 0 else 1

    override fun getItemViewType(position: Int): Int {
        return if (position == settings.size) 5 else settings[position].type
    }
}
