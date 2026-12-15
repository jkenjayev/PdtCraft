package uz.bellissimo.pdfcraft.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import uz.bellissimo.pdfcraft.domain.AppTheme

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

    // Dark app screens (Mode: Dark); pages keep their own colours.
    val DarkBackground = Color(0xFF121317)
    val DarkSurface = Color(0xFF1C1D22)
    val DarkSurfaceVariant = Color(0xFF2A2C33)
    val DarkInk = Color(0xFFECEDF2)
    val DarkInkSoft = Color(0xFFB9BCC6)
}

/** A theme swatch (0xRRGGBB) as a colour. */
fun swatch(rgb: Int): Color = Color(0xFF000000 or rgb.toLong())

/**
 * The colour scheme of one theme. The theme's main colour drives buttons, links and selection;
 * the soft container is that colour washed over white (or over the dark surface).
 */
fun schemeFor(theme: AppTheme, dark: Boolean): ColorScheme {
    val main = swatch(theme.main)
    val second = swatch(theme.swatches[1])
    val third = swatch(theme.swatches[2])
    return if (!dark) {
        val soft = if (theme == AppTheme.CLASSIC) PdfCraftColors.PrimarySoft else lerp(Color.White, main, 0.16f)
        val onSoft = if (theme == AppTheme.CLASSIC) PdfCraftColors.Primary else lerp(main, Color.Black, 0.35f)
        lightColorScheme(
            primary = main, onPrimary = Color.White,
            primaryContainer = soft, onPrimaryContainer = onSoft,
            secondary = second, tertiary = third,
            secondaryContainer = soft, onSecondaryContainer = PdfCraftColors.Ink,
            background = PdfCraftColors.Background, onBackground = PdfCraftColors.Ink,
            surface = Color.White, onSurface = PdfCraftColors.Ink,
            surfaceVariant = Color(0xFFE9ECF3), onSurfaceVariant = PdfCraftColors.InkSoft,
            surfaceContainerLow = Color.White,
            outline = Color(0xFFC3C8D4), outlineVariant = Color(0xFFD5D8DE),
        )
    } else {
        val bright = lerp(main, Color.White, 0.28f)
        darkColorScheme(
            primary = bright, onPrimary = lerp(main, Color.Black, 0.7f),
            primaryContainer = lerp(PdfCraftColors.DarkSurface, main, 0.32f), onPrimaryContainer = lerp(main, Color.White, 0.7f),
            secondary = lerp(second, Color.White, 0.2f), tertiary = lerp(third, Color.White, 0.2f),
            secondaryContainer = lerp(PdfCraftColors.DarkSurface, main, 0.32f), onSecondaryContainer = PdfCraftColors.DarkInk,
            background = PdfCraftColors.DarkBackground, onBackground = PdfCraftColors.DarkInk,
            surface = PdfCraftColors.DarkSurface, onSurface = PdfCraftColors.DarkInk,
            surfaceVariant = PdfCraftColors.DarkSurfaceVariant, onSurfaceVariant = PdfCraftColors.DarkInkSoft,
            surfaceContainerLow = PdfCraftColors.DarkSurface,
            outline = Color(0xFF4A4D57), outlineVariant = Color(0xFF383A42),
        )
    }
}

@Composable
fun PdfCraftTheme(theme: AppTheme = AppTheme.CLASSIC, dark: Boolean = false, content: @Composable () -> Unit) {
    val scheme = remember(theme, dark) { schemeFor(theme, dark) }
    MaterialTheme(colorScheme = scheme) {
        // Text drawn outside a Surface (home header, empty list) follows the mode too.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
    }
}
