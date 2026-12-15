package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.Zoom

class ZoomTest {
    @Test fun `double tap goes to 250 percent and back`() {
        assertEquals(2.5f, Zoom.toggled(1f), 0f)
        assertEquals(1f, Zoom.toggled(2.5f), 0f)
        assertEquals(1f, Zoom.toggled(1.3f), 0f)
        assertEquals(250, Zoom.percent(2.5f))
    }

    @Test fun `zoom stays within its limits`() {
        assertEquals(Zoom.MIN, Zoom.clamp(0.2f), 0f)
        assertEquals(Zoom.MAX, Zoom.clamp(40f), 0f)
        assertEquals(Zoom.MIN, Zoom.clamp(Float.NaN), 0f)
        assertFalse(Zoom.isZoomed(1f))
        assertTrue(Zoom.isZoomed(1.2f))
    }

    @Test fun `the page cannot slide past its edge`() {
        assertEquals(0f, Zoom.clampPan(300f, 1000f, 1f), 0f)
        assertEquals(750f, Zoom.clampPan(9000f, 1000f, 2.5f), 0f)
        assertEquals(-750f, Zoom.clampPan(-9000f, 1000f, 2.5f), 0f)
    }

    @Test fun `zooming keeps the touched point in place`() {
        // A tap in the centre needs no sideways shift; a tap left of centre shifts the page right.
        assertEquals(0f, Zoom.panAfter(500f, 1000f, 0f, 1f, 2.5f), 0.01f)
        assertEquals(450f, Zoom.panAfter(200f, 1000f, 0f, 1f, 2.5f), 0.01f)
        // Zooming back out always ends centred.
        assertEquals(0f, Zoom.panAfter(200f, 1000f, 450f, 2.5f, 1f), 0.01f)
        // The point 1000 px down the screen stays there: scroll forward on zooming in, back on zooming out.
        assertEquals(600f, Zoom.scrollFor(1000f, 1f, 2.5f), 0.01f)
        assertEquals(-600f, Zoom.scrollFor(1000f, 2.5f, 1f), 0.01f)
    }

    @Test fun `zoomed pages are drawn sharper`() {
        assertEquals(1, Zoom.renderScale(1f))
        assertEquals(2, Zoom.renderScale(2.5f))
    }
}
