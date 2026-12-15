package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.PdfCreator
import uz.bellissimo.pdfcraft.data.PdfPrinter
import uz.bellissimo.pdfcraft.data.SourceFailedException
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.MergeItem
import uz.bellissimo.pdfcraft.domain.PrintLayout
import uz.bellissimo.pdfcraft.domain.PrintRun
import uz.bellissimo.pdfcraft.domain.PrintStyle
import uz.bellissimo.pdfcraft.formats.Block
import uz.bellissimo.pdfcraft.formats.CsvParser
import uz.bellissimo.pdfcraft.formats.MarkdownParser
import uz.bellissimo.pdfcraft.formats.PlainTextParser
import uz.bellissimo.pdfcraft.formats.ReflowDocument
import uz.bellissimo.pdfcraft.formats.Sheet
import uz.bellissimo.pdfcraft.formats.Span
import uz.bellissimo.pdfcraft.formats.Workbook
import java.io.IOException

class CreatePdfTest {
    private class FakePrinter : PdfPrinter {
        val printed = ArrayList<List<PrintRun>>()
        var pictures = 0
        override fun print(runs: List<PrintRun>): ByteArray {
            printed += runs
            return "D".toByteArray()
        }
        override fun picture(bytes: ByteArray): ByteArray {
            if (bytes.isEmpty()) throw IOException("not a picture")
            pictures++
            return "I".toByteArray()
        }
    }

    private val files = mapOf(
        "u:pdf" to FakeFile("a.pdf", "application/pdf", "%PDF".toByteArray()),
        "u:md" to FakeFile("notes.md", "text/plain", "# Title\n\ntext".toByteArray()),
        "u:csv" to FakeFile("t.csv", "text/csv", "a,b\n1,2".toByteArray()),
        "u:png" to FakeFile("photo", "image/png", byteArrayOf(1)),
        "u:jpg" to FakeFile("scan.JPG", null, byteArrayOf(1)),
        "u:bad" to FakeFile("x.pdf", "application/pdf", "X".toByteArray()),
        "u:gone" to FakeFile("gone.pdf", "application/pdf", null),
        "u:zip" to FakeFile("a.zip", "application/zip", byteArrayOf(1)),
        "u:nopic" to FakeFile("empty.png", "image/png", ByteArray(0)),
    )
    private val engine = FakeEngine()
    private val printer = FakePrinter()
    private val creator = PdfCreator(
        FakeSource(files), engine, printer,
        reflowParsers = mapOf(FileKind.MD to MarkdownParser(), FileKind.TXT to PlainTextParser()),
        workbookParsers = mapOf(FileKind.CSV to CsvParser()),
    )

    private fun item(uri: String) = MergeItem(uri, files.getValue(uri).name)

    @Test
    fun `files are converted and joined in order with progress`() {
        val seen = ArrayList<String>()
        creator.create(listOf(item("u:md"), item("u:pdf"), item("u:png"), item("u:csv"), item("u:jpg"))) { n, name -> seen += "$n $name" }
        assertEquals(listOf("notes.md", "a.pdf", "photo", "t.csv", "scan.JPG"), engine.merged)
        assertEquals(listOf("1 notes.md", "2 a.pdf", "3 photo", "4 t.csv", "5 scan.JPG"), seen)
        assertEquals(2, printer.printed.size)
        assertEquals(2, printer.pictures)
    }

    @Test
    fun `a file that cannot be used stops the job and is named`() {
        for (uri in listOf("u:bad", "u:gone", "u:zip", "u:nopic")) {
            val failure = assertThrows(SourceFailedException::class.java) { creator.create(listOf(item("u:pdf"), item(uri))) }
            assertEquals(files.getValue(uri).name, failure.fileName)
        }
    }

    @Test
    fun `an empty list is refused`() {
        assertThrows(IllegalArgumentException::class.java) { creator.create(emptyList()) }
    }

    @Test
    fun `only readable kinds and pictures are accepted`() {
        assertTrue(creator.accepts("a.pdf", null))
        assertTrue(creator.accepts("a.docx", null))
        assertTrue(creator.accepts("photo", "image/webp"))
        assertTrue(creator.accepts("p.HEIC", null))
        assertFalse(creator.accepts("a.zip", "application/zip"))
        assertFalse(creator.accepts("old.doc", null))
    }

    @Test
    fun `a document prints its blocks in order with matching styles`() {
        val picture = byteArrayOf(9)
        val runs = PrintLayout.of(
            ReflowDocument(
                listOf(
                    Block.Heading(1, listOf(Span("Top"))), Block.Heading(2, listOf(Span("Two"))), Block.Heading(5, listOf(Span("Deep"))),
                    Block.Paragraph(listOf(Span("plain "), Span("bold", bold = true))), Block.ListItem("•", listOf(Span("one"))),
                    Block.Quote(listOf(Span("said"))), Block.Code("x = 1"), Block.Table(listOf(listOf("A", "B"), listOf("1", "2"))),
                    Block.Image(picture), Block.MissingImage, Block.Divider, Block.Paragraph(listOf(Span("   "))),
                ),
            ),
        )
        val styles = runs.map { (it as? PrintRun.Text)?.style }
        assertEquals(
            listOf(PrintStyle.TITLE, PrintStyle.HEADING, PrintStyle.SUBHEADING, PrintStyle.BODY, PrintStyle.LIST, PrintStyle.QUOTE, PrintStyle.CODE, PrintStyle.CODE, PrintStyle.CODE, null, null),
            styles,
        )
        assertEquals("•  one", (runs[4] as PrintRun.Text).spans.joinToString("") { it.text })
        assertEquals("A  |  B", (runs[7] as PrintRun.Text).spans.single().text)
        assertTrue((runs[9] as PrintRun.Picture).bytes.contentEquals(picture))
        assertEquals(PrintRun.Rule, runs[10])
    }

    @Test
    fun `a workbook prints a heading per sheet then its rows and pictures`() {
        val long = "x".repeat(500)
        val runs = PrintLayout.of(Workbook(listOf(Sheet("First", listOf(listOf("a", "b\nc"), listOf("", ""), listOf(long)), images = listOf(byteArrayOf(1))), Sheet("", listOf(listOf("z"))))))
        val texts = runs.map { (it as? PrintRun.Text)?.spans?.single()?.text }
        assertEquals(listOf("First", "a  |  b c", "x".repeat(PrintLayout.MAX_CELL_CHARS), null, "z"), texts)
        assertEquals(PrintStyle.HEADING, (runs[0] as PrintRun.Text).style)
    }

    @Test
    fun `very long sheets are cut off`() {
        val rows = List(PrintLayout.MAX_ROWS + 50) { listOf("r$it") }
        assertEquals(PrintLayout.MAX_ROWS, PrintLayout.of(Workbook(listOf(Sheet("", rows)))).size)
    }
}
