package nox.kiwami.settings.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nox.kiwami.util.Logger
import java.io.File

object LocalProfileImages {
    enum class Kind(val tag: String, val maxEdge: Int, val square: Boolean) {
        AVATAR("avatar", 768, true),
        BANNER("banner", 2400, false)
    }

    const val BANNER_ASPECT = 2.4f

    private fun dir(context: Context): File =
        File(context.filesDir, "profile_images").apply { mkdirs() }

    fun get(context: Context, kind: Kind): File? =
        dir(context).listFiles { f ->
            f.isFile && f.name.startsWith(kind.tag + "_") && f.length() > 0
        }?.maxByOrNull { it.lastModified() }

    fun hasAny(context: Context): Boolean = Kind.values().any { get(context, it) != null }

    fun remove(context: Context, kind: Kind) {
        dir(context).listFiles { f -> f.name.startsWith(kind.tag + "_") }?.forEach { it.delete() }
    }

    fun removeAll(context: Context) {
        Kind.values().forEach { remove(context, it) }
    }

    suspend fun load(context: Context, uri: Uri, maxEdge: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
                var bitmap = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@withContext null

                val rotation = runCatching {
                    resolver.openInputStream(uri)?.use {
                        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    } ?: 0f
                }.getOrDefault(0f)
                if (rotation != 0f) {
                    val rotated = Bitmap.createBitmap(
                        bitmap, 0, 0, bitmap.width, bitmap.height,
                        Matrix().apply { postRotate(rotation) }, true
                    )
                    if (rotated !== bitmap) bitmap.recycle()
                    bitmap = rotated
                }
                bitmap
            } catch (e: Exception) {
                Logger.log(e)
                null
            }
        }

    suspend fun saveBitmap(context: Context, kind: Kind, source: Bitmap): Boolean =
        withContext(Dispatchers.IO) {
            try {
                var bitmap = source
                val longest = maxOf(bitmap.width, bitmap.height)
                if (longest > kind.maxEdge) {
                    val ratio = kind.maxEdge.toFloat() / longest
                    bitmap = Bitmap.createScaledBitmap(
                        bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
                        (bitmap.height * ratio).toInt().coerceAtLeast(1), true
                    )
                }
                val target = File(dir(context), kind.tag + "_" + System.currentTimeMillis() + ".jpg")
                target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                if (bitmap !== source) bitmap.recycle()
                if (target.length() <= 0) {
                    target.delete()
                    return@withContext false
                }
                dir(context).listFiles { f -> f.name.startsWith(kind.tag + "_") && f != target }
                    ?.forEach { it.delete() }
                true
            } catch (e: Exception) {
                Logger.log(e)
                false
            }
        }
}
