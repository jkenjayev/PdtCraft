package uz.bellissimo.pdfcraft.domain

import uz.bellissimo.pdfcraft.engine.PagePoint
import uz.bellissimo.pdfcraft.engine.SelectUnit

/** Where to look for text under a finger. */
object TextPicking {
    /** How far around a held point to look for a word, in page points (a finger is wider than a letter). */
    private val NEARBY = listOf(0f to -4f, 0f to 4f, -4f to 0f, 4f to 0f, 0f to -8f, 0f to 8f, -8f to 0f, 8f to 0f)

    /**
     * The point pairs to try, in order. A word hold tries the point itself, then the points
     * around it, so a hold just between two words or lines still finds one. A range is tried as is.
     */
    fun near(from: PagePoint, to: PagePoint, unit: SelectUnit): List<Pair<PagePoint, PagePoint>> {
        if (unit != SelectUnit.WORD) return listOf(from to to)
        return listOf(from to to) + NEARBY.map { (dx, dy) ->
            val p = PagePoint(from.x + dx, from.y + dy)
            p to p
        }
    }
}
