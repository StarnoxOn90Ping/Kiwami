package nox.kiwami.connections.listimport

import nox.kiwami.connections.mal.MalMapper

enum class ListField { Status, Progress, Score, Repeat }

enum class Newer { AniList, Mal, Unknown }

data class EntryPair(
    val anilist: ListEntry,
    val mal: ListEntry,
    val differences: Set<ListField>
) {
    val newer: Newer
        get() {
            val first = anilist.updatedAt
            val second = mal.updatedAt
            return when {
                first == null || second == null -> Newer.Unknown
                first > second -> Newer.AniList
                first < second -> Newer.Mal
                else -> Newer.Unknown
            }
        }
}

data class ListComparison(
    val same: List<EntryPair>,
    val differing: List<EntryPair>,
    val onlyAnilist: List<ListEntry>,
    val onlyMal: List<ListEntry>,
    val noMalId: List<ListEntry>
)

object ListComparer {
    fun compare(anilist: List<ListEntry>, mal: List<ListEntry>): ListComparison {
        val malByKey = HashMap<Pair<Boolean, Int>, ListEntry>()
        mal.forEach { entry -> entry.malId?.let { malByKey[entry.isAnime to it] = entry } }

        val same = ArrayList<EntryPair>()
        val differing = ArrayList<EntryPair>()
        val onlyAnilist = ArrayList<ListEntry>()
        val noMalId = ArrayList<ListEntry>()
        val matched = HashSet<Pair<Boolean, Int>>()

        for (entry in anilist) {
            val malId = entry.malId
            if (malId == null) {
                noMalId += entry
                continue
            }
            val key = entry.isAnime to malId
            val counterpart = malByKey[key]
            if (counterpart == null) {
                onlyAnilist += entry
                continue
            }
            matched += key
            val differences = differencesOf(entry, counterpart)
            val pair = EntryPair(entry, counterpart, differences)
            if (differences.isEmpty()) same += pair else differing += pair
        }

        val onlyMal = mal.filter { entry ->
            val malId = entry.malId
            malId != null && (entry.isAnime to malId) !in matched
        }
        return ListComparison(same, differing, onlyAnilist, onlyMal, noMalId)
    }

    private fun differencesOf(anilist: ListEntry, mal: ListEntry): Set<ListField> {
        val found = LinkedHashSet<ListField>()
        if (anilist.status != mal.status) found += ListField.Status
        if (anilist.progress != mal.progress || anilist.volumes != mal.volumes) {
            found += ListField.Progress
        }
        if (MalMapper.scoreToMal(anilist.scoreRaw) != MalMapper.scoreToMal(mal.scoreRaw)) {
            found += ListField.Score
        }
        if (anilist.repeat != mal.repeat) found += ListField.Repeat
        return found
    }
}
