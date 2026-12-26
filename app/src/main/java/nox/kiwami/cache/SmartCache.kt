package nox.kiwami.cache

import coil3.imageLoader
import android.content.Context
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.MediaDetailsCache
import nox.kiwami.media.images.PinnedImages
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import java.io.File

object SmartCache {
    const val MIN_MB = 200
    const val MAX_MB = 1000
    const val STEP_MB = 50

    private const val DEFAULT_GLIDE_BYTES = 100L * 1024 * 1024

    private fun flag(name: PrefName, default: Boolean): Boolean =
        runCatching { PrefManager.getVal<Boolean>(name) }.getOrDefault(default)

    fun isEnabled(): Boolean = flag(PrefName.SmartCacheEnabled, false)

    fun mediaEnabled(): Boolean = isEnabled() && flag(PrefName.QuickLoadMedia, true)

    fun imagesEnabled(): Boolean = isEnabled() && flag(PrefName.QuickLoadImages, true)

    fun pinsEnabled(): Boolean = imagesEnabled() && flag(PrefName.QuickLoadKeepLibraryImages, true)

    fun pinOnWifiOnly(): Boolean = flag(PrefName.QuickLoadPinOnWifiOnly, false)

    fun shouldSkipRefresh(): Boolean = Anilist.lowOnRequests()

    fun limitMb(): Int =
        runCatching { PrefManager.getVal<Int>(PrefName.SmartCacheLimitMb) }
            .getOrDefault(500).coerceIn(MIN_MB, MAX_MB)

    private fun limitBytes(): Long = limitMb() * 1024L * 1024L

    fun pinnedBudgetBytes(): Long = (limitBytes() * 0.3).toLong()

    fun glideBudgetBytes(): Long =
        if (imagesEnabled()) (limitBytes() * 0.7).toLong() else DEFAULT_GLIDE_BYTES

    fun sizeOf(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun pinnedBytes(context: Context) = sizeOf(File(context.cacheDir, "pinned_images"))
    fun cachedImageBytes(context: Context) = sizeOf(File(context.cacheDir, "coil_images")) +
        sizeOf(File(context.cacheDir, "img"))
    fun infoBytes(context: Context) = sizeOf(File(context.cacheDir, "media_details"))
    fun imageBytes(context: Context) = pinnedBytes(context) + cachedImageBytes(context)

    fun clearMedia() {
        MediaDetailsCache.clear()
    }

    fun clearImages(context: Context) {
        PinnedImages.clear()
        runCatching { context.imageLoader.diskCache?.clear() }
        context.imageLoader.memoryCache?.clear()
        File(context.cacheDir, "img").deleteRecursively()
    }

    fun clearAll(context: Context) {
        clearMedia()
        clearImages(context)
    }

    fun onEnabled() = PinnedImages.requestSync()
    fun onLimitChanged() = PinnedImages.requestSync()
}
