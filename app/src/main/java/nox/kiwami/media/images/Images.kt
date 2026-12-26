package nox.kiwami.media.images

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.addLastModifiedToFileCacheKey
import nox.kiwami.cache.SmartCache
import nox.kiwami.okHttpClient
import okhttp3.Dispatcher

internal fun createImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(OkHttpNetworkFetcherFactory(callFactory = {
            okHttpClient.newBuilder()
                .dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 })
                .build()
        }))
    }
    .addLastModifiedToFileCacheKey(true)
    .diskCache {
        DiskCache.Builder()
            .directory(context.cacheDir.resolve("coil_images"))
            .maxSizeBytes(SmartCache.imageBudgetBytes())
            .build()
    }
    .build()

internal fun ImageRequest.Builder.withHeaders(headers: Map<String, String>) = apply {
    if (headers.isNotEmpty()) {
        val values = NetworkHeaders.Builder()
        headers.forEach { (name, value) -> values.add(name, value) }
        httpHeaders(values.build())
    }
}
