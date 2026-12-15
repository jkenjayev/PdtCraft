package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.DarkPages
import uz.bellissimo.pdfcraft.domain.PageColors
import uz.bellissimo.pdfcraft.domain.Settings

class AlwaysLightTest {
    @Test fun `pages stay white with black text even when the phone is dark`() {
        assertEquals(DarkPages.NEVER, Settings().darkPages)
        assertEquals(PageColors.Original, Settings().pageColors(phoneIsDark = true))
    }

    @Test fun `dark pages still come when the user turns them on`() {
        assertEquals(PageColors.Night, Settings(darkPages = DarkPages.ALWAYS).pageColors(phoneIsDark = false))
    }
}
