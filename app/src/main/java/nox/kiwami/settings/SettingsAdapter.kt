package nox.kiwami.settings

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
    private val grouped: Boolean = false
) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    inner class SettingsViewHolder(val binding: ItemSettingsBinding) :
        RecyclerView.ViewHolder(binding.root)

    inner class SettingsSwitchViewHolder(val binding: ItemSettingsSwitchBinding) :
        RecyclerView.ViewHolder(binding.root)

    inner class SettingsHeaderViewHolder(val binding: ItemSettingsHeaderBinding) :
        RecyclerView.ViewHolder(binding.root)

    private fun dp(view: View, value: Int): Int = SettingsCardStyle.dp(view, value)

    private fun isRow(index: Int): Boolean =
        index in settings.indices && settings[index].type < 3

    private fun applyCard(card: View, position: Int) {
        val top = !isRow(position - 1)
        val bottom = !isRow(position + 1)
        SettingsCardStyle.card(card, top, bottom, 66)
        card.minimumHeight = dp(card, 60)
    }

    private fun applyTile(icon: View, layoutRoot: View) {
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
                    applyRowText(b.settingsTitle, b.settingsDesc)
                    b.settingsIconRight.layoutParams =
                        LinearLayout.LayoutParams(dp(b.root, 20), dp(b.root, 20))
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
                    applyRowText(b.settingsButton, b.settingsDesc)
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
