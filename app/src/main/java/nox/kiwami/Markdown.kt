package nox.kiwami

import coil3.imageLoader
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.Disposable
import coil3.request.lifecycle
import coil3.size.Scale
import io.noties.markwon.image.AsyncDrawableLoader
import android.graphics.drawable.Animatable
import android.content.Context
import android.graphics.drawable.Drawable
import androidx.fragment.app.Fragment
import nox.kiwami.ui.AlignTagHandler
import nox.kiwami.ui.SpoilerPlugin
import nox.kiwami.util.Logger
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.SoftBreakAddsNewLinePlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.html.TagHandlerNoOp
import io.noties.markwon.image.AsyncDrawable

private const val MARKDOWN_IMAGE_MAX_SCREEN_SCALE_FACTOR = 2L

fun buildMarkwon(
    activity: Context,
    userInputContent: Boolean = true,
    fragment: Fragment? = null,
    anilist: Boolean = false
): Markwon {
    val metrics = activity.resources.displayMetrics
    // Allow modestly larger-than-screen markdown images while preventing oversized bitmap draw crashes.
    val maxImageWidth = (metrics.widthPixels.toLong() * MARKDOWN_IMAGE_MAX_SCREEN_SCALE_FACTOR)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
    val maxImageHeight = (metrics.heightPixels.toLong() * MARKDOWN_IMAGE_MAX_SCREEN_SCALE_FACTOR)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
    val loader = object : AsyncDrawableLoader() {
        private val requests = mutableMapOf<AsyncDrawable, Disposable>()

        override fun placeholder(drawable: AsyncDrawable): Drawable? = null

        override fun load(drawable: AsyncDrawable) {
            cancel(drawable)
            val request = ImageRequest.Builder(activity)
                .data(drawable.destination)
                .size(maxImageWidth, maxImageHeight)
                .scale(Scale.FIT)
                .apply { if (fragment != null) lifecycle(fragment) }
                .target(onSuccess = { image ->
                    if (drawable.isAttached) {
                        val result = image.asDrawable(activity.resources)
                        drawable.setResult(result)
                        (result as? Animatable)?.start()
                    }
                })
                .listener(onError = { _, result -> Logger.log(result.throwable.toString()) })
                .build()
            requests[drawable] = activity.imageLoader.enqueue(request)
        }

        override fun cancel(drawable: AsyncDrawable) {
            requests.remove(drawable)?.dispose()
            (drawable.result as? Animatable)?.stop()
        }
    }
    val markwon = Markwon.builder(activity)
        .usePlugin(object : AbstractMarkwonPlugin() {
            override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                builder.asyncDrawableLoader(loader)
                builder.linkResolver { _, link ->
                    openOrCopyAnilistLink(link)
                }
            }
        })

        .usePlugin(SoftBreakAddsNewLinePlugin.create())
        .usePlugin(StrikethroughPlugin.create())
        .usePlugin(TablePlugin.create(activity))
        .usePlugin(TaskListPlugin.create(activity))
        .usePlugin(SpoilerPlugin(anilist))
        .usePlugin(HtmlPlugin.create { plugin ->
            if (userInputContent) {
                plugin.addHandler(
                    TagHandlerNoOp.create("h1", "h2", "h3", "h4", "h5", "h6", "hr", "pre", "a")
                )
            }
            plugin.addHandler(AlignTagHandler())
        })
        .build()
    return markwon
}
