package uz.bellissimo.pdfcraft.domain

import uz.bellissimo.pdfcraft.formats.Block
import uz.bellissimo.pdfcraft.formats.ReflowDocument
import uz.bellissimo.pdfcraft.formats.Span
import uz.bellissimo.pdfcraft.formats.Workbook

/** How one piece of a printed document looks. */
enum class PrintStyle { TITLE, HEADING, SUBHEADING, BODY, LIST, QUOTE, CODE }

/** One piece of a document on its way to becoming PDF pages. */
sealed interface PrintRun {
    data class Text(val spans: List<Span>, val style: PrintStyle) : PrintRun

    /** An embedded picture, still encoded. */
    class Picture(val bytes: ByteArray) : PrintRun

    data object Rule : PrintRun
}

/** Turns what the readers show into the runs "Save as PDF" and "Create PDF" put on paper. */
object PrintLayout {
    /** Rows and cells past these are left out, so a huge sheet cannot make an endless PDF. */
    const val MAX_ROWS = 5_000
    const val MAX_CELL_CHARS = 200
    private const val CELL_GAP = "  |  "

    fun of(document: ReflowDocument): List<PrintRun> = document.blocks.flatMap { block ->
        when (block) {
            is Block.Heading -> listOf(PrintRun.Text(block.spans, headingStyle(block.level)))
            is Block.Paragraph -> listOf(PrintRun.Text(block.spans, PrintStyle.BODY))
            is Block.ListItem -> listOf(PrintRun.Text(listOf(Span("${block.marker}  ")) + block.spans, PrintStyle.LIST))
            is Block.Quote -> listOf(PrintRun.Text(block.spans, PrintStyle.QUOTE))
            is Block.Code -> listOf(PrintRun.Text(listOf(Span(block.text)), PrintStyle.CODE))
            is Block.Table -> rows(block.rows)
            is Block.Image -> listOf(PrintRun.Picture(block.bytes))
            Block.Divider -> listOf(PrintRun.Rule)
            Block.MissingImage -> emptyList()
        }
    }.filterNot { it is PrintRun.Text && it.spans.all { span -> span.text.isBlank() } }

    fun of(workbook: Workbook): List<PrintRun> = workbook.sheets.flatMap { sheet ->
        val title = if (sheet.name.isNotBlank()) listOf(PrintRun.Text(listOf(Span(sheet.name)), PrintStyle.HEADING)) else emptyList()
        title + rows(sheet.rows) + sheet.images.map { PrintRun.Picture(it) }
    }

    private fun headingStyle(level: Int) = when {
        level <= 1 -> PrintStyle.TITLE
        level == 2 -> PrintStyle.HEADING
        else -> PrintStyle.SUBHEADING
    }

    private fun rows(rows: List<List<String>>): List<PrintRun> = rows.asSequence().take(MAX_ROWS)
        .filter { row -> row.any { it.isNotBlank() } }
        .map { row -> PrintRun.Text(listOf(Span(row.joinToString(CELL_GAP) { it.replace('\n', ' ').take(MAX_CELL_CHARS) })), PrintStyle.CODE) }
        .toList()
}
