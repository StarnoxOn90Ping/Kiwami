package nox.kiwami.parsers

import coil3.load
import coil3.dispose
import android.graphics.drawable.Drawable
import android.view.View
import nox.kiwami.R
import nox.kiwami.databinding.ItemExtensionSelectBinding
import com.xwray.groupie.viewbinding.BindableItem

class ExtensionSelectItem(
    private val name: String,
    private val image: Drawable?,
    private val iconUrl: String?,
    private var isSelected: Boolean,
    val selectCallback: (String, Boolean) -> Unit
) : BindableItem<ItemExtensionSelectBinding>() {
    private lateinit var binding: ItemExtensionSelectBinding

    override fun bind(viewBinding: ItemExtensionSelectBinding, position: Int) {
        binding = viewBinding
        binding.extensionNameTextView.text = name

        binding.extensionIconImageView.dispose()
        binding.extensionIconImageView.setImageDrawable(null)

        if (image != null) {
            binding.extensionIconImageView.setImageDrawable(image)
        } else if (iconUrl != null) {
            binding.extensionIconImageView.load(iconUrl)
        }
        binding.extensionCheckBox.setOnCheckedChangeListener(null)
        binding.extensionCheckBox.isChecked = isSelected
        binding.extensionCheckBox.setOnCheckedChangeListener { _, isChecked ->
            isSelected = isChecked
            selectCallback(name, isChecked)
        }
    }

    override fun getLayout(): Int {
        return R.layout.item_extension_select
    }

    override fun initializeViewBinding(view: View): ItemExtensionSelectBinding {
        return ItemExtensionSelectBinding.bind(view)
    }
}