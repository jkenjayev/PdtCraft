package uz.bellissimo.pdfcraft.domain

/** One page of the arrangement: a copy of page [source] of the open document, turned [turn] degrees clockwise. */
data class PageSlot(val id: Int, val source: Int, val turn: Int = 0)

/**
 * The Organize screen's pages: their order, turns and the selection. Immutable; every tool
 * returns the next arrangement, or this one when it has nothing to do.
 */
data class PageArrangement(
    val slots: List<PageSlot>,
    val selected: Set<Int> = emptySet(),
    /** How many pages the document had when the screen opened. */
    val originalCount: Int = slots.size,
    private val nextId: Int = slots.size,
) {

    val count: Int get() = slots.size

    /** Whether anything differs from the document as opened. */
    val changed: Boolean get() = slots.size != originalCount || slots.withIndex().any { (at, slot) -> slot.source != at || slot.turn != 0 }

    private fun next(slots: List<PageSlot> = this.slots, selected: Set<Int> = this.selected, nextId: Int = this.nextId) = copy(slots = slots, selected = selected, nextId = nextId)

    fun toggled(id: Int): PageArrangement = if (slots.none { it.id == id }) this else next(selected = if (id in selected) selected - id else selected + id)

    fun allSelected(): PageArrangement = next(selected = slots.mapTo(HashSet()) { it.id })

    fun noneSelected(): PageArrangement = next(selected = emptySet())

    /** Turns the selected pages a quarter turn; [clockwise] or the other way. */
    fun turned(clockwise: Boolean): PageArrangement {
        if (selected.isEmpty()) return this
        val step = if (clockwise) 90 else 270
        return next(slots.map { if (it.id in selected) it.copy(turn = (it.turn + step) % 360) else it })
    }

    /** Moves each selected page one place towards the start; pages already at the start stay. */
    fun earlier(): PageArrangement = shifted(slots, selected)

    /** Moves each selected page one place towards the end. */
    fun later(): PageArrangement = shifted(slots.asReversed(), selected, reversed = true)

    private fun shifted(inOrder: List<PageSlot>, chosen: Set<Int>, reversed: Boolean = false): PageArrangement {
        if (chosen.isEmpty()) return this
        val out = inOrder.toMutableList()
        for (at in 1 until out.size) {
            if (out[at].id in chosen && out[at - 1].id !in chosen) {
                val moved = out[at]
                out[at] = out[at - 1]
                out[at - 1] = moved
            }
        }
        val result = if (reversed) out.asReversed().toList() else out
        return if (result == slots) this else next(result)
    }

    /** Copies of the selected pages, in order, placed after the last of them. */
    fun duplicated(): PageArrangement {
        val picked = slots.filter { it.id in selected }
        if (picked.isEmpty() || slots.size + picked.size > MAX_PAGES) return this
        val after = slots.indexOfLast { it.id in selected } + 1
        val copies = picked.mapIndexed { i, slot -> slot.copy(id = nextId + i) }
        return next(slots.subList(0, after) + copies + slots.subList(after, slots.size), nextId = nextId + copies.size)
    }

    /** Without the selected pages; null when that would leave no page. */
    fun deleted(): PageArrangement? {
        if (selected.isEmpty()) return this
        val kept = slots.filter { it.id !in selected }
        return if (kept.isEmpty()) null else next(kept, emptySet())
    }

    /** The page at position [from] dropped at position [to]. */
    fun moved(from: Int, to: Int): PageArrangement {
        if (from !in slots.indices || to !in slots.indices || from == to) return this
        val out = slots.toMutableList()
        out.add(to, out.removeAt(from))
        return next(out)
    }

    /** The selected pages in their order, for Extract to file. */
    fun selection(): List<PageSlot> = slots.filter { it.id in selected }

    companion object {
        const val MAX_PAGES = 20_000

        fun of(pageCount: Int): PageArrangement = PageArrangement(List(pageCount.coerceIn(0, MAX_PAGES)) { PageSlot(it, it) })
    }
}

/** How Split cuts a document: the 1-based page ranges of the parts, in order. */
object SplitPlan {
    private const val MAX_STARTS = 1_000

    /** A new part every [perFile] pages; empty when that is not a real split. */
    fun everyN(pageCount: Int, perFile: Int?): List<IntRange> {
        if (perFile == null || perFile < 1) return emptyList()
        return cut(pageCount, (1 + perFile..pageCount step perFile).toList())
    }

    /** A new part starting at each page named in [starts] ("5, 12"); what is not a page of the document is ignored. */
    fun atPages(pageCount: Int, starts: String): List<IntRange> =
        cut(pageCount, starts.split(',', ' ', ';').asSequence().mapNotNull { it.trim().toIntOrNull() }.take(MAX_STARTS).toList())

    private fun cut(pageCount: Int, starts: List<Int>): List<IntRange> {
        val firsts = (starts.filter { it in 2..pageCount } + 1).distinct().sorted()
        if (firsts.size < 2) return emptyList()
        return firsts.mapIndexed { i, first -> first..(firsts.getOrNull(i + 1)?.minus(1) ?: pageCount) }
    }

    /** "1–3, 4–6, 7–8"; a one-page part is just its number. Long lists end with "…". */
    fun describe(parts: List<IntRange>, limit: Int = 12): String =
        parts.take(limit).joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" } + if (parts.size > limit) ", …" else ""
}

/** Names offered for the files the page tools write. */
object OutputNames {
    const val MERGED = "merged.pdf"

    private fun base(name: String): String = name.substringBeforeLast('.', name).replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(80).ifEmpty { "document" }

    /** "report.pdf" → "report-pages.pdf". */
    fun extracted(name: String): String = "${base(name)}-pages.pdf"

    /** "report.pdf", part 2 → "report-2.pdf". */
    fun part(name: String, number: Int): String = "${base(name)}-$number.pdf"

    /** "notes.docx" → "notes.pdf". */
    fun asPdf(name: String): String = "${base(name)}.pdf"
}

/** The list of files Create PDF will join. Immutable. */
data class MergeList(val items: List<MergeItem> = emptyList()) {
    fun added(more: List<MergeItem>): MergeList = MergeList((items + more).take(MAX_ITEMS))
    fun removed(at: Int): MergeList = if (at in items.indices) MergeList(items.filterIndexed { i, _ -> i != at }) else this
    fun moved(from: Int, to: Int): MergeList {
        if (from !in items.indices || to !in items.indices || from == to) return this
        val out = items.toMutableList()
        out.add(to, out.removeAt(from))
        return MergeList(out)
    }

    companion object {
        const val MAX_ITEMS = 200
    }
}

data class MergeItem(val uri: String, val name: String)

/** A file another app shared with this one. */
data class SharedFile(val item: MergeItem, val accepted: Boolean, val picture: Boolean)

/** What happens to shared files. */
sealed interface SharedRoute {
    /** Whatever can be used starts Create PDF, one file or many. */
    data class Create(val items: List<MergeItem>) : SharedRoute

    /** Nothing that was shared can be used. */
    data object Unusable : SharedRoute
}

object SharedFiles {
    fun route(files: List<SharedFile>): SharedRoute {
        val usable = files.filter { it.accepted }.distinctBy { it.item.uri }.take(MergeList.MAX_ITEMS)
        return if (usable.isEmpty()) SharedRoute.Unusable else SharedRoute.Create(usable.map { it.item })
    }
}
