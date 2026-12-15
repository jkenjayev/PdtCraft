package uz.bellissimo.pdfcraft.domain

import kotlin.math.roundToInt

/**
 * Page zoom arithmetic. The page column is scaled about the top centre of the viewport, so zooming
 * needs a sideways shift ([panFor], [panAfter]) and a scroll correction ([scrollFor]) to keep the
 * point under the finger where it is.
 */
object Zoom {
    const val MIN = 1f
    const val MAX = 5f

    /** What a double tap zooms to, and back from. */
    const val DOUBLE_TAP = 2.5f

    fun clamp(zoom: Float): Float = if (zoom.isNaN()) MIN else zoom.coerceIn(MIN, MAX)

    fun isZoomed(zoom: Float): Boolean = zoom > MIN + 0.01f

    /** Double tap: in when the page is at its normal size, back out otherwise. */
    fun toggled(zoom: Float): Float = if (isZoomed(zoom)) MIN else DOUBLE_TAP

    fun percent(zoom: Float): Int = (clamp(zoom) * 100).roundToInt()

    /** The furthest the column may be shifted sideways without showing past its edge. */
    fun maxPan(width: Float, zoom: Float): Float = (width * (clamp(zoom) - 1f) / 2f).coerceAtLeast(0f)

    fun clampPan(pan: Float, width: Float, zoom: Float): Float = maxPan(width, zoom).let { pan.coerceIn(-it, it) }

    /** The shift that keeps screen point [x] in place when going from [from] (shifted by [pan]) to [to]. */
    fun panAfter(x: Float, width: Float, pan: Float, from: Float, to: Float): Float {
        val centred = x - width / 2f
        return clampPan(centred - (centred - pan) * clamp(to) / clamp(from), width, to)
    }

    /** How far to scroll (in unscaled pixels) to keep screen point [y] in place when going from [from] to [to]. */
    fun scrollFor(y: Float, from: Float, to: Float): Float = y / clamp(from) - y / clamp(to)

    /** How many times sharper than the viewport a page is drawn at [zoom]. */
    fun renderScale(zoom: Float): Int = if (clamp(zoom) >= SHARPEN_FROM) 2 else 1

    private const val SHARPEN_FROM = 1.5f
}
