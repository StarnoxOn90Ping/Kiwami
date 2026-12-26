package nox.kiwami.media.manga.mangareader

import coil3.transform.Transformation
import android.graphics.Bitmap
import android.graphics.Color
import coil3.size.Size

class RemoveBordersTransformation(private val white: Boolean, private val threshHold: Int) :
    Transformation() {

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        if (width <= 0 || height <= 0) return input

        val safeBitmap = if (input.config == Bitmap.Config.HARDWARE) {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        } else {
            input
        }

        val pixels = IntArray(width * height)
        try {
            safeBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        } catch (_: Exception) {
            return input
        }

        var left = 0
        var top = 0
        var right = width - 1
        var bottom = height - 1

        for (x in 0 until width) {
            var stop = false
            for (y in 0 until height) {
                if (isPixelNotWhite(pixels[y * width + x])) {
                    left = x
                    stop = true
                    break
                }
            }
            if (stop) break
        }

        for (x in width - 1 downTo left) {
            var stop = false
            for (y in 0 until height) {
                if (isPixelNotWhite(pixels[y * width + x])) {
                    right = x
                    stop = true
                    break
                }
            }
            if (stop) break
        }

        for (y in 0 until height) {
            var stop = false
            for (x in 0 until width) {
                if (isPixelNotWhite(pixels[y * width + x])) {
                    top = y
                    stop = true
                    break
                }
            }
            if (stop) break
        }

        for (y in height - 1 downTo top) {
            var stop = false
            for (x in 0 until width) {
                if (isPixelNotWhite(pixels[y * width + x])) {
                    bottom = y
                    stop = true
                    break
                }
            }
            if (stop) break
        }

        val cropWidth = right - left + 1
        val cropHeight = bottom - top + 1
        if (cropWidth <= 0 || cropHeight <= 0 || (cropWidth == width && cropHeight == height)) {
            return input
        }

        return Bitmap.createBitmap(
            safeBitmap,
            left,
            top,
            cropWidth,
            cropHeight
        )
    }

    override val cacheKey = "RemoveBordersTransformation(${white}_$threshHold)"

    private fun isPixelNotWhite(pixel: Int): Boolean {
        val brightness = Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)
        return if (white) brightness < (255 - threshHold) else brightness > threshHold
    }
}
