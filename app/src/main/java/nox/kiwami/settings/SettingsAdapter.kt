package nox.kiwami.settings

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import nox.kiwami.databinding.ItemSettingsBinding
import nox.kiwami.databinding.ItemSettingsHeaderBinding
import nox.kiwami.databinding.ItemSettingsSwitchBinding
import nox.kiwami.setAnimation

class SettingsAdapter(
    private val settings: ArrayList<Settings>,
    var highlightKey: String? = null,
    private val grouped: Boolean = false
) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    inner class SettingsViewHolder(val binding: ItemSettingsBinding) :
        RecyclerView.ViewHolder(binding.root)

    inner class SettingsSwitchViewHolder(val binding: ItemSettingsSwitchBinding) :
        RecyclerView.ViewHolder(binding.root)

    inner class SettingsHeaderViewHolder(val binding: ItemSettingsHeaderBinding) :
        RecyclerView.ViewHolder(binding.root)

    private fun dp(view: View, value: Int): Int =
        (value * view.resources.displayMetrics.density).toInt()

    private fun isRow(index: Int): Boolean =
        index in settings.indices && settings[index].type != 3

    private fun applyCard(card: View, position: Int) {
        val top = !isRow(position - 1)
        val bottom = !isRow(position + 1)
        val big = dp(card, 20).toFloat()
        val small = dp(card, 6).toFloat()
        val upper = if (top) big else small
        val lower = if (bottom) big else small
        val surface = MaterialColors.getColor(
            card, com.google.android.material.R.attr.colorOnSurface
        )
        card.background = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(surface, 20))
            cornerRadii = floatArrayOf(upper, upper, upper, upper, lower, lower, lower, lower)
        }
    }

    private fun applyTile(icon: View, layoutRoot: View) {
        val primary = MaterialColors.getColor(
            icon, com.google.android.material.R.attr.colorPrimary
        )
        icon.background = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(primary, 46))
            cornerRadius = dp(icon, 12).toFloat()
        }
        icon.setPadding(dp(icon, 8), dp(icon, 8), dp(icon, 8), dp(icon, 8))
        icon.layoutParams = LinearLayout.LayoutParams(dp(icon, 40), dp(icon, 40)).apply {
            marginStart = dp(icon, 14)
            marginEnd = dp(icon, 14)
            topMargin = dp(icon, 14)
            bottomMargin = dp(icon, 14)
        }
        layoutRoot.setPadding(0, 0, dp(layoutRoot, 14), 0)
    }

    private fun rowParams(view: View, position: Int): RecyclerView.LayoutParams {
        val topMargin = when {
            !grouped -> dp(view, 24)
            isRow(position - 1) -> dp(view, 3)
            else -> 0
        }
        return RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { this.topMargin = topMargin }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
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
        val settings = settings[position]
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
                    settings.onLongClick?.invoke()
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
                    b.settingsIconRight.layoutParams =
                        LinearLayout.LayoutParams(dp(b.root, 24), dp(b.root, 24))
                }
                b.settingsIconRight.visibility =
                    if (settings.isActivity) View.VISIBLE else View.GONE
                b.attachView.visibility = if (settings.attach != null) View.VISIBLE else View.GONE
                settings.attach?.invoke(b)
            }

            2 -> {
                val b = (holder as SettingsSwitchViewHolder).binding
                setAnimation(b.root.context, b.root)

                if (highlightKey != null && settings.name.equals(highlightKey, ignoreCase = true)) {
                    b.root.alpha = 0.3f
                    b.root.animate().alpha(1f).setDuration(600).start()
                }

                b.settingsButton.text = settings.name
                b.settingsDesc.text = settings.desc
                b.settingsIcon.setImageDrawable(
                    ContextCompat.getDrawable(
                        b.root.context, settings.icon
                    )
                )
                if (grouped) {
                    applyCard(b.settingsLayout, position)
                    applyTile(b.settingsIcon, b.settingsLayout)
                }
                b.settingsButton.setOnCheckedChangeListener(null)
                b.settingsButton.isChecked = settings.isChecked
                b.settingsButton.setOnCheckedChangeListener { _, isChecked ->
                    settings.switch?.invoke(isChecked, b)
                }
                b.settingsLayout.setOnLongClickListener {
                    settings.onLongClick?.invoke()
                    true
                }
                if (settings.isVisible) {
                    b.settingsLayout.visibility = View.VISIBLE
                    b.settingsLayout.layoutParams = rowParams(b.root, position)
                } else {
                    b.settingsLayout.visibility = View.GONE
                    b.settingsLayout.layoutParams = RecyclerView.LayoutParams(0, 0)
                }
                settings.attachToSwitch?.invoke(b)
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
                    (recyclerView.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager)
                        ?.scrollToPositionWithOffset(index, 0)
                }
            }
        }
    }

    override fun getItemCount(): Int = settings.size

    override fun getItemViewType(position: Int): Int {
        return settings[position].type
    }
}
