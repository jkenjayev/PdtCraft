package uz.bellissimo.pdfcraft.formats

/** Turns file bytes into a reflowable document. One implementation per file type. */
fun interface ReflowParser {
    fun parse(bytes: ByteArray): ReflowDocument
}

/** Turns file bytes into worksheets. One implementation per file type. */
fun interface WorkbookParser {
    fun parse(bytes: ByteArray): Workbook
}

/** Decodes text files: UTF-8 (with or without a byte-order mark) and UTF-16 with a mark. */
object TextDecoder {
    fun decode(bytes: ByteArray): String {
        fun at(i: Int) = bytes.getOrNull(i)?.toInt()?.and(0xFF)
        return when {
            at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            at(0) == 0xFF && at(1) == 0xFE -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            at(0) == 0xFE && at(1) == 0xFF -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }.replace("\r\n", "\n").replace('\r', '\n')
    }
}

/** Plain text: every line is a paragraph; blank lines only separate. */
class PlainTextParser : ReflowParser {
    override fun parse(bytes: ByteArray): ReflowDocument =
        ReflowDocument(TextDecoder.decode(bytes).split('\n').filter { it.isNotBlank() }.map { Block.Paragraph(listOf(Span(it.trimEnd()))) })
}
