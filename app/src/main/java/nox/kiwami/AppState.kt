package nox.kiwami

import android.app.Activity
import android.content.Context
import androidx.lifecycle.MutableLiveData
import nox.kiwami.home.WaveNavigation

var statusBarHeight = 0
var navBarHeight = 0

private var _bottomBarRef: java.lang.ref.WeakReference<WaveNavigation>? = null
val bottomBarOrNull: WaveNavigation?
    get() = _bottomBarRef?.get()
var bottomBar: WaveNavigation
    get() = _bottomBarRef?.get() ?: throw IllegalStateException("bottomBar is not attached or has been destroyed")
    set(value) {
        _bottomBarRef = java.lang.ref.WeakReference(value)
    }

fun clearBottomBar() {
    _bottomBarRef = null
}
var selectedOption = 1

object Refresh {
    fun all() {
        for (i in activity) {
            activity[i.key]!!.postValue(true)
        }
    }

    val activity = mutableMapOf<Int, MutableLiveData<Boolean>>()
}

fun currContext(): Context? {
    return App.currentContext()
}

fun currActivity(): Activity? {
    return App.currentActivity()
}

var loadMedia: Int? = null
var loadIsMAL = false
