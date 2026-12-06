package nox.kiwami

import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import nox.kiwami.connections.anilist.Genre
import nox.kiwami.databinding.ItemCountDownBinding
import nox.kiwami.media.Media

private val activeTimers = java.util.Collections.synchronizedMap(java.util.WeakHashMap<ViewGroup, CountDownTimer>())

fun countDown(media: Media, view: ViewGroup) {
    if (media.anime?.nextAiringEpisode != null && media.anime.nextAiringEpisodeTime != null
        && (media.anime.nextAiringEpisodeTime!! - System.currentTimeMillis() / 1000) <= 86400 * 28.toLong()
    ) {
        activeTimers.remove(view)?.cancel()
        for (i in view.childCount - 1 downTo 0) {
            val child = view.getChildAt(i)
            if (child.tag == "countdown_view") {
                view.removeViewAt(i)
            }
        }

        val v = ItemCountDownBinding.inflate(LayoutInflater.from(view.context), view, false)
        v.root.tag = "countdown_view"
        view.addView(v.root, 0)
        v.mediaCountdownText.text =
            currActivity()?.getString(
                R.string.episode_release_countdown,
                media.anime.nextAiringEpisode!! + 1
            )

        val countdownTextRef = java.lang.ref.WeakReference(v.mediaCountdown)
        val countdownContainerRef = java.lang.ref.WeakReference(v.mediaCountdownContainer)

        val timer = object : CountDownTimer(
            media.anime.nextAiringEpisodeTime!! * 1000 - System.currentTimeMillis(),
            1000
        ) {
            override fun onTick(millisUntilFinished: Long) {
                val countdownText = countdownTextRef.get() ?: run {
                    cancel()
                    return
                }
                val a = millisUntilFinished / 1000
                countdownText.text = currActivity()?.getString(
                    R.string.time_format,
                    a / 86400,
                    a % 86400 / 3600,
                    a % 86400 % 3600 / 60,
                    a % 86400 % 3600 % 60
                )
            }

            override fun onFinish() {
                countdownContainerRef.get()?.visibility = View.GONE
                snackString(currContext()?.getString(R.string.congrats_vro))
            }
        }

        v.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                timer.cancel()
                activeTimers.remove(view)
                v.removeOnAttachStateChangeListener(this)
            }
        })

        activeTimers[view] = timer
        timer.start()
    }
}

fun displayTimer(media: Media, view: ViewGroup) {
    when {
        media.anime != null -> countDown(media, view)
        else -> {}
    }
}

fun MutableMap<String, Genre>.checkId(id: Int): Boolean {
    this.forEach {
        if (it.value.id == id) {
            return false
        }
    }
    return true
}

fun MutableMap<String, Genre>.checkGenreTime(genre: String): Boolean {
    if (containsKey(genre))
        return (System.currentTimeMillis() - get(genre)!!.time) >= (1000 * 60 * 60 * 24 * 7)
    return true
}
