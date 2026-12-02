package nox.kiwami.addons

import android.content.Context
import nox.kiwami.media.AddonType
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.util.ExtensionInstaller

abstract class AddonManager<T : Addon.Installed>(
    private val context: Context
) {
    abstract var extension: T?
    abstract var name: String
    abstract var type: AddonType
    protected val installer by lazy { ExtensionInstaller(context) }
    var hasUpdate: Boolean = false
        protected set

    abstract suspend fun init()
    abstract fun isAvailable(andEnabled: Boolean = true): Boolean
    abstract fun getVersion(): String?
    abstract fun getPackageName(): String?
    abstract fun hadError(context: Context): String?
    abstract fun updateInstallStep(id: Long, step: InstallStep)
    abstract fun setInstalling(id: Long)
}