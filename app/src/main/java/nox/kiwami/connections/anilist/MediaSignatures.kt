package nox.kiwami.connections.anilist

import nox.kiwami.media.Media
import nox.kiwami.profile.User

fun mediaSignature(m: Media): String = buildString {
    append(m.id).append('|').append(m.cover).append('|').append(m.cinematicCover).append('|').append(m.userPreferredName).append('|')
    append(m.banner).append('|')
    append(m.userProgress).append('|').append(m.userProgressVolumes).append('|')
    append(m.userStatus).append('|').append(m.userScore).append('|').append(m.userUpdatedAt).append('|')
    append(m.meanScore).append('|').append(m.status).append('|').append(m.format).append('|')
    append(m.isFav).append('|').append(m.timeUntilAiring).append('|')
    append(m.anime?.totalEpisodes).append('|').append(m.anime?.nextAiringEpisode).append('|')
    append(m.anime?.nextAiringEpisodeTime).append('|').append(m.manga?.totalChapters)
}

fun mediaListSignature(list: List<Media>): String = list.joinToString("\n") { mediaSignature(it) }

fun userStatusSignature(list: List<User>): String = list.joinToString("\n") {
    "${it.id}|${it.name}|${it.pfp}|${it.status}|${it.progress}|${it.nextAiringEpisode}|${it.activity.size}"
}
