package nox.kiwami.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.LocalLifecycleOwner

abstract class MainFeedPage : Fragment() {
    internal var render by mutableStateOf<@Composable () -> Unit>({})
    private var initialized = false

    protected abstract fun prepareFeed()

    override fun onStart() {
        super.onStart()
        if (!initialized) {
            initialized = true
            prepareFeed()
        }
    }
}

@Composable
internal fun MainFeed(page: MainFeedPage?, offline: Boolean) {
    androidx.compose.runtime.key(offline) {
        val saved = rememberSaveableStateHolder()
        if (page != null) saved.SaveableStateProvider(requireNotNull(page.tag)) {
            CompositionLocalProvider(LocalLifecycleOwner provides page) { page.render() }
        }
    }
}
