package uz.bellissimo.pdfcraft.formats

import org.w3c.dom.Element

/** Reads a Word document (.docx) into reflowable blocks: headings, styled text, lists, pictures, tables. */
class DocxParser : ReflowParser {

    override fun parse(bytes: ByteArray): ReflowDocument {
        val pkg = OoxmlPackage.open(bytes)
        val main = "word/document.xml"
        val body = pkg.xml(main).documentElement.child("body") ?: throw DamagedFileException("the document has no body")
        val reader = BodyReader(pkg, pkg.relationships(main))
        reader.readContainer(body)
        return ReflowDocument(reader.blocks)
    }

    private class BodyReader(private val pkg: OoxmlPackage, private val rels: Map<String, String>) {
        val blocks = ArrayList<Block>()

        fun readContainer(container: Element) {
            for (child in container.childElements()) {
                when (child.local) {
                    "p" -> readParagraph(child)
                    "tbl" -> readTable(child)
                    "sdt" -> child.child("sdtContent")?.let(::readContainer)
                }
            }
        }

        private fun readParagraph(p: Element) {
            val properties = p.child("pPr")
            val style = properties?.child("pStyle")?.attr("val").orEmpty()
            val heading = headingLevel(style)
            val listed = properties?.child("numPr") != null
            val spans = ArrayList<Span>()

            fun flush() {
                val merged = mergeSpans(spans)
                spans.clear()
                if (merged.text().isBlank()) return
                blocks += when {
                    heading != null -> Block.Heading(heading, merged)
                    listed -> Block.ListItem("•", merged)
                    else -> Block.Paragraph(merged)
                }
            }

            fun walk(e: Element, bold: Boolean, italic: Boolean) {
                for (child in e.childElements()) {
                    when (child.local) {
                        "pPr", "rPr" -> Unit
                        "r" -> {
                            val rPr = child.child("rPr")
                            walk(child, rPr?.child("b")?.isOn() ?: false, rPr?.child("i")?.isOn() ?: false)
                        }
                        "t" -> spans += Span(child.textContent.orEmpty(), bold, italic)
                        "tab" -> spans += Span("\t", bold, italic)
                        "br", "cr" -> spans += Span("\n", bold, italic)
                        "blip" -> {
                            flush()
                            val part = child.attr("embed")?.let(rels::get)?.let(pkg::bytes)
                            blocks += if (part != null) Block.Image(part) else Block.MissingImage
                        }
                        else -> walk(child, bold, italic)
                    }
                }
            }
            walk(p, bold = false, italic = false)
            flush()
        }

        private fun readTable(tbl: Element) {
            val rows = tbl.children("tr").map { row ->
                row.children("tc").map { cell ->
                    cell.descendants("p").joinToString("\n") { p -> p.descendants("t").joinToString("") { it.textContent.orEmpty() } }.trim()
                }
            }.filter { it.isNotEmpty() }
            if (rows.isNotEmpty()) blocks += Block.Table(rows)
        }

        private fun headingLevel(style: String): Int? {
            val lower = style.lowercase()
            if (lower == "title") return 1
            if (lower == "subtitle") return 2
            val match = Regex("^heading\\s*([1-9])$").find(lower) ?: return null
            return match.groupValues[1].toInt().coerceAtMost(4)
        }
    }
}

/** Joins neighbouring spans of the same style so the UI builds fewer pieces. */
internal fun mergeSpans(spans: List<Span>): List<Span> {
    val out = ArrayList<Span>()
    for (span in spans) {
        if (span.text.isEmpty()) continue
        val last = out.lastOrNull()
        if (last != null && last.bold == span.bold && last.italic == span.italic && last.code == span.code) {
            out[out.size - 1] = last.copy(text = last.text + span.text)
        } else {
            out += span
        }
    }
    return out
}
