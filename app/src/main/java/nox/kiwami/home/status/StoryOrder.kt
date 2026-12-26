package nox.kiwami.home.status

import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.profile.User
import nox.kiwami.settings.saving.PrefManager

fun sortUserStatusList(users: List<User>): ArrayList<User> {
    if (users.isEmpty()) return arrayListOf()
    val watchedActivity = PrefManager.getCustomVal<Set<String>>("activities", emptySet())
        .mapNotNull { it.toIntOrNull() }.toSet()

    val currentUser = users.firstOrNull { it.id == Anilist.userid }
    val otherUsers = users.filter { it.id != Anilist.userid }

    val sortedOthers = otherUsers.sortedWith(
        compareBy<User> { user ->
            user.activity.isNotEmpty() && user.activity.all { watchedActivity.contains(it.id) }
        }.thenByDescending { user ->
            user.activity.maxOfOrNull { it.createdAt } ?: 0
        }
    )

    val result = ArrayList<User>()
    if (currentUser != null) {
        result.add(currentUser)
    }
    result.addAll(sortedOthers)
    return result
}
