package nox.kiwami.media.comments

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import nox.kiwami.R
import nox.kiwami.ui.theme.Kiwami

private val parts = Regex("""\|\|[\s\S]*?\|\||!\[[^\]]*]\(https://[^\s)]+\)""")
private val inline = Regex("""\b(?:[0-9]{1,2}:)?[0-5]?[0-9]:[0-5][0-9]\b|\*\*.+?\*\*|\[[^]]+]\(https?://[^\s)]+\)|https?://[^\s]+""")

@Composable
internal fun CommentBody(content: String, seek: (Long) -> Unit) {
    var start = 0
    for (match in parts.findAll(content)) {
        if (match.range.first > start) CommentText(content.substring(start, match.range.first), seek)
        val token = match.value
        if (token.startsWith("||")) {
            var open by remember(content, match.range.first) { mutableStateOf(false) }
            Text(stringResource(if (open) R.string.hide_spoilers else R.string.spoiler_tag_placeholder),
                Modifier.clickable { open = !open }.padding(vertical = 6.dp), color = Kiwami.colors.primary)
            if (open) CommentBody(token.drop(2).dropLast(2), seek)
        } else CommentGif(token.substringAfter("](").dropLast(1))
        start = match.range.last + 1
    }
    if (start < content.length) CommentText(content.substring(start), seek)
}

@Composable
private fun CommentText(value: String, seek: (Long) -> Unit) {
    val color = Kiwami.colors.primary
    val text = buildAnnotatedString {
        var index = 0
        for (hit in inline.findAll(value)) {
            append(value.substring(index, hit.range.first))
            val token = hit.value
            val style = TextLinkStyles(SpanStyle(color = color))
            when {
                token.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(token.drop(2).dropLast(2)) }
                token.startsWith("[") -> withLink(LinkAnnotation.Url(token.substringAfter("](").dropLast(1), style)) {
                    append(token.substringAfter("[").substringBefore("]("))
                }
                token.startsWith("http") -> withLink(LinkAnnotation.Url(token, style)) { append(token) }
                else -> withLink(LinkAnnotation.Clickable(token, style) {
                    seek(token.split(":").fold(0L) { total, part -> total * 60 + part.toLong() } * 1000)
                }) { append(token) }
            }
            index = hit.range.last + 1
        }
        append(value.substring(index))
    }
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = Kiwami.colors.onSurface)
}

@Composable
private fun CommentGif(url: String) {
    val context = LocalContext.current
    val view = LocalView.current
    var frame by remember(url) { mutableIntStateOf(0) }
    val drawable by produceState<Drawable?>(null, url) {
        val result = context.imageLoader.execute(ImageRequest.Builder(context).data(url).size(640, 480).build())
        value = (result as? SuccessResult)?.image?.asDrawable(context.resources)
    }
    val image = drawable ?: return
    DisposableEffect(image, view) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        image.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { frame++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) { handler.postAtTime(what, who, time) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) { handler.removeCallbacks(what, who) }
        }
        (image as? Animatable)?.start()
        onDispose {
            (image as? Animatable)?.stop()
            handler.removeCallbacksAndMessages(image)
            image.callback = null
        }
    }
    val ratio = image.intrinsicWidth.coerceAtLeast(1).toFloat() / image.intrinsicHeight.coerceAtLeast(1)
    Canvas(Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(ratio.coerceIn(.6f, 3f))) {
        frame
        image.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        image.draw(drawContext.canvas.nativeCanvas)
    }
}
