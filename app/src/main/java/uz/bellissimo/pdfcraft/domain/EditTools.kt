package uz.bellissimo.pdfcraft.domain

/** The tools of the reader's Edit mode, in the order the Tools sheet shows them. */
enum class EditTool(val defaultColor: Int) {
    MARKUP(ToolPalette.YELLOW),
    NOTE(ToolPalette.YELLOW),
    DRAW(ToolPalette.RED),
    TEXT(ToolPalette.BLACK),
    TICK(ToolPalette.BLACK),
    SIGN(ToolPalette.BLACK),

    /** Only offered for a PDF that has form fields. */
    FORM(ToolPalette.YELLOW),
}

/** The five colours every tool offers, as 0xRRGGBB. */
object ToolPalette {
    const val YELLOW = 0xFFEB3B
    const val RED = 0xE53935
    const val GREEN = 0x43A047
    const val BLUE = 0x1E88E5
    const val BLACK = 0x000000
    val all = listOf(YELLOW, RED, GREEN, BLUE, BLACK)
}

/** The three pens of the Draw tool; [points] is the line width on the page. */
enum class PenWidth(val points: Float) {
    THIN(1f), MEDIUM(2f), THICK(4f);

    companion object {
        val DEFAULT = MEDIUM
    }
}

/** What a comment is, for its label in the Comments list. */
enum class CommentKind {
    HIGHLIGHT, UNDERLINE, STRIKE, NOTE, DRAWING, TEXT, STAMP, LINE, SHAPE;

    companion object {
        /** From the PDF annotation subtype. */
        fun of(subtype: String): CommentKind = when (subtype) {
            "Highlight" -> HIGHLIGHT
            "Underline", "Squiggly" -> UNDERLINE
            "StrikeOut" -> STRIKE
            "Text" -> NOTE
            "Ink" -> DRAWING
            "FreeText" -> TEXT
            "Stamp" -> STAMP
            "Line", "PolyLine" -> LINE
            else -> SHAPE
        }
    }
}

/** A point of a drawn stroke, in whatever space its owner says. */
data class StrokePoint(val x: Float, val y: Float)

/** A signature as drawn: strokes with both coordinates scaled to 0–1 of the drawing's own box. */
data class Signature(val strokes: List<List<StrokePoint>>, val aspect: Float) {
    val isEmpty: Boolean get() = strokes.all { it.isEmpty() }

    /**
     * The strokes placed on a page: centred on ([x], [y]) and [width] points wide, kept inside a
     * page [pageWidth] × [pageHeight] points large.
     */
    fun placed(x: Float, y: Float, width: Float, pageWidth: Float, pageHeight: Float): List<List<StrokePoint>> {
        val w = width.coerceAtMost(pageWidth).coerceAtLeast(1f)
        val h = (w / aspect.coerceIn(MIN_ASPECT, MAX_ASPECT)).coerceAtMost(pageHeight.coerceAtLeast(1f))
        val left = (x - w / 2).coerceIn(0f, (pageWidth - w).coerceAtLeast(0f))
        val top = (y - h / 2).coerceIn(0f, (pageHeight - h).coerceAtLeast(0f))
        return strokes.filter { it.isNotEmpty() }.map { stroke -> stroke.map { StrokePoint(left + it.x * w, top + it.y * h) } }
    }

    companion object {
        const val MIN_ASPECT = 0.2f
        const val MAX_ASPECT = 12f
        const val MAX_POINTS = 5_000

        /** Normalises strokes drawn anywhere on a pad to their own bounding box. Null when nothing was drawn. */
        fun of(drawn: List<List<StrokePoint>>): Signature? {
            val points = drawn.flatten()
            if (points.size < 2) return null
            val (minX, maxX) = points.minOf { it.x } to points.maxOf { it.x }
            val (minY, maxY) = points.minOf { it.y } to points.maxOf { it.y }
            val w = (maxX - minX).coerceAtLeast(1f)
            val h = (maxY - minY).coerceAtLeast(1f)
            val step = (points.size / MAX_POINTS) + 1
            val strokes = drawn.filter { it.isNotEmpty() }.map { stroke ->
                stroke.filterIndexed { i, _ -> i % step == 0 || i == stroke.lastIndex }.map { StrokePoint((it.x - minX) / w, (it.y - minY) / h) }
            }
            return Signature(strokes, (w / h).coerceIn(MIN_ASPECT, MAX_ASPECT))
        }
    }
}
