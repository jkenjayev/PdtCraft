package uz.bellissimo.pdfcraft.formats

/** Reads a CSV file as one sheet. Understands quotes, doubled quotes, line breaks inside quotes, and `,` `;` or tab separators. */
class CsvParser(private val sheetName: String = "CSV") : WorkbookParser {

    override fun parse(bytes: ByteArray): Workbook {
        val text = TextDecoder.decode(bytes)
        val separator = detectSeparator(text.lineSequence().firstOrNull().orEmpty())
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var truncated = false
        var i = 0
        fun endCell() {
            row.add(cell.toString())
            cell.setLength(0)
        }
        fun endRow() {
            endCell()
            if (row.any { it.isNotEmpty() }) rows.add(row)
            row = ArrayList()
        }
        while (i < text.length) {
            val ch = text[i]
            when {
                quoted && ch == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                ch == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                !quoted && ch == separator -> endCell()
                !quoted && ch == '\n' -> {
                    endRow()
                    if (rows.size >= XlsxParser.MAX_ROWS) { truncated = true; break }
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (!truncated && (cell.isNotEmpty() || row.isNotEmpty())) endRow()
        return Workbook(listOf(Sheet(sheetName, rows.map { it.take(XlsxParser.MAX_COLUMNS) }, truncated)))
    }

    companion object {
        fun detectSeparator(firstLine: String): Char =
            listOf(',', ';', '\t').maxByOrNull { candidate -> firstLine.count { it == candidate } }?.takeIf { firstLine.contains(it) } ?: ','
    }
}
