package nox.kiwami.media.user

import android.content.Intent
import android.os.Bundle
import android.view.Window
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import nox.kiwami.R
import nox.kiwami.getThemeColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.MutableLiveData
import nox.kiwami.Refresh
import nox.kiwami.hideSystemBarsExtendView
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.themes.ThemeManager
import nox.kiwami.ui.theme.KiwamiTheme

class ListActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        if (PrefManager.getVal<Boolean>(PrefName.ImmersiveMode)) {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            hideSystemBarsExtendView()
        } else {
            window.statusBarColor = ContextCompat.getColor(this, R.color.nav_bg_inv)
        }
        window.navigationBarColor = getThemeColor(com.google.android.material.R.attr.colorSurface)
        val page = supportFragmentManager.findFragmentByTag("library") as? LibrarySession
            ?: LibrarySession().also { supportFragmentManager.beginTransaction().add(it, "library").commitNow() }
        setContentView(ComposeView(this).apply {
            id = android.R.id.list
            setContent { KiwamiTheme { page.Render() } }
        })
    }
}

class LibrarySession : Fragment() {
    private val model by viewModels<ListViewModel>()
    private val cache by activityViewModels<LibraryCache>()
    private var anime = true
    private var user = 0
    private var owner: String? = null

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = arguments?.getParcelable<Intent>("destination") ?: requireActivity().intent
        anime = intent.getBooleanExtra("anime", true)
        user = intent.getIntExtra("userId", 0)
        owner = intent.getStringExtra("username")?.takeIf { it.isNotBlank() }
        val live = Refresh.activity.getOrPut(hashCode()) { MutableLiveData(true) }
        live.observe(this) {
            if (it) {
                live.value = false
                model.refresh(anime, user, cache)
            }
        }
    }

    @Composable
    internal fun Render() {
        LibraryScreen(requireActivity(), model, anime, owner) { order ->
            model.refresh(anime, user, cache, order)
        }
    }

    override fun onDestroy() {
        Refresh.activity.remove(hashCode())
        super.onDestroy()
    }
}
