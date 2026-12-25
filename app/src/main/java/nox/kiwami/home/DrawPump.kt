package nox.kiwami.home

import android.view.View

fun pumpDraw(vararg views: View) {
    for (view in views) {
        if (view.isAttachedToWindow) view.postInvalidateOnAnimation()
    }
}
