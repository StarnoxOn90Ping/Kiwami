package nox.kiwami.connections.mal

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.startMainActivity
import nox.kiwami.themes.ThemeManager
import nox.kiwami.toast

class MalLogin : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ThemeManager(this).applyTheme()
        val data = intent?.data
        lifecycleScope.launch {
            val connected = data != null && MalAuth.handleRedirect(data)
            if (connected) {
                MalSyncWorker.enqueueFlush(applicationContext)
                Anilist.query.invalidateHomePageCache()
            }
            toast(if (connected) R.string.mal_login_success else R.string.mal_login_failed)
            startMainActivity(this@MalLogin)
        }
    }
}
