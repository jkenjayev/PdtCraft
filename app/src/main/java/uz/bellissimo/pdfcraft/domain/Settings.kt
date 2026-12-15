package uz.bellissimo.pdfcraft.domain

/** Languages the app is translated into. [tag] is null for "follow the system". */
enum class AppLanguage(val tag: String?, val shortLabel: String, val nativeName: String?) {
    SYSTEM(null, "", null),
    ENGLISH("en", "EN", "English"),
    RUSSIAN("ru", "RU", "Русский"),
    UZBEK("uz", "UZ", "Oʻzbekcha");

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag != null && it.tag == tag?.substringBefore('-')?.lowercase() } ?: SYSTEM
    }
}

/** When document pages are drawn light-on-dark. */
enum class DarkPages {
    FOLLOW_PHONE, NEVER, ALWAYS;

    fun isDark(phoneIsDark: Boolean): Boolean = when (this) {
        FOLLOW_PHONE -> phoneIsDark
        NEVER -> false
        ALWAYS -> true
    }
}

/** The "Reading colors" choices. Display only; files are never changed. */
enum class ReadingColors { ORIGINAL, NIGHT, YELLOW_ON_BLACK, GREEN_ON_BLACK, CUSTOM }

/** How pages are actually drawn, after the settings are combined. */
sealed interface PageColors {
    data object Original : PageColors
    data object Night : PageColors
    data object YellowOnBlack : PageColors
    data object GreenOnBlack : PageColors

    /** Colours as 0xRRGGBB. */
    data class Custom(val text: Int, val page: Int) : PageColors

    /** Whether the page background is dark, so the reader chrome around it should be too. */
    val isDark: Boolean
        get() = when (this) {
            Original -> false
            Night, YellowOnBlack, GreenOnBlack -> true
            is Custom -> luminance(page) < 0.5
        }

    companion object {
        fun luminance(rgb: Int): Double {
            val r = (rgb shr 16 and 0xFF) / 255.0
            val g = (rgb shr 8 and 0xFF) / 255.0
            val b = (rgb and 0xFF) / 255.0
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
    }
}

/** How the home list is laid out. */
enum class LibraryView { LIST, ICONS }

data class Settings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val keepScreenOn: Boolean = false,
    val darkPages: DarkPages = DarkPages.FOLLOW_PHONE,
    /** Multiplier for the text of reflowed documents (Word, PowerPoint, text, Markdown, tables). */
    val textScale: Float = 1f,
    val readingColors: ReadingColors = ReadingColors.ORIGINAL,
    /** Custom reading colours as 0xRRGGBB. */
    val customText: Int = 0xFFFFFF,
    val customPage: Int = 0x1B1C22,
    /** 0–[MAX_SHADE] percent of black laid over the reader. */
    val dimPercent: Int = 0,
    /** 0–[MAX_SHADE] percent of a warm tint laid over the reader. */
    val warmPercent: Int = 0,
    val libraryView: LibraryView = LibraryView.LIST,
) {
    /**
     * The colours pages are drawn with. An explicit reading-colours choice wins; with "Original
     * colors" the Dark pages setting decides between the document's colours and night colours.
     */
    fun pageColors(phoneIsDark: Boolean): PageColors = when (readingColors) {
        ReadingColors.NIGHT -> PageColors.Night
        ReadingColors.YELLOW_ON_BLACK -> PageColors.YellowOnBlack
        ReadingColors.GREEN_ON_BLACK -> PageColors.GreenOnBlack
        ReadingColors.CUSTOM -> PageColors.Custom(customText and 0xFFFFFF, customPage and 0xFFFFFF)
        ReadingColors.ORIGINAL -> if (darkPages.isDark(phoneIsDark)) PageColors.Night else PageColors.Original
    }

    companion object {
        const val MIN_TEXT_SCALE = 0.8f
        const val MAX_TEXT_SCALE = 2.2f
        const val MAX_SHADE = 80

        fun clampShade(percent: Int): Int = percent.coerceIn(0, MAX_SHADE)

        fun clampTextScale(value: Float): Float = if (value.isNaN()) 1f else value.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
    }
}
