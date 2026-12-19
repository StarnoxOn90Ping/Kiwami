package nox.kiwami.changelog

data class ChangelogSection(val title: String, val items: List<String>)

data class ChangelogRelease(
    val tag: String,
    val version: String,
    val prerelease: Boolean,
    val summary: String,
    val sections: List<ChangelogSection>
)

object ChangelogParser {
    private val ignoredItems = setOf("update", "updates")

    fun baseVersion(raw: String): String = raw.trim().removePrefix("v").substringBefore('-')

    fun parse(tag: String, prerelease: Boolean, body: String?): ChangelogRelease {
        val summaryLines = ArrayList<String>()
        val sections = ArrayList<ChangelogSection>()
        var title: String? = null
        var items = ArrayList<String>()

        fun flush() {
            val name = title
            if (name != null && items.isNotEmpty()) sections.add(ChangelogSection(name, items))
            items = ArrayList()
        }

        body.orEmpty().lines().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("### ") -> {
                    flush()
                    title = line.removePrefix("### ").trim()
                }

                line.startsWith("#") -> Unit
                title == null -> summaryLines.add(line)
                line.startsWith("- ") || line.startsWith("* ") -> {
                    val item = line.drop(2).trim()
                    if (item.isNotEmpty() && item.lowercase() !in ignoredItems) items.add(item)
                }
            }
        }
        flush()

        return ChangelogRelease(
            tag = tag,
            version = baseVersion(tag),
            prerelease = prerelease,
            summary = summaryLines.joinToString("\n").trim(),
            sections = sections
        )
    }
}
