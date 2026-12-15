package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.DarkPages
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.FileKindResolver
import uz.bellissimo.pdfcraft.domain.FileSize
import uz.bellissimo.pdfcraft.domain.KindResolution
import uz.bellissimo.pdfcraft.domain.ReadingProgress
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.RecentFiles
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.formats.columnLabel

class DomainTest {
    private fun file(uri: String, position: Int = 0, length: Int = 10, starred: Boolean = false) =
        RecentFile(uri, "$uri.pdf", FileKind.PDF, length, position, starred = starred)

    @Test fun `extension decides the kind even when the mime type is generic`() {
        assertEquals(KindResolution.Supported(FileKind.MD), FileKindResolver.resolve("notes.MD", "text/plain"))
        assertEquals(KindResolution.Supported(FileKind.CSV), FileKindResolver.resolve("a.b.csv", "application/octet-stream"))
        assertEquals(KindResolution.Supported(FileKind.DOCX), FileKindResolver.resolve("letter.docx", null))
    }

    @Test fun `mime type decides when the name has no known extension`() {
        assertEquals(KindResolution.Supported(FileKind.PDF), FileKindResolver.resolve("download", "application/pdf; charset=binary"))
        assertEquals(KindResolution.Supported(FileKind.XLSX), FileKindResolver.resolve(null, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
    }

    @Test fun `old office files are recognised as legacy`() {
        assertEquals(KindResolution.Legacy, FileKindResolver.resolve("old.doc", null))
        assertEquals(KindResolution.Legacy, FileKindResolver.resolve("x", "application/vnd.ms-excel"))
    }

    @Test fun `unknown files are unsupported`() {
        assertEquals(KindResolution.Unsupported, FileKindResolver.resolve("movie.mp4", "video/mp4"))
        assertEquals(KindResolution.Unsupported, FileKindResolver.resolve(null, null))
    }

    @Test fun `percent read counts the position being looked at`() {
        assertEquals(0, ReadingProgress.percent(0, 514))
        assertEquals(100, ReadingProgress.percent(513, 514))
        assertEquals(54, ReadingProgress.percent(5, 11))
        assertEquals(100, ReadingProgress.percent(0, 1))
        assertEquals(50, ReadingProgress.percent(0, 2))
        assertEquals(0, ReadingProgress.percent(3, 0))
        assertEquals(100, ReadingProgress.percent(99, 10))
        assertEquals(10, ReadingProgress.percent(-4, 10))
    }

    @Test fun `opening a file puts it first and keeps one entry per file`() {
        val list = RecentFiles.opened(listOf(file("a"), file("b")), file("b"))
        assertEquals(listOf("b", "a"), list.map { it.uri })
    }

    @Test fun `reopening keeps the star and the reading position`() {
        val list = RecentFiles.opened(listOf(file("a", position = 7, starred = true)), file("a"))
        assertTrue(list.single().starred)
        assertEquals(7, list.single().position)
    }

    @Test fun `a kept position never points past a file that became shorter`() {
        val list = RecentFiles.opened(listOf(file("a", position = 9)), file("a", length = 3))
        assertEquals(2, list.single().position)
    }

    @Test fun `the recent list is capped`() {
        var list = emptyList<RecentFile>()
        repeat(RecentFiles.MAX_ENTRIES + 5) { list = RecentFiles.opened(list, file("f$it")) }
        assertEquals(RecentFiles.MAX_ENTRIES, list.size)
        assertEquals("f${RecentFiles.MAX_ENTRIES + 4}", list.first().uri)
    }

    @Test fun `remove star position and filter`() {
        val list = listOf(file("a"), file("b"))
        assertEquals(listOf("b"), RecentFiles.removed(list, "a").map { it.uri })
        val starred = RecentFiles.withStar(list, "b", true)
        assertEquals(listOf("b"), RecentFiles.visible(starred, starredOnly = true).map { it.uri })
        assertEquals(2, RecentFiles.visible(starred, starredOnly = false).size)
        assertEquals(4, RecentFiles.withPosition(list, "a", 4, 10).first().position)
        assertEquals(0, RecentFiles.withPosition(list, "a", -1, 10).first().position)
    }

    @Test fun `dark pages follow the setting`() {
        assertTrue(DarkPages.ALWAYS.isDark(phoneIsDark = false))
        assertFalse(DarkPages.NEVER.isDark(phoneIsDark = true))
        assertTrue(DarkPages.FOLLOW_PHONE.isDark(phoneIsDark = true))
        assertFalse(DarkPages.FOLLOW_PHONE.isDark(phoneIsDark = false))
    }

    @Test fun `language tags map to languages and unknown ones to system`() {
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.fromTag("ru-RU"))
        assertEquals(AppLanguage.UZBEK, AppLanguage.fromTag("UZ"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("fr"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
    }

    @Test fun `text scale is clamped`() {
        assertEquals(Settings.MAX_TEXT_SCALE, Settings.clampTextScale(9f))
        assertEquals(Settings.MIN_TEXT_SCALE, Settings.clampTextScale(0f))
        assertEquals(1f, Settings.clampTextScale(Float.NaN))
    }

    @Test fun `file sizes pick their unit`() {
        assertEquals(FileSize.Bytes(114), FileSize.of(114))
        assertEquals(FileSize.Kilobytes(2.0), FileSize.of(2048))
        assertEquals(FileSize.Megabytes(3.0), FileSize.of(3L * 1024 * 1024))
        assertEquals(FileSize.Bytes(0), FileSize.of(-5))
    }

    @Test fun `column labels follow spreadsheet lettering`() {
        assertEquals(listOf("A", "Z", "AA", "AZ", "BA", "ZZ", "AAA"), listOf(0, 25, 26, 51, 52, 701, 702).map(::columnLabel))
    }
}
