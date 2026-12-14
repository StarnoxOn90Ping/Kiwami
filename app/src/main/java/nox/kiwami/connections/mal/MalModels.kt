package nox.kiwami.connections.mal

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MalPicture(
    val medium: String? = null,
    val large: String? = null
)

@Serializable
data class MalAlternativeTitles(
    val synonyms: List<String> = emptyList(),
    val en: String? = null,
    val ja: String? = null
)

@Serializable
data class MalListStatus(
    val status: String? = null,
    val score: Int = 0,
    @SerialName("num_episodes_watched") val episodesWatched: Int = 0,
    @SerialName("num_chapters_read") val chaptersRead: Int = 0,
    @SerialName("num_volumes_read") val volumesRead: Int = 0,
    @SerialName("is_rewatching") val isRewatching: Boolean = false,
    @SerialName("is_rereading") val isRereading: Boolean = false,
    @SerialName("num_times_rewatched") val timesRewatched: Int = 0,
    @SerialName("num_times_reread") val timesReread: Int = 0,
    val priority: Int = 0,
    val comments: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("finish_date") val finishDate: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class MalMedia(
    val id: Int,
    val title: String,
    @SerialName("main_picture") val mainPicture: MalPicture? = null,
    @SerialName("alternative_titles") val alternativeTitles: MalAlternativeTitles? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val status: String? = null,
    @SerialName("num_episodes") val numEpisodes: Int = 0,
    @SerialName("num_volumes") val numVolumes: Int = 0,
    @SerialName("num_chapters") val numChapters: Int = 0,
    @SerialName("my_list_status") val myListStatus: MalListStatus? = null
)

@Serializable
data class MalListItem(
    val node: MalMedia,
    @SerialName("list_status") val listStatus: MalListStatus? = null
)

@Serializable
data class MalPaging(
    val next: String? = null
)

@Serializable
data class MalListPage(
    val data: List<MalListItem> = emptyList(),
    val paging: MalPaging? = null
)

data class MalEntryUpdate(
    val status: String? = null,
    val score: Int? = null,
    val progress: Int? = null,
    val volumes: Int? = null,
    val repeating: Boolean? = null,
    val repeatCount: Int? = null,
    val priority: Int? = null,
    val comments: String? = null,
    val startDate: String? = null,
    val finishDate: String? = null
)

@Serializable
data class MalUser(
    val id: Int,
    val name: String,
    val picture: String? = null
)
