package uz.bellissimo.pdfcraft.domain

/** The document types PdfCraft can open. */
enum class FileKind(val badge: String, val extensions: Set<String>, val mimeTypes: Set<String>) {
    PDF("PDF", setOf("pdf"), setOf("application/pdf")),
    DOCX("DOCX", setOf("docx"), setOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")),
    XLSX("XLSX", setOf("xlsx"), setOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")),
    PPTX("PPTX", setOf("pptx"), setOf("application/vnd.openxmlformats-officedocument.presentationml.presentation")),
    TXT("TXT", setOf("txt", "text", "log"), setOf("text/plain")),
    MD("MD", setOf("md", "markdown"), setOf("text/markdown", "text/x-markdown")),
    CSV("CSV", setOf("csv"), setOf("text/csv", "text/comma-separated-values")),
}

/** What [FileKindResolver] decided about a file. */
sealed interface KindResolution {
    data class Supported(val kind: FileKind) : KindResolution

    /** Old binary Office formats (.doc, .xls, .ppt): recognised, but not readable. */
    data object Legacy : KindResolution

    data object Unsupported : KindResolution
}

/** Decides a file's type from its name and, when the name says nothing, its MIME type. */
object FileKindResolver {
    private val legacyExtensions = setOf("doc", "xls", "ppt")
    private val legacyMimeTypes = setOf("application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint")

    fun resolve(name: String?, mimeType: String?): KindResolution {
        val extension = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()

        // The extension wins: providers often report text/plain or octet-stream for .md and .csv.
        FileKind.entries.firstOrNull { extension in it.extensions }?.let { return KindResolution.Supported(it) }
        if (extension in legacyExtensions) return KindResolution.Legacy
        FileKind.entries.firstOrNull { mime in it.mimeTypes }?.let { return KindResolution.Supported(it) }
        if (mime in legacyMimeTypes) return KindResolution.Legacy
        return KindResolution.Unsupported
    }
}
