package nox.kiwami.media.user

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

class ListViewPagerAdapter(
    private val size: Int,
    private val calendar: Boolean,
    manager: androidx.fragment.app.FragmentManager,
    lifecycle: androidx.lifecycle.Lifecycle
) :
    FragmentStateAdapter(manager, lifecycle) {
    constructor(size: Int, calendar: Boolean, fragment: FragmentActivity) :
        this(size, calendar, fragment.supportFragmentManager, fragment.lifecycle)
    constructor(size: Int, calendar: Boolean, fragment: Fragment) :
        this(size, calendar, fragment.childFragmentManager, fragment.viewLifecycleOwner.lifecycle)

    override fun getItemCount(): Int = size
    override fun createFragment(position: Int): Fragment =
        ListFragment.newInstance(position, calendar)
}