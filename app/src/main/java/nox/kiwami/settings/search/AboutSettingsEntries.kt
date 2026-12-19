package nox.kiwami.settings.search

import android.content.Context
import nox.kiwami.R
import nox.kiwami.changelog.ChangelogActivity
import nox.kiwami.settings.FAQActivity
import nox.kiwami.settings.SettingsAboutActivity

internal fun MutableList<SearchableSetting>.addAboutSettings(context: Context) {
    add(
        SearchableSetting(
            title = context.getString(R.string.faq),
            desc = context.getString(R.string.faq_desc),
            icon = R.drawable.ic_round_help_24,
            category = context.getString(R.string.about),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.about)}",
            targetActivity = FAQActivity::class.java,
            highlightKey = context.getString(R.string.faq)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.changelog),
            desc = context.getString(R.string.changelog_desc),
            icon = R.drawable.ic_round_history_24,
            category = context.getString(R.string.about),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.about)}",
            targetActivity = ChangelogActivity::class.java,
            highlightKey = context.getString(R.string.changelog)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.devs),
            desc = context.getString(R.string.devs_desc),
            icon = R.drawable.ic_round_code_24,
            category = context.getString(R.string.about),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.about)}",
            targetActivity = SettingsAboutActivity::class.java,
            highlightKey = context.getString(R.string.devs)
        )
    )
    add(
        SearchableSetting(
            title = context.getString(R.string.privacy_policy),
            desc = context.getString(R.string.privacy_policy_desc),
            icon = R.drawable.ic_shield,
            category = context.getString(R.string.about),
            breadcrumbs = "${context.getString(R.string.settings)} > ${context.getString(R.string.about)}",
            targetActivity = SettingsAboutActivity::class.java,
            highlightKey = context.getString(R.string.privacy_policy)
        )
    )
}
