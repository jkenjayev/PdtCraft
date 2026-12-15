package uz.bellissimo.pdfcraft.domain

/** One row of the "Open files" panel. */
data class OpenTab(val uri: String, val name: String)

/**
 * The files open at once. The one being viewed is first; the rest follow in the order they were
 * last viewed, which is the order the original app lists them in.
 */
class OpenFiles<T>(private val uriOf: (T) -> String) {
    private val items = ArrayList<T>()

    val all: List<T> get() = items.toList()
    val current: T? get() = items.firstOrNull()
    val size: Int get() = items.size

    fun find(uri: String): T? = items.firstOrNull { uriOf(it) == uri }

    /**
     * Puts [item] in front. With more than [MAX] files open, the one viewed longest ago that
     * [keep] does not hold on to is taken out and returned, so the caller can release it.
     */
    fun show(item: T, keep: (T) -> Boolean = { false }): List<T> {
        items.removeAll { uriOf(it) == uriOf(item) }
        items.add(0, item)
        val dropped = ArrayList<T>()
        while (items.size > MAX) {
            val victim = items.drop(1).lastOrNull { !keep(it) } ?: break
            items.remove(victim)
            dropped += victim
        }
        return dropped
    }

    /**
     * Adds [item] behind the one being viewed, as the most recently viewed of the rest, so the
     * file on screen stays in front. Over [MAX], the same eviction as [show] applies.
     */
    fun addBehind(item: T, keep: (T) -> Boolean = { false }): List<T> {
        if (items.isEmpty()) return show(item, keep)
        items.removeAll { uriOf(it) == uriOf(item) }
        items.add(if (items.isEmpty()) 0 else 1, item)
        val dropped = ArrayList<T>()
        while (items.size > MAX) {
            val victim = items.drop(1).lastOrNull { !keep(it) && it !== item } ?: break
            items.remove(victim)
            dropped += victim
        }
        return dropped
    }

    fun remove(uri: String): T? = find(uri)?.also { items.remove(it) }

    /** Empties the list and hands back what was in it. */
    fun clear(): List<T> = all.also { items.clear() }

    companion object {
        /** A limit on memory use. The original's own limit, if it has one, was not observed. */
        const val MAX = 8
    }
}
