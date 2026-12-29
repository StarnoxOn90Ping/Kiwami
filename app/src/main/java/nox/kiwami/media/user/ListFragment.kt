package nox.kiwami.media.user

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.GridLayoutManager
import nox.kiwami.databinding.FragmentListBinding
import nox.kiwami.media.MediaAdaptor
import nox.kiwami.media.OtherDetailsViewModel

class ListFragment : Fragment() {
    private val model by activityViewModels<OtherDetailsViewModel>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        return FragmentListBinding.inflate(inflater, container, false).root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = FragmentListBinding.bind(view).listRecyclerView
        val columns = resources.displayMetrics.run { (widthPixels / density / 120f).toInt().coerceAtLeast(1) }
        recycler.layoutManager = GridLayoutManager(requireContext(), columns)
        val index = requireArguments().getInt("list")
        model.getCalendar().observe(viewLifecycleOwner) { days ->
            days?.values?.elementAtOrNull(index)?.let {
                recycler.adapter = MediaAdaptor(0, it, requireActivity(), true)
            }
        }
    }
}
