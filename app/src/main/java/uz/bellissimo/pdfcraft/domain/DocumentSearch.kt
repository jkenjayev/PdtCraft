package uz.bellissimo.pdfcraft.domain

/** One search hit: the [index]-th match on [page] (both 0-based). */
data class SearchHit(val page: Int, val index: Int)

/**
 * The hits of a search in document order and the one the reader is standing on.
 * Pages are added in ascending order while the search runs.
 */
data class SearchResults(
    val hits: List<SearchHit> = emptyList(),
    val current: Int = NONE,
    val searching: Boolean = false,
    /** More hits exist than [MAX_HITS]; the count is shown as "n+". */
    val capped: Boolean = false,
) {
    val currentHit: SearchHit? get() = hits.getOrNull(current)

    /**
     * Adds the [count] hits found on [page]. The first hit on or after [startPage], the page the
     * reader was on, becomes the current one, so searching does not throw the reader back to page 1.
     */
    fun withPage(page: Int, count: Int, startPage: Int): SearchResults {
        if (count <= 0 || capped) return this
        val room = MAX_HITS - hits.size
        val added = (0 until minOf(count, room)).map { SearchHit(page, it) }
        val pick = if (current == NONE && page >= startPage && added.isNotEmpty()) hits.size else current
        return copy(hits = hits + added, current = pick, capped = count > room)
    }

    /** The search is over; with hits only before the start page, the first one becomes current. */
    fun finished(): SearchResults = copy(searching = false, current = if (current == NONE && hits.isNotEmpty()) 0 else current)

    fun next(): SearchResults = step(1)

    fun previous(): SearchResults = step(-1)

    private fun step(by: Int): SearchResults {
        if (hits.isEmpty()) return this
        val from = if (current == NONE) (if (by > 0) -1 else 0) else current
        return copy(current = Math.floorMod(from + by, hits.size))
    }

    companion object {
        const val NONE = -1
        const val MAX_HITS = 999
    }
}

/**
 * One hit in a reflowed document: in block [block], at [range] of its text. A hit inside a table
 * has no range: it is counted and scrolled to, but not marked.
 */
data class TextHit(val block: Int, val range: IntRange?)

/** Search in Word, PowerPoint, text and Markdown documents. Upper and lower case are the same. */
object ReflowSearch {
    const val MAX_QUERY = 200

    /** [texts] holds, per block, the pieces that can be searched and whether a hit in them can be marked. */
    fun find(texts: List<List<Pair<String, Boolean>>>, query: String): List<TextHit> {
        val needle = query.take(MAX_QUERY)
        if (needle.isBlank()) return emptyList()
        val hits = ArrayList<TextHit>()
        texts.forEachIndexed { block, pieces ->
            for ((text, markable) in pieces) {
                var from = text.indexOf(needle, ignoreCase = true)
                while (from >= 0) {
                    if (hits.size >= SearchResults.MAX_HITS) return hits
                    hits += TextHit(block, if (markable) from until from + needle.length else null)
                    from = text.indexOf(needle, from + needle.length, ignoreCase = true)
                }
            }
        }
        return hits
    }

    /** The hit to stand on after a new search: the first at or after [fromBlock], else the first. */
    fun startAt(hits: List<TextHit>, fromBlock: Int): Int =
        if (hits.isEmpty()) SearchResults.NONE else hits.indexOfFirst { it.block >= fromBlock }.let { if (it < 0) 0 else it }
}
