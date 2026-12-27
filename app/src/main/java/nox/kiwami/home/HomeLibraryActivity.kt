package nox.kiwami.home

import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import nox.kiwami.media.user.ListActivity
import nox.kiwami.ui.theme.KiwamiTheme

class HomeLibraryActivity : ListActivity() {
    override fun installList(root: View) {
        window.setBackgroundDrawableResource(android.R.color.transparent)
        val frame = FrameLayout(this)
        val controls = ComposeView(this)
        frame.addView(controls, FrameLayout.LayoutParams(-1, -1))
        root.visibility = View.INVISIBLE
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        controls.setContent { KiwamiTheme { HomePanel(list = root) {} } }
    }
}
