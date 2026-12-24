package nox.kiwami.util

import nox.kiwami.settings.CurrentReaderSettings
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName

interface DataSaver {
    fun compress(imageUrl: String): String

    companion object {
        val NoOp = object : DataSaver {
            override fun compress(imageUrl: String): String = imageUrl
        }
    }
}

fun createDataSaver(settings: CurrentReaderSettings? = null): DataSaver {
    val dataSaverMode: Int = settings?.dataSaverMode ?: PrefManager.getVal<Int>(PrefName.DataSaverMode)
    return when (dataSaverMode) {
        0 -> DataSaver.NoOp
        1 -> BandwidthHeroDataSaver(settings)
        2 -> WsrvNlDataSaver(settings)
        else -> DataSaver.NoOp
    }
}

private class BandwidthHeroDataSaver(settings: CurrentReaderSettings?) : DataSaver {
    private val dataSavedServer: String = PrefManager.getVal<String>(PrefName.DataSaverServer).trimEnd('/')
    private val ignoreJpg: Boolean = settings?.dataSaverIgnoreJpeg ?: PrefManager.getVal<Boolean>(PrefName.DataSaverIgnoreJpeg)
    private val ignoreGif: Boolean = settings?.dataSaverIgnoreGif ?: PrefManager.getVal<Boolean>(PrefName.DataSaverIgnoreGif)
    private val imageFormatJpeg: Boolean = settings?.dataSaverImageFormatJpeg ?: PrefManager.getVal<Boolean>(PrefName.DataSaverImageFormatJpeg)
    private val format = if (imageFormatJpeg) "1" else "0"
    private val quality: Int = settings?.dataSaverImageQuality ?: PrefManager.getVal<Int>(PrefName.DataSaverImageQuality)
    private val colorBWEnabled: Boolean = settings?.dataSaverColorBW ?: PrefManager.getVal<Boolean>(PrefName.DataSaverColorBW)
    private val colorBW = if (colorBWEnabled) "1" else "0"

    override fun compress(imageUrl: String): String {
        return if (dataSavedServer.isNotBlank() && !imageUrl.contains(dataSavedServer)) {
            when {
                imageUrl.contains(".jpeg", true) || imageUrl.contains(".jpg", true) -> 
                    if (ignoreJpg) imageUrl else getUrl(imageUrl)
                imageUrl.contains(".gif", true) -> 
                    if (ignoreGif) imageUrl else getUrl(imageUrl)
                else -> getUrl(imageUrl)
            }
        } else {
            imageUrl
        }
    }

    private fun getUrl(imageUrl: String): String {
        val encoded = try {
            java.net.URLEncoder.encode(imageUrl, "UTF-8")
        } catch (_: Exception) {
            imageUrl
        }
        return "$dataSavedServer/?jpg=$format&l=$quality&bw=$colorBW&url=$encoded"
    }
}

private class WsrvNlDataSaver(settings: CurrentReaderSettings?) : DataSaver {
    private val ignoreJpg: Boolean = settings?.dataSaverIgnoreJpeg ?: PrefManager.getVal<Boolean>(PrefName.DataSaverIgnoreJpeg)
    private val ignoreGif: Boolean = settings?.dataSaverIgnoreGif ?: PrefManager.getVal<Boolean>(PrefName.DataSaverIgnoreGif)
    private val format: Boolean = settings?.dataSaverImageFormatJpeg ?: PrefManager.getVal<Boolean>(PrefName.DataSaverImageFormatJpeg)
    private val quality: Int = settings?.dataSaverImageQuality ?: PrefManager.getVal<Int>(PrefName.DataSaverImageQuality)

    override fun compress(imageUrl: String): String {
        return when {
            imageUrl.contains(".jpeg", true) || imageUrl.contains(".jpg", true) -> 
                if (ignoreJpg) imageUrl else getUrl(imageUrl)
            imageUrl.contains(".gif", true) -> 
                if (ignoreGif) imageUrl else getUrl(imageUrl)
            else -> getUrl(imageUrl)
        }
    }

    private fun getUrl(imageUrl: String): String {
        val encoded = try {
            java.net.URLEncoder.encode(imageUrl, "UTF-8")
        } catch (_: Exception) {
            imageUrl
        }
        return "https://wsrv.nl/?url=$encoded" +
            if (imageUrl.contains(".webp", true) || imageUrl.contains(".gif", true)) {
                if (!format) {
                    "&q=$quality&n=-1"
                } else {
                    "&output=jpg&q=$quality&n=-1"
                }
            } else {
                if (format) {
                    "&output=jpg&q=$quality"
                } else {
                    "&output=webp&q=$quality"
                }
            }
    }
}
