package nox.kiwami.addons.download

import nox.kiwami.R
import nox.kiwami.download.DownloadsManager
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toast
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object DownloaderGate {
    fun isEnabled(): Boolean =
        PrefManager.getVal<Boolean>(PrefName.ExtensionsEnabled) &&
            PrefManager.getVal<Boolean>(PrefName.DownloaderEnabled)

    fun hasSavedFiles(): Boolean {
        val manager = Injekt.get<DownloadsManager>()
        return manager.animeDownloadedTypes.isNotEmpty() ||
            manager.mangaDownloadedTypes.isNotEmpty() ||
            manager.novelDownloadedTypes.isNotEmpty()
    }

    fun canOpenHub(): Boolean = isEnabled() || hasSavedFiles()

    fun isHubUnlocked(): Boolean =
        isEnabled() || (PrefManager.getVal<Boolean>(PrefName.DownloadsHubUnlocked) && hasSavedFiles())

    fun unlockHub() {
        PrefManager.setVal(PrefName.DownloadsHubUnlocked, true)
    }

    fun require(): Boolean {
        if (isEnabled()) return true
        toast(R.string.downloader_off)
        return false
    }
}
