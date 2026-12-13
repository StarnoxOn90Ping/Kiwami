package nox.kiwami.media.images

import nox.kiwami.R

enum class ImageSource(
    val key: String,
    val labelRes: Int,
    val kinds: Set<CustomMediaImages.Kind>
) {
    AniList(
        "anilist",
        R.string.image_source_anilist,
        setOf(CustomMediaImages.Kind.COVER, CustomMediaImages.Kind.BANNER)
    ),
    Mal("mal", R.string.image_source_mal, setOf(CustomMediaImages.Kind.COVER)),
    Kitsu(
        "kitsu",
        R.string.image_source_kitsu,
        setOf(CustomMediaImages.Kind.COVER, CustomMediaImages.Kind.BANNER)
    ),
    Tmdb(
        "tmdb",
        R.string.image_source_tmdb,
        setOf(CustomMediaImages.Kind.COVER, CustomMediaImages.Kind.BANNER)
    );

    companion object {
        fun fromKey(key: String): ImageSource? = values().firstOrNull { it.key == key }
    }
}
