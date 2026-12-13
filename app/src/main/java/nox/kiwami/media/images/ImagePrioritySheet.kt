package nox.kiwami.media.images

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.databinding.BottomSheetImagePriorityBinding
import nox.kiwami.databinding.ItemImagePriorityBinding
import nox.kiwami.media.SheetMotion
import nox.kiwami.navBarHeight

class ImagePrioritySheet : BottomSheetDialogFragment() {
    private var kind = CustomMediaImages.Kind.COVER
    private var rows = mutableListOf<Pair<ImageSource, Boolean>>()

    private var _binding: BottomSheetImagePriorityBinding? = null
    private val binding get() = _binding!!

    companion object {
        fun newInstance(kind: CustomMediaImages.Kind) = ImagePrioritySheet().apply {
            arguments = Bundle().apply { putString("kind", kind.name) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = arguments?.getString("kind")
            ?.let { runCatching { CustomMediaImages.Kind.valueOf(it) }.getOrNull() }
            ?: CustomMediaImages.Kind.COVER
        rows = ImageSources.allFor(kind).toMutableList()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        SheetMotion.expand(dialog)
        return dialog
    }

    override fun onStart() {
        super.onStart()
        SheetMotion.style(dialog)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetImagePriorityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.imagePriorityContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin += navBarHeight
        }
        binding.imagePriorityTitle.setText(
            if (kind == CustomMediaImages.Kind.COVER) R.string.image_priority_cover
            else R.string.image_priority_banner
        )
        render()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun render() {
        val list = binding.imagePriorityList
        list.removeAllViews()
        rows.forEachIndexed { index, row ->
            val item = ItemImagePriorityBinding.inflate(layoutInflater, list, false)
            item.imagePriorityCheck.setText(row.first.labelRes)
            item.imagePriorityCheck.isChecked = row.second
            item.imagePriorityCheck.setOnCheckedChangeListener { _, checked ->
                rows[index] = row.first to checked
                persist()
            }
            item.imagePriorityUp.isEnabled = index > 0
            item.imagePriorityUp.alpha = if (index > 0) 1f else 0.3f
            item.imagePriorityUp.setOnClickListener { move(index, index - 1) }
            item.imagePriorityDown.isEnabled = index < rows.size - 1
            item.imagePriorityDown.alpha = if (index < rows.size - 1) 1f else 0.3f
            item.imagePriorityDown.setOnClickListener { move(index, index + 1) }
            list.addView(item.root)
        }
    }

    private fun move(from: Int, to: Int) {
        if (to !in rows.indices) return
        val moved = rows.removeAt(from)
        rows.add(to, moved)
        persist()
        render()
    }

    private fun persist() {
        ImageSources.save(kind, rows.filter { it.second }.map { it.first })
    }
}
