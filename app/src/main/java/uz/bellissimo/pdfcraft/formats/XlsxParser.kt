package uz.bellissimo.pdfcraft.formats

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream

/**
 * Reads an Excel workbook (.xlsx): every sheet as a grid of cell texts, plus the pictures placed
 * on it. Sheets are streamed (SAX) and cut off at [MAX_ROWS] × [MAX_COLUMNS] so that a huge
 * workbook stays readable on a phone. Formulas show their stored result; dates show as stored.
 */
class XlsxParser : WorkbookParser {

    override fun parse(bytes: ByteArray): Workbook {
        val pkg = OoxmlPackage.open(bytes)
        val main = "xl/workbook.xml"
        val rels = pkg.relationships(main)
        val shared = pkg.bytes("xl/sharedStrings.xml")?.let(::readSharedStrings).orEmpty()
        val sheets = pkg.xml(main).documentElement.child("sheets")?.children("sheet").orEmpty().mapNotNull { entry ->
            val path = relationshipId(entry)?.let(rels::get) ?: return@mapNotNull null
            val data = pkg.bytes(path) ?: return@mapNotNull null
            val handler = SheetHandler(shared)
            parseSax(data, handler)
            Sheet(entry.getAttribute("name").ifBlank { "Sheet" }, handler.rows(), handler.truncated, images(pkg, path))
        }
        if (sheets.isEmpty()) throw DamagedFileException("the workbook has no sheets")
        return Workbook(sheets)
    }

    private fun relationshipId(sheet: org.w3c.dom.Element): String? {
        val map = sheet.attributes
        for (i in 0 until map.length) {
            val a = map.item(i)
            if (a.local == "id" && a.nodeName.contains(':')) return a.nodeValue
        }
        return null
    }

    /** Pictures of a sheet: sheet → drawing part → image parts. */
    private fun images(pkg: OoxmlPackage, sheetPath: String): List<ByteArray> =
        pkg.relationships(sheetPath).values.filter { it.contains("/drawings/") && it.endsWith(".xml") }.flatMap { drawing ->
            val drawingRels = pkg.relationships(drawing)
            pkg.xmlOrNull(drawing)?.documentElement?.descendants("blip").orEmpty()
                .mapNotNull { it.attr("embed")?.let(drawingRels::get)?.let(pkg::bytes) }
        }

    private fun parseSax(bytes: ByteArray, handler: DefaultHandler) {
        try {
            OoxmlPackage.saxFactory().newSAXParser().parse(ByteArrayInputStream(bytes), handler)
        } catch (e: StopParsing) {
            // The row limit was reached; what was read is kept.
        } catch (e: TooLargeException) {
            throw e
        } catch (e: Exception) {
            throw DamagedFileException("unreadable sheet", e)
        }
    }

    private fun readSharedStrings(bytes: ByteArray): List<String> {
        val out = ArrayList<String>()
        parseSax(bytes, object : DefaultHandler() {
            private val text = StringBuilder()
            private var inText = false
            private var phonetic = 0
            private var chars = 0L

            override fun startElement(uri: String?, localName: String, qName: String, attributes: Attributes) {
                when (localName.ifEmpty { qName }) {
                    "si" -> text.setLength(0)
                    "rPh" -> phonetic++
                    "t" -> inText = phonetic == 0
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (!inText) return
                chars += length
                if (chars > MAX_TEXT_CHARS) throw TooLargeException("too much text in the workbook")
                text.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String, qName: String) {
                when (localName.ifEmpty { qName }) {
                    "t" -> inText = false
                    "rPh" -> phonetic--
                    "si" -> out.add(text.toString())
                }
            }
        })
        return out
    }

    private class StopParsing : RuntimeException()

    private class SheetHandler(private val shared: List<String>) : DefaultHandler() {
        private val grid = ArrayList<ArrayList<String>>()
        private val value = StringBuilder()
        private var row = -1
        private var column = -1
        private var type = ""
        private var capture = false
        var truncated = false
            private set

        fun rows(): List<List<String>> {
            // Trailing empty rows and cells carry nothing to read.
            val trimmed = grid.map { r -> r.dropLastWhile { it.isEmpty() } }
            return trimmed.dropLastWhile { it.isEmpty() }
        }

        override fun startElement(uri: String?, localName: String, qName: String, attributes: Attributes) {
            when (localName.ifEmpty { qName }) {
                "row" -> {
                    row = attributes.getValue("r")?.toIntOrNull()?.minus(1) ?: (row + 1)
                    column = -1
                    if (row >= MAX_ROWS) {
                        truncated = true
                        throw StopParsing()
                    }
                }
                "c" -> {
                    column = attributes.getValue("r")?.let(::columnIndex) ?: (column + 1)
                    type = attributes.getValue("t").orEmpty()
                    value.setLength(0)
                }
                "v", "t" -> capture = true
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (capture) value.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String, qName: String) {
            when (localName.ifEmpty { qName }) {
                "v", "t" -> capture = false
                "c" -> store(cellText(type, value.toString(), shared))
            }
        }

        private fun store(text: String) {
            if (text.isEmpty() || row < 0 || column < 0) return
            if (column >= MAX_COLUMNS) {
                truncated = true
                return
            }
            while (grid.size <= row) grid.add(ArrayList())
            val cells = grid[row]
            while (cells.size <= column) cells.add("")
            cells[column] = text
        }
    }

    companion object {
        const val MAX_ROWS = 2_000
        const val MAX_COLUMNS = 100
        const val MAX_TEXT_CHARS = 20_000_000L

        /** `"C7"` → 2. */
        fun columnIndex(reference: String): Int {
            var n = 0
            for (ch in reference) {
                if (!ch.isLetter()) break
                n = n * 26 + (ch.uppercaseChar() - 'A' + 1)
            }
            return n - 1
        }

        fun cellText(type: String, raw: String, shared: List<String>): String = when (type) {
            "s" -> raw.trim().toIntOrNull()?.let(shared::getOrNull).orEmpty()
            "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
            "inlineStr", "str", "e" -> raw
            else -> number(raw.trim())
        }

        /** Stored numbers lose float noise and a pointless `.0`: `3.0` → `3`, `0.30000000000000004` → `0.3`. */
        fun number(raw: String): String {
            val d = raw.toDoubleOrNull() ?: return raw
            if (d.isNaN() || d.isInfinite()) return raw
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return d.toLong().toString()
            return java.math.BigDecimal(d).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString()
        }
    }
}
