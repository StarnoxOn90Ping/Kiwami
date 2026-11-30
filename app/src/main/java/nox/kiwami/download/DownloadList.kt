package nox.kiwami.download

internal class DownloadList(initial: List<DownloadedType>) : Iterable<DownloadedType> {
    private val items = ArrayList(initial)

    override fun iterator(): Iterator<DownloadedType> =
        synchronized(items) { ArrayList(items) }.iterator()

    fun add(item: DownloadedType) {
        synchronized(items) { items.add(item) }
    }

    fun clear() {
        synchronized(items) { items.clear() }
    }

    fun removeAll(predicate: (DownloadedType) -> Boolean): Boolean =
        synchronized(items) { items.removeAll(predicate) }

    fun any(predicate: (DownloadedType) -> Boolean): Boolean =
        synchronized(items) { items.any(predicate) }

    fun firstOrNull(predicate: (DownloadedType) -> Boolean): DownloadedType? =
        synchronized(items) { items.firstOrNull(predicate) }
}
