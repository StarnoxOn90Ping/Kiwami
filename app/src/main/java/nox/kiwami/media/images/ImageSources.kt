package nox.kiwami.media.images

import nox.kiwami.connections.links.LinkDatabase
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import java.util.concurrent.ConcurrentHashMap

object ImageSources {
    private const val LEGACY_COVER_ORDER = "mal,anilist"
    private const val DEFAULT_COVER_ORDER = "anilist,mal,kitsu,tmdb"

    private val cache = ConcurrentHashMap<String, MediaImage>()
    private val reverse = ConcurrentHashMap<String, Pair<Int, CustomMediaImages.Kind>>()

    @Volatile
    private var coverRaw: String? = null

    @Volatile
    private var coverOrder: List<ImageSource> = emptyList()

    @Volatile
    private var bannerRaw: String? = null

    @Volatile
    private var bannerOrder: List<ImageSource> = emptyList()

    private val dao get() = LinkDatabase.get().mediaImages()

    suspend fun load() {
        dao.getAll().forEach { index(it) }
    }

    suspend fun store(image: MediaImage) {
        dao.upsert(image)
        index(image)
    }

    suspend fun clear() {
        dao.deleteAll()
        cache.clear()
        reverse.clear()
    }

    fun isEnabled(): Boolean = PrefManager.getVal<Boolean>(PrefName.ImageSourcesEnabled)

    fun cached(anilistId: Int, source: ImageSource): MediaImage? = cache[key(anilistId, source)]

    fun reverseLookup(url: String?): Pair<Int, CustomMediaImages.Kind>? =
        url?.let { reverse[it] }

    fun cover(anilistId: Int, base: String?): String? =
        pick(anilistId, CustomMediaImages.Kind.COVER, base)

    fun banner(anilistId: Int, base: String?): String? =
        pick(anilistId, CustomMediaImages.Kind.BANNER, base)

    fun order(kind: CustomMediaImages.Kind): List<ImageSource> {
        val raw = PrefManager.getVal<String>(prefFor(kind)).let { if (it == LEGACY_COVER_ORDER) DEFAULT_COVER_ORDER else it }
        if (kind == CustomMediaImages.Kind.COVER) {
            if (raw != coverRaw) {
                coverOrder = parse(raw, kind)
                coverRaw = raw
            }
            return coverOrder
        }
        if (raw != bannerRaw) {
            bannerOrder = parse(raw, kind)
            bannerRaw = raw
        }
        return bannerOrder
    }

    fun allFor(kind: CustomMediaImages.Kind): List<Pair<ImageSource, Boolean>> {
        val enabled = order(kind)
        val disabled = ImageSource.values().filter { kind in it.kinds && it !in enabled }
        return enabled.map { it to true } + disabled.map { it to false }
    }

    fun save(kind: CustomMediaImages.Kind, enabledInOrder: List<ImageSource>) {
        PrefManager.setVal(prefFor(kind), enabledInOrder.joinToString(",") { it.key })
    }

    private fun pick(anilistId: Int, kind: CustomMediaImages.Kind, base: String?): String? {
        if (anilistId <= 0 || !isEnabled()) return base
        for (source in order(kind)) {
            val value = if (source == ImageSource.AniList) {
                base
            } else {
                cache[key(anilistId, source)]?.let {
                    if (kind == CustomMediaImages.Kind.COVER) it.coverUrl else it.bannerUrl
                }
            }
            if (!value.isNullOrBlank()) return value
        }
        return base
    }

    private fun index(image: MediaImage) {
        cache[key(image.anilistId, image.source)] = image
        image.coverUrl?.takeIf { it.isNotBlank() }
            ?.let { reverse[it] = image.anilistId to CustomMediaImages.Kind.COVER }
        image.bannerUrl?.takeIf { it.isNotBlank() }
            ?.let { reverse[it] = image.anilistId to CustomMediaImages.Kind.BANNER }
    }

    private fun parse(raw: String, kind: CustomMediaImages.Kind): List<ImageSource> =
        raw.split(",")
            .mapNotNull { ImageSource.fromKey(it.trim()) }
            .filter { kind in it.kinds }
            .distinct()

    private fun prefFor(kind: CustomMediaImages.Kind) =
        if (kind == CustomMediaImages.Kind.COVER) PrefName.ImageCoverPriority else PrefName.ImageBannerPriority

    private fun key(anilistId: Int, source: ImageSource) = "$anilistId:${source.key}"
}
