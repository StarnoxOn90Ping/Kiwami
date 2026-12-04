package nox.kiwami.home.continuebar

import nox.kiwami.settings.saving.PrefManager

object QuickLaunchMemory {
    fun remember(mediaId: Int, server: String, video: Int) {
        PrefManager.setCustomVal("QuickServer-$mediaId", server)
        PrefManager.setCustomVal("QuickVideo-$mediaId", video)
    }

    fun recall(mediaId: Int): Pair<String, Int>? {
        val server = PrefManager.getCustomVal("QuickServer-$mediaId", "")
        if (server.isEmpty()) return null
        return server to PrefManager.getCustomVal("QuickVideo-$mediaId", 0)
    }
}
