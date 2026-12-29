package nox.kiwami.media.user

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

class ListViewPagerAdapter(private val size: Int, host: FragmentActivity) : FragmentStateAdapter(host) {
    override fun getItemCount() = size
    override fun createFragment(position: Int) = ListFragment().apply {
        arguments = Bundle().apply { putInt("list", position) }
    }
}
