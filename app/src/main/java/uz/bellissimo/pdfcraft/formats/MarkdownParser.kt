package uz.bellissimo.pdfcraft.formats

/**
 * Reads Markdown into blocks: headings, paragraphs with bold/italic/code, lists, quotes, fenced
 * code, pipe tables and rules. Pictures are links to other files, which the app cannot follow
 * from a single opened document, so they become [Block.MissingImage].
 */
class MarkdownParser : ReflowParser {

    override fun parse(bytes: ByteArray): ReflowDocument {
        val lines = TextDecoder.decode(bytes).split('\n')
        val blocks = ArrayList<Block>()
        val paragraph = ArrayList<String>()
        fun flush() {
            if (paragraph.isNotEmpty()) blocks += Block.Paragraph(inline(paragraph.joinToString(" ")))
            paragraph.clear()
        }
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                    flush()
                    val fence = trimmed.take(3)
                    val code = ArrayList<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith(fence)) code += lines[i++]
                    blocks += Block.Code(code.joinToString("\n"))
                }
                trimmed.isEmpty() -> flush()
                HEADING.matches(trimmed) -> {
                    flush()
                    val (hashes, text) = HEADING.find(trimmed)!!.destructured
                    blocks += Block.Heading(hashes.length.coerceAtMost(4), inline(text.trimEnd('#').trim()))
                }
                RULE.matches(trimmed) -> { flush(); blocks += Block.Divider }
                IMAGE.matches(trimmed) -> { flush(); blocks += Block.MissingImage }
                trimmed.startsWith(">") -> { flush(); blocks += Block.Quote(inline(trimmed.trimStart('>').trim())) }
                BULLET.matches(trimmed) -> { flush(); blocks += Block.ListItem("•", inline(BULLET.find(trimmed)!!.groupValues[1])) }
                NUMBERED.matches(trimmed) -> {
                    flush()
                    val (number, text) = NUMBERED.find(trimmed)!!.destructured
                    blocks += Block.ListItem("$number.", inline(text))
                }
                trimmed.startsWith("|") && i + 1 < lines.size && TABLE_RULE.matches(lines[i + 1].trim()) -> {
                    flush()
                    val rows = ArrayList<List<String>>()
                    rows += cells(trimmed)
                    i += 2
                    while (i < lines.size && lines[i].trim().startsWith("|")) rows += cells(lines[i++].trim())
                    blocks += Block.Table(rows)
                    continue
                }
                else -> paragraph += trimmed
            }
            i++
        }
        flush()
        return ReflowDocument(blocks)
    }

    private fun cells(row: String): List<String> = row.trim('|').split('|').map { inline(it.trim()).text() }

    companion object {
        private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
        private val RULE = Regex("^(-{3,}|\\*{3,}|_{3,})$")
        private val IMAGE = Regex("^!\\[[^]]*]\\([^)]*\\)$")
        private val BULLET = Regex("^[-*+]\\s+(.*)$")
        private val NUMBERED = Regex("^(\\d{1,9})[.)]\\s+(.*)$")
        private val TABLE_RULE = Regex("^\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?$")
        private val LINK = Regex("!?\\[([^]]*)]\\([^)]*\\)")

        /** Inline styles: `**bold**`, `__bold__`, `*italic*`, `_italic_`, `` `code` ``; links keep their text. */
        fun inline(source: String): List<Span> {
            val text = LINK.replace(source) { if (it.value.startsWith("!")) "" else it.groupValues[1] }
            val spans = ArrayList<Span>()
            val plain = StringBuilder()
            var bold = false
            var italic = false
            fun flush() {
                if (plain.isNotEmpty()) spans += Span(plain.toString(), bold, italic)
                plain.setLength(0)
            }
            var i = 0
            while (i < text.length) {
                val ch = text[i]
                when {
                    ch == '\\' && i + 1 < text.length -> { plain.append(text[i + 1]); i++ }
                    ch == '`' -> {
                        val end = text.indexOf('`', i + 1)
                        if (end < 0) plain.append(ch) else {
                            flush()
                            spans += Span(text.substring(i + 1, end), code = true)
                            i = end
                        }
                    }
                    (ch == '*' || ch == '_') && text.getOrNull(i + 1) == ch && (bold || text.indexOf("$ch$ch", i + 2) > 0) -> {
                        flush(); bold = !bold; i++
                    }
                    ch == '*' && (italic || text.indexOf('*', i + 1) > 0) -> { flush(); italic = !italic }
                    ch == '_' && wordEdge(text, i) && (italic || text.indexOf('_', i + 1) > 0) -> { flush(); italic = !italic }
                    else -> plain.append(ch)
                }
                i++
            }
            flush()
            return mergeSpans(spans)
        }

        /** `_` only styles at a word edge, so that `snake_case_names` stay as written. */
        private fun wordEdge(text: String, i: Int): Boolean {
            val before = text.getOrNull(i - 1)
            val after = text.getOrNull(i + 1)
            return before == null || after == null || !before.isLetterOrDigit() || !after.isLetterOrDigit()
        }
    }
}
