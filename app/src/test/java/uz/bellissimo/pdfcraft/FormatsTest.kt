package uz.bellissimo.pdfcraft

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.formats.Block
import uz.bellissimo.pdfcraft.formats.CsvParser
import uz.bellissimo.pdfcraft.formats.DamagedFileException
import uz.bellissimo.pdfcraft.formats.DocxParser
import uz.bellissimo.pdfcraft.formats.MarkdownParser
import uz.bellissimo.pdfcraft.formats.OoxmlPackage
import uz.bellissimo.pdfcraft.formats.PlainTextParser
import uz.bellissimo.pdfcraft.formats.PptxParser
import uz.bellissimo.pdfcraft.formats.Span
import uz.bellissimo.pdfcraft.formats.TextDecoder
import uz.bellissimo.pdfcraft.formats.XlsxParser
import uz.bellissimo.pdfcraft.formats.text
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Builds an in-memory zip from path → content. */
fun zipOf(vararg parts: Pair<String, Any>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        for ((path, content) in parts) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(if (content is ByteArray) content else content.toString().toByteArray())
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

private const val W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
private const val RELS = "xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\""
private val PICTURE = byteArrayOf(1, 2, 3, 4)

class FormatsTest {

    // ---- Word ----

    private fun docx(body: String, rels: String = "") = zipOf(
        "word/document.xml" to "<w:document $W><w:body>$body</w:body></w:document>",
        "word/_rels/document.xml.rels" to "<Relationships $RELS>$rels</Relationships>",
        "word/media/image1.png" to PICTURE,
    )

    @Test fun `docx headings paragraphs and run styles`() {
        val doc = DocxParser().parse(
            docx(
                "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>Title</w:t></w:r></w:p>" +
                    "<w:p><w:r><w:t xml:space=\"preserve\">Plain </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>bold</w:t></w:r>" +
                    "<w:r><w:rPr><w:i/><w:b w:val=\"0\"/></w:rPr><w:t>italic</w:t></w:r></w:p>" +
                    "<w:p></w:p>",
            ),
        )
        assertEquals(2, doc.blocks.size)
        assertEquals(Block.Heading(1, listOf(Span("Title"))), doc.blocks[0])
        assertEquals(Block.Paragraph(listOf(Span("Plain "), Span("bold", bold = true), Span("italic", italic = true))), doc.blocks[1])
    }

    @Test fun `docx pictures tables lists and breaks`() {
        val doc = DocxParser().parse(
            docx(
                "<w:p><w:r><w:t>before</w:t></w:r><w:r><w:drawing><a:blip r:embed=\"rId7\"/></w:drawing></w:r><w:r><w:t>after</w:t></w:r></w:p>" +
                    "<w:p><w:r><w:drawing><a:blip r:embed=\"missing\"/></w:drawing></w:r></w:p>" +
                    "<w:tbl><w:tr><w:tc><w:p><w:r><w:t>a</w:t></w:r></w:p><w:p><w:r><w:t>b</w:t></w:r></w:p></w:tc><w:tc><w:p/></w:tc></w:tr></w:tbl>" +
                    "<w:p><w:pPr><w:numPr><w:numId w:val=\"1\"/></w:numPr></w:pPr><w:r><w:t>item</w:t><w:br/><w:t>next</w:t><w:tab/><w:t>x</w:t></w:r></w:p>",
                rels = "<Relationship Id=\"rId7\" Target=\"media/image1.png\"/>",
            ),
        )
        assertEquals("before", (doc.blocks[0] as Block.Paragraph).spans.text())
        assertArrayEquals(PICTURE, (doc.blocks[1] as Block.Image).bytes)
        assertEquals("after", (doc.blocks[2] as Block.Paragraph).spans.text())
        assertEquals(Block.MissingImage, doc.blocks[3])
        assertEquals(Block.Table(listOf(listOf("a\nb", ""))), doc.blocks[4])
        assertEquals(Block.ListItem("•", listOf(Span("item\nnext\tx"))), doc.blocks[5])
        assertEquals(8, doc.wordCount)
    }

    @Test fun `a file that is not an office document is reported as damaged`() {
        assertThrows(DamagedFileException::class.java) { DocxParser().parse("plain text".toByteArray()) }
        assertThrows(DamagedFileException::class.java) { DocxParser().parse(zipOf("other.txt" to "x")) }
        assertThrows(DamagedFileException::class.java) { DocxParser().parse(zipOf("word/document.xml" to "<w:document")) }
    }

    @Test fun `xml that declares a doctype is refused`() {
        val evil = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><w:document $W><w:body><w:p><w:r><w:t>&x;</w:t></w:r></w:p></w:body></w:document>"
        assertThrows(DamagedFileException::class.java) { DocxParser().parse(zipOf("word/document.xml" to evil)) }
    }

    // ---- package ----

    @Test fun `relationship targets resolve against the part folder`() {
        assertEquals("ppt/media/a.png", OoxmlPackage.resolve("ppt/slides", "../media/a.png"))
        assertEquals("xl/worksheets/sheet1.xml", OoxmlPackage.resolve("xl", "worksheets/sheet1.xml"))
        assertEquals("xl/x.xml", OoxmlPackage.resolve("anything/deep", "/xl/x.xml"))
        assertEquals("a.png", OoxmlPackage.resolve("", "../../a.png"))
    }

    @Test fun `external relationships are ignored`() {
        val pkg = OoxmlPackage.open(
            zipOf(
                "word/document.xml" to "<x/>",
                "word/_rels/document.xml.rels" to "<Relationships $RELS><Relationship Id=\"a\" Target=\"http://example.com/x.png\" TargetMode=\"External\"/><Relationship Id=\"b\" Target=\"media/i.png\"/></Relationships>",
            ),
        )
        assertEquals(mapOf("b" to "word/media/i.png"), pkg.relationships("word/document.xml"))
    }

    // ---- PowerPoint ----

    @Test fun `pptx slides come in presentation order with titles text and pictures`() {
        val ns = "xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
        fun slide(shapes: String) = "<p:sld $ns><p:cSld><p:spTree>$shapes</p:spTree></p:cSld></p:sld>"
        fun shape(text: String, type: String? = null) =
            "<p:sp><p:nvSpPr><p:nvPr>${type?.let { "<p:ph type=\"$it\"/>" }.orEmpty()}</p:nvPr></p:nvSpPr><p:txBody>$text</p:txBody></p:sp>"
        val bytes = zipOf(
            "ppt/presentation.xml" to "<p:presentation $ns><p:sldIdLst><p:sldId id=\"256\" r:id=\"r2\"/><p:sldId id=\"257\" r:id=\"r1\"/></p:sldIdLst></p:presentation>",
            "ppt/_rels/presentation.xml.rels" to "<Relationships $RELS><Relationship Id=\"r1\" Target=\"slides/slide1.xml\"/><Relationship Id=\"r2\" Target=\"slides/slide2.xml\"/></Relationships>",
            "ppt/slides/slide1.xml" to slide(shape("<a:p><a:r><a:t>Second</a:t></a:r></a:p>", "title") + "<p:pic><p:blipFill><a:blip r:embed=\"i\"/></p:blipFill></p:pic>"),
            "ppt/slides/_rels/slide1.xml.rels" to "<Relationships $RELS><Relationship Id=\"i\" Target=\"../media/p.png\"/></Relationships>",
            "ppt/slides/slide2.xml" to slide(shape("<a:p><a:r><a:t>First</a:t></a:r></a:p>", "ctrTitle") + shape("<a:p><a:r><a:t>Point </a:t></a:r><a:r><a:t>one</a:t></a:r></a:p><a:p/>")),
            "ppt/media/p.png" to PICTURE,
        )
        val blocks = PptxParser().parse(bytes).blocks
        assertEquals(Block.Heading(3, listOf(Span("1 / 2"))), blocks[0])
        assertEquals(Block.Heading(2, listOf(Span("First"))), blocks[1])
        assertEquals(Block.Paragraph(listOf(Span("Point one"))), blocks[2])
        assertEquals(Block.Divider, blocks[3])
        assertEquals(Block.Heading(3, listOf(Span("2 / 2"))), blocks[4])
        assertEquals(Block.Heading(2, listOf(Span("Second"))), blocks[5])
        assertArrayEquals(PICTURE, (blocks[6] as Block.Image).bytes)
    }

    // ---- Excel ----

    private fun xlsx(sheetData: String, extra: Array<Pair<String, Any>> = emptyArray()) = zipOf(
        "xl/workbook.xml" to "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Sales\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
        "xl/_rels/workbook.xml.rels" to "<Relationships $RELS><Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/></Relationships>",
        "xl/sharedStrings.xml" to "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><si><t>Item</t></si><si><r><t>Ri</t></r><r><t>ch</t></r><rPh><t>skip</t></rPh></si></sst>",
        "xl/worksheets/sheet1.xml" to "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>$sheetData</sheetData></worksheet>",
        *extra,
    )

    @Test fun `xlsx cells land where their references say`() {
        val book = XlsxParser().parse(
            xlsx(
                "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"C1\" t=\"s\"><v>1</v></c></row>" +
                    "<row r=\"3\"><c r=\"B3\"><v>2.50</v></c><c r=\"C3\" t=\"b\"><v>1</v></c><c r=\"D3\" t=\"inlineStr\"><is><t>inline</t></is></c><c r=\"E3\" t=\"str\"><f>A1</f><v>calc</v></c></row>",
            ),
        )
        val sheet = book.sheets.single()
        assertEquals("Sales", sheet.name)
        assertEquals(listOf("Item", "", "Rich"), sheet.rows[0])
        assertEquals(emptyList<String>(), sheet.rows[1])
        assertEquals(listOf("", "2.5", "TRUE", "inline", "calc"), sheet.rows[2])
        assertEquals(5, sheet.columnCount)
        assertFalse(sheet.truncated)
    }

    @Test fun `xlsx stops at the row limit and says so`() {
        val rows = (1..XlsxParser.MAX_ROWS + 10).joinToString("") { "<row r=\"$it\"><c r=\"A$it\"><v>$it</v></c></row>" }
        val sheet = XlsxParser().parse(xlsx(rows)).sheets.single()
        assertEquals(XlsxParser.MAX_ROWS, sheet.rows.size)
        assertTrue(sheet.truncated)
    }

    @Test fun `xlsx pictures are found through the sheet drawing`() {
        val book = XlsxParser().parse(
            xlsx(
                "",
                arrayOf(
                    "xl/worksheets/_rels/sheet1.xml.rels" to "<Relationships $RELS><Relationship Id=\"d\" Target=\"../drawings/drawing1.xml\"/></Relationships>",
                    "xl/drawings/drawing1.xml" to "<xdr:wsDr xmlns:xdr=\"x\" xmlns:a=\"a\" xmlns:r=\"r\"><xdr:pic><a:blip r:embed=\"p\"/></xdr:pic></xdr:wsDr>",
                    "xl/drawings/_rels/drawing1.xml.rels" to "<Relationships $RELS><Relationship Id=\"p\" Target=\"../media/image1.png\"/></Relationships>",
                    "xl/media/image1.png" to PICTURE,
                ),
            ),
        )
        assertArrayEquals(PICTURE, book.sheets.single().images.single())
    }

    @Test fun `xlsx helpers`() {
        assertEquals(0, XlsxParser.columnIndex("A1"))
        assertEquals(27, XlsxParser.columnIndex("AB12"))
        assertEquals("3", XlsxParser.number("3.0"))
        assertEquals("0.3", XlsxParser.number("0.30000000000000004"))
        assertEquals("-12.75", XlsxParser.number("-12.75"))
        assertEquals("abc", XlsxParser.number("abc"))
        assertEquals("", XlsxParser.cellText("s", "99", listOf("only")))
        assertEquals("FALSE", XlsxParser.cellText("b", "0", emptyList()))
    }

    // ---- CSV, text, Markdown ----

    @Test fun `csv handles quotes separators and line breaks in cells`() {
        val rows = CsvParser().parse("name,qty\n\"quoted, comma\",1\n\"say \"\"hi\"\"\",2\n\"two\nlines\",3\n\n".toByteArray()).sheets.single().rows
        assertEquals(listOf(listOf("name", "qty"), listOf("quoted, comma", "1"), listOf("say \"hi\"", "2"), listOf("two\nlines", "3")), rows)
        assertEquals(listOf(listOf("a", "b")), CsvParser().parse("a;b".toByteArray()).sheets.single().rows)
        assertEquals('\t', CsvParser.detectSeparator("a\tb\tc"))
        assertEquals(',', CsvParser.detectSeparator("single"))
        assertTrue(CsvParser().parse(ByteArray(0)).sheets.single().rows.isEmpty())
    }

    @Test fun `text decoding strips marks and normalises line ends`() {
        assertEquals("a\nb", TextDecoder.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "a\r\nb".toByteArray()))
        assertEquals("hi", TextDecoder.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "hi".toByteArray(Charsets.UTF_16LE)))
        assertEquals("Привет", TextDecoder.decode("Привет".toByteArray()))
        assertEquals(listOf("one", "two"), PlainTextParser().parse("one\n\n  \ntwo\n".toByteArray()).blocks.map { (it as Block.Paragraph).spans.text() })
    }

    @Test fun `markdown blocks`() {
        val md = "# Title\n\nSome **bold**, *italic* and `code`.\nsame paragraph\n\n- one\n2. two\n\n> quote\n\n```\nlet x = 1\n```\n\n| A | B |\n|---|---|\n| 1 | 2 |\n\n![pic](p.png)\n\n---\n"
        val blocks = MarkdownParser().parse(md.toByteArray()).blocks
        assertEquals(Block.Heading(1, listOf(Span("Title"))), blocks[0])
        assertEquals(
            Block.Paragraph(listOf(Span("Some "), Span("bold", bold = true), Span(", "), Span("italic", italic = true), Span(" and "), Span("code", code = true), Span(". same paragraph"))),
            blocks[1],
        )
        assertEquals(Block.ListItem("•", listOf(Span("one"))), blocks[2])
        assertEquals(Block.ListItem("2.", listOf(Span("two"))), blocks[3])
        assertEquals(Block.Quote(listOf(Span("quote"))), blocks[4])
        assertEquals(Block.Code("let x = 1"), blocks[5])
        assertEquals(Block.Table(listOf(listOf("A", "B"), listOf("1", "2"))), blocks[6])
        assertEquals(Block.MissingImage, blocks[7])
        assertEquals(Block.Divider, blocks[8])
    }

    @Test fun `markdown inline edge cases`() {
        assertEquals(listOf(Span("snake_case_name")), MarkdownParser.inline("snake_case_name"))
        assertEquals(listOf(Span("2 * 3")), MarkdownParser.inline("2 * 3"))
        assertEquals(listOf(Span("see "), Span("the docs", bold = true)), MarkdownParser.inline("see **[the docs](https://example.com)**"))
        assertEquals(listOf(Span("a*b")), MarkdownParser.inline("a\\*b"))
        assertEquals(listOf(Span("tick ` alone")), MarkdownParser.inline("tick ` alone"))
    }
}
