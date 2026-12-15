package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.DocumentContent
import uz.bellissimo.pdfcraft.data.DocumentLoader
import uz.bellissimo.pdfcraft.data.LoadResult
import uz.bellissimo.pdfcraft.data.OpenFailure
import uz.bellissimo.pdfcraft.data.RecentFilesCodec
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.formats.CsvParser
import uz.bellissimo.pdfcraft.formats.DocxParser
import uz.bellissimo.pdfcraft.formats.PlainTextParser

class LoaderAndStoreTest {
    private val files = mapOf(
        "pdf" to FakeFile("a.pdf", "application/pdf", "ok".toByteArray()),
        "locked" to FakeFile("locked.pdf", "application/pdf", "P".toByteArray()),
        "broken" to FakeFile("broken.pdf", null, "X".toByteArray()),
        "txt" to FakeFile("notes.txt", "text/plain", "one\ntwo".toByteArray()),
        "csv" to FakeFile("t.csv", "text/csv", "a,b\n1,2".toByteArray()),
        "doc" to FakeFile("old.doc", "application/msword", ByteArray(1)),
        "mp4" to FakeFile("clip.mp4", "video/mp4", ByteArray(1)),
        "gone" to FakeFile("gone.pdf", "application/pdf", null, reportedSize = 10),
            "refused" to FakeFile("1234", null, null, reachable = false),
            "nameless" to FakeFile("5678", null, null),
        "huge" to FakeFile("huge.pdf", "application/pdf", ByteArray(1), reportedSize = 1_000_000),
        "lying" to FakeFile("lying.txt", "text/plain", ByteArray(200), reportedSize = null),
        "baddocx" to FakeFile("bad.docx", null, "not a zip".toByteArray()),
        "md" to FakeFile("readme.md", "text/markdown", "# x".toByteArray()),
    )
    private val engine = FakeEngine()
    private val loader = DocumentLoader(
        FakeSource(files), engine,
        reflowParsers = mapOf(FileKind.TXT to PlainTextParser(), FileKind.DOCX to DocxParser()),
        workbookParsers = mapOf(FileKind.CSV to CsvParser()),
        maxBytes = 100,
    )

    private fun failure(uri: String, password: String? = null) = (loader.load(uri, password) as LoadResult.Failed).failure
    private fun opened(uri: String, password: String? = null) = (loader.load(uri, password) as LoadResult.Opened).document

    @Test fun `each kind gets its own content`() {
        val pdf = opened("pdf")
        assertEquals(FileKind.PDF, pdf.kind)
        assertEquals(12, pdf.content.length)
        assertEquals(2L, pdf.sizeBytes)
        assertEquals(2, (opened("txt").content as DocumentContent.Reflow).document.blocks.size)
        assertEquals(2, (opened("csv").content as DocumentContent.Sheets).workbook.sheets.single().rows.size)
    }

    @Test fun `failures are explained by kind`() {
        assertEquals(OpenFailure.Legacy("old.doc"), failure("doc"))
        assertEquals(OpenFailure.Unsupported("clip.mp4"), failure("mp4"))
        assertEquals(OpenFailure.NoAccess("gone.pdf"), failure("gone"))
        assertEquals(OpenFailure.NoAccess("1234"), failure("refused"))
        assertEquals(OpenFailure.NoAccess("5678"), failure("nameless"))
        assertEquals(OpenFailure.Damaged("broken.pdf"), failure("broken"))
        assertEquals(OpenFailure.Damaged("bad.docx"), failure("baddocx"))
        assertEquals(OpenFailure.Unsupported("readme.md"), failure("md"))
    }

    @Test fun `size limit holds whether or not the provider reports a size`() {
        assertEquals(OpenFailure.TooLarge("huge.pdf"), failure("huge"))
        assertEquals(OpenFailure.TooLarge("lying.txt"), failure("lying"))
    }

    @Test fun `passwords`() {
        assertEquals(OpenFailure.NeedsPassword("locked.pdf"), failure("locked"))
        assertEquals(OpenFailure.WrongPassword("locked.pdf"), failure("locked", "nope"))
        assertEquals(12, opened("locked", "secret").content.length)
    }

    @Test fun `recent list survives a round trip`() {
        val list = listOf(
            RecentFile("content://a", "A \"quoted\" name.pdf", FileKind.PDF, 514, 40, 1234L, starred = true),
            RecentFile("content://b", "Ўзбек.docx", FileKind.DOCX),
        )
        assertEquals(list, RecentFilesCodec.decode(RecentFilesCodec.encode(list)))
    }

    @Test fun `unreadable saved data is skipped instead of crashing`() {
        assertTrue(RecentFilesCodec.decode(null).isEmpty())
        assertTrue(RecentFilesCodec.decode("{not json").isEmpty())
        val mixed = "[{\"uri\":\"u\",\"name\":\"n\",\"kind\":\"PDF\",\"position\":-3},{\"uri\":\"v\",\"kind\":\"FLOPPY\"},{\"kind\":\"PDF\"},7]"
        val decoded = RecentFilesCodec.decode(mixed)
        assertEquals(listOf("u"), decoded.map { it.uri })
        assertEquals(0, decoded.single().position)
    }
}
