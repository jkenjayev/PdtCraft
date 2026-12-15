package uz.bellissimo.pdfcraft.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object PdfCraftColors {
    val Primary = Color(0xFF0B63E5)
    val PrimarySoft = Color(0xFFDCE8FB)
    val Background = Color(0xFFF3F5FA)
    val Ink = Color(0xFF1B1C22)
    val InkSoft = Color(0xFF4A4D57)
    val Track = Color(0xFFDEDFE4)
    val Star = Color(0xFFF5A623)
    val NightPage = Color(0xFF000000)
    val NightInk = Color(0xFFF2F2F2)
    val Warm = Color(0xFFFF9A3C)
    val MatchCurrent = Color(0xFFFF9800)
    val Match = Color(0xFFFFEB3B)
    val Pill = Color(0xE6303134)
}

private val Scheme = lightColorScheme(
    primary = PdfCraftColors.Primary,
    onPrimary = Color.White,
    primaryContainer = PdfCraftColors.PrimarySoft,
    onPrimaryContainer = PdfCraftColors.Primary,
    secondaryContainer = PdfCraftColors.PrimarySoft,
    onSecondaryContainer = PdfCraftColors.Ink,
    background = PdfCraftColors.Background,
    onBackground = PdfCraftColors.Ink,
    surface = Color.White,
    onSurface = PdfCraftColors.Ink,
    surfaceVariant = Color(0xFFE9ECF3),
    onSurfaceVariant = PdfCraftColors.InkSoft,
    surfaceContainerLow = Color.White,
    outline = Color(0xFFC3C8D4),
)

@Composable
fun PdfCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
