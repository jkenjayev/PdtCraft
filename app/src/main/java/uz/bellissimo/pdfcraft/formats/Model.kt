package uz.bellissimo.pdfcraft.formats

/** A run of text with one style. */
data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

/** One vertical piece of a reflowed document. */
sealed interface Block {
    data class Heading(val level: Int, val spans: List<Span>) : Block
    data class Paragraph(val spans: List<Span>) : Block
    data class ListItem(val marker: String, val spans: List<Span>) : Block
    data class Quote(val spans: List<Span>) : Block
    data class Code(val text: String) : Block

    /** An embedded picture, still encoded (PNG, JPEG, …). */
    class Image(val bytes: ByteArray) : Block

    /** A picture the file points at but does not carry (a Markdown link, a missing part). */
    data object MissingImage : Block
    data class Table(val rows: List<List<String>>) : Block
    data object Divider : Block
}

/** Word, PowerPoint, text and Markdown files all become this: blocks to read top to bottom. */
data class ReflowDocument(val blocks: List<Block>) {
    val plainText: String
        get() = blocks.mapNotNull { block ->
            when (block) {
                is Block.Heading -> block.spans.text()
                is Block.Paragraph -> block.spans.text()
                is Block.ListItem -> "${block.marker} ${block.spans.text()}"
                is Block.Quote -> block.spans.text()
                is Block.Code -> block.text
                is Block.Table -> block.rows.joinToString("\n") { it.joinToString("\t") }
                is Block.Image, Block.MissingImage, Block.Divider -> null
            }
        }.joinToString("\n\n")

    /** Per block, the text search looks through; a hit in a table cell cannot be marked. */
    val searchable: List<List<Pair<String, Boolean>>>
        get() = blocks.map { block ->
            when (block) {
                is Block.Heading -> listOf(block.spans.text() to true)
                is Block.Paragraph -> listOf(block.spans.text() to true)
                is Block.ListItem -> listOf(block.spans.text() to true)
                is Block.Quote -> listOf(block.spans.text() to true)
                is Block.Code -> listOf(block.text to true)
                is Block.Table -> block.rows.flatten().map { it to false }
                else -> emptyList()
            }
        }

    val wordCount: Int get() = plainText.split(Regex("\\s+")).count { it.isNotBlank() }
}

fun List<Span>.text(): String = joinToString("") { it.text }

/** One worksheet: a grid of already formatted cell texts. */
class Sheet(val name: String, val rows: List<List<String>>, val truncated: Boolean = false, val images: List<ByteArray> = emptyList()) {
    val columnCount: Int get() = rows.maxOfOrNull { it.size } ?: 0
}

/** A cell the reader tapped: its spreadsheet name ("A2") and its whole text. */
data class CellRef(val label: String, val text: String) {
    companion object {
        /** The cell at 0-based [row] and [column], or null when there is nothing in it to show. */
        fun of(row: Int, column: Int, text: String): CellRef? =
            if (row < 0 || column < 0 || text.isBlank()) null else CellRef("${columnLabel(column)}${row + 1}", text)
    }
}

/** Excel workbooks and CSV files. */
class Workbook(val sheets: List<Sheet>)

/** Spreadsheet column letters: 0 → A, 25 → Z, 26 → AA. */
fun columnLabel(index: Int): String {
    var n = index
    val out = StringBuilder()
    do {
        out.insert(0, 'A' + n % 26)
        n = n / 26 - 1
    } while (n >= 0)
    return out.toString()
}

/** The file is not what its type promises (not a zip, a missing part, broken XML). */
class DamagedFileException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The file would need more memory than the app allows itself. */
class TooLargeException(message: String) : Exception(message)
