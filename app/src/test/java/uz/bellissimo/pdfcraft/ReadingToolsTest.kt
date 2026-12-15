package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.Bookmarks
import uz.bellissimo.pdfcraft.data.BookmarksCodec
import uz.bellissimo.pdfcraft.domain.DarkPages
import uz.bellissimo.pdfcraft.domain.PageColors
import uz.bellissimo.pdfcraft.domain.ReadingColors
import uz.bellissimo.pdfcraft.domain.SearchHit
import uz.bellissimo.pdfcraft.domain.SearchResults
import uz.bellissimo.pdfcraft.domain.Settings

class SearchResultsTest {
    @Test
    fun `first hit on or after the start page becomes current`() {
        val results = SearchResults(searching = true).withPage(1, 2, startPage = 3).withPage(4, 1, startPage = 3).withPage(9, 1, startPage = 3)
        assertEquals(4, results.hits.size)
        assertEquals(SearchHit(4, 0), results.currentHit)
    }

    @Test
    fun `hits only before the start page fall back to the first one when finished`() {
        val running = SearchResults(searching = true).withPage(0, 2, startPage = 5)
        assertNull(running.currentHit)
        val done = running.finished()
        assertFalse(done.searching)
        assertEquals(SearchHit(0, 0), done.currentHit)
    }

    @Test
    fun `next and previous wrap around`() {
        val results = SearchResults().withPage(0, 3, startPage = 0)
        assertEquals(0, results.current)
        assertEquals(2, results.previous().current)
        assertEquals(0, results.next().next().next().current)
    }

    @Test
    fun `stepping with no hits changes nothing`() {
        val empty = SearchResults().finished()
        assertEquals(empty, empty.next())
        assertEquals(empty, empty.previous())
        assertNull(empty.currentHit)
    }

    @Test
    fun `hits are capped and later pages are ignored`() {
        val full = SearchResults().withPage(0, SearchResults.MAX_HITS + 5, startPage = 0)
        assertEquals(SearchResults.MAX_HITS, full.hits.size)
        assertTrue(full.capped)
        assertEquals(full, full.withPage(1, 3, startPage = 0))
    }

    @Test
    fun `a page without hits adds nothing`() {
        val results = SearchResults().withPage(2, 0, startPage = 0)
        assertTrue(results.hits.isEmpty())
        assertFalse(results.capped)
    }
}

class BookmarksTest {
    @Test
    fun `toggle adds then removes and drops empty files`() {
        val one = Bookmarks.toggled(emptyMap(), "a", 4)
        assertEquals(setOf(4), one["a"])
        val two = Bookmarks.toggled(one, "a", 9)
        assertEquals(setOf(4, 9), two["a"])
        assertEquals(emptyMap<String, Set<Int>>(), Bookmarks.toggled(one, "a", 4))
    }

    @Test
    fun `negative pages are refused`() {
        assertEquals(emptyMap<String, Set<Int>>(), Bookmarks.toggled(emptyMap(), "a", -1))
    }

    @Test
    fun `codec round trips and survives rubbish`() {
        val all = mapOf("content://x/1" to setOf(0, 12), "content://x/2" to setOf(3))
        assertEquals(all, BookmarksCodec.decode(BookmarksCodec.encode(all)))
        assertEquals(emptyMap<String, Set<Int>>(), BookmarksCodec.decode("not json"))
        assertEquals(emptyMap<String, Set<Int>>(), BookmarksCodec.decode(null))
        assertEquals(mapOf("a" to setOf(2)), BookmarksCodec.decode("""{"a":[2,-7,"x"],"b":5,"c":[]}"""))
    }
}

class PageColorsTest {
    @Test
    fun `original colours follow the dark pages setting`() {
        assertEquals(PageColors.Original, Settings(darkPages = DarkPages.NEVER).pageColors(phoneIsDark = true))
        assertEquals(PageColors.Night, Settings(darkPages = DarkPages.ALWAYS).pageColors(phoneIsDark = false))
        assertEquals(PageColors.Night, Settings(darkPages = DarkPages.FOLLOW_PHONE).pageColors(phoneIsDark = true))
        assertEquals(PageColors.Original, Settings(darkPages = DarkPages.FOLLOW_PHONE).pageColors(phoneIsDark = false))
    }

    @Test
    fun `an explicit reading colour wins over dark pages`() {
        val settings = Settings(darkPages = DarkPages.NEVER, readingColors = ReadingColors.YELLOW_ON_BLACK)
        assertEquals(PageColors.YellowOnBlack, settings.pageColors(phoneIsDark = false))
        assertEquals(PageColors.GreenOnBlack, settings.copy(readingColors = ReadingColors.GREEN_ON_BLACK).pageColors(false))
        assertEquals(PageColors.Night, settings.copy(readingColors = ReadingColors.NIGHT).pageColors(false))
    }

    @Test
    fun `custom colours keep only the rgb part and know when the page is dark`() {
        val custom = Settings(readingColors = ReadingColors.CUSTOM, customText = 0xFF102030.toInt(), customPage = 0xF4ECD8).pageColors(false)
        assertEquals(PageColors.Custom(0x102030, 0xF4ECD8), custom)
        assertFalse(custom.isDark)
        assertTrue(PageColors.Custom(0xFFFFFF, 0x1B1C22).isDark)
        assertTrue(PageColors.Night.isDark)
        assertFalse(PageColors.Original.isDark)
    }

    @Test
    fun `shade is clamped`() {
        assertEquals(0, Settings.clampShade(-5))
        assertEquals(Settings.MAX_SHADE, Settings.clampShade(500))
    }

    @Test fun `document search ignores case and counts table hits without marking them`() {
        val texts = listOf(
            listOf("First Bullet" to true),
            emptyList(),
            listOf("r0c0" to false, "bullet r0c1" to false),
            listOf("bullet and BULLET" to true),
        )
        val hits = uz.bellissimo.pdfcraft.domain.ReflowSearch.find(texts, "bullet")
        assertEquals(
            listOf(
                uz.bellissimo.pdfcraft.domain.TextHit(0, 6..11), uz.bellissimo.pdfcraft.domain.TextHit(2, null),
                uz.bellissimo.pdfcraft.domain.TextHit(3, 0..5), uz.bellissimo.pdfcraft.domain.TextHit(3, 11..16),
            ),
            hits,
        )
        assertEquals(1, uz.bellissimo.pdfcraft.domain.ReflowSearch.startAt(hits, 1))
        assertEquals(0, uz.bellissimo.pdfcraft.domain.ReflowSearch.startAt(hits, 9))
        assertEquals(-1, uz.bellissimo.pdfcraft.domain.ReflowSearch.startAt(emptyList(), 0))
    }

    @Test fun `document search of nothing finds nothing and stops at the limit`() {
        val search = uz.bellissimo.pdfcraft.domain.ReflowSearch
        assertEquals(emptyList<Any>(), search.find(listOf(listOf("abc" to true)), "  "))
        assertEquals(emptyList<Any>(), search.find(listOf(listOf("abc" to true)), "abcd"))
        assertEquals(listOf(uz.bellissimo.pdfcraft.domain.TextHit(0, 0..1)), search.find(listOf(listOf("aaa" to true)), "aa"))
        assertEquals(uz.bellissimo.pdfcraft.domain.SearchResults.MAX_HITS, search.find(listOf(listOf("a".repeat(5000) to true)), "a").size)
    }
}
