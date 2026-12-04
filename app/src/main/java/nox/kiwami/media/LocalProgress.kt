package nox.kiwami.media

import nox.kiwami.settings.saving.PrefManager

object LocalProgress {
    fun fraction(mediaId: Int, key: String): Float? {
        val cleanNum = MediaNameAdapter.findChapterNumber(key)?.let {
            if (it % 1 == 0f) it.toInt().toString() else it.toString()
        } ?: MediaNameAdapter.findEpisodeNumber(key)?.let {
            if (it % 1 == 0f) it.toInt().toString() else it.toString()
        }
        val curr = PrefManager.getNullableCustomVal("${mediaId}_${key}", null, Long::class.java)
            ?: cleanNum?.let { PrefManager.getNullableCustomVal("${mediaId}_${it}", null, Long::class.java) }
        val max = PrefManager.getNullableCustomVal("${mediaId}_${key}_max", null, Long::class.java)
            ?: cleanNum?.let { PrefManager.getNullableCustomVal("${mediaId}_${it}_max", null, Long::class.java) }
        if (curr == null || max == null || max <= 0L) return null
        return (curr.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }
}
