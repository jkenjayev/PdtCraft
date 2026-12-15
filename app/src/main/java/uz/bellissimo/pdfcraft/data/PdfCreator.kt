package uz.bellissimo.pdfcraft.data

import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.FileKindResolver
import uz.bellissimo.pdfcraft.domain.KindResolution
import uz.bellissimo.pdfcraft.domain.MergeItem
import uz.bellissimo.pdfcraft.domain.PrintLayout
import uz.bellissimo.pdfcraft.engine.PdfEngine
import uz.bellissimo.pdfcraft.engine.PdfException
import uz.bellissimo.pdfcraft.formats.DamagedFileException
import uz.bellissimo.pdfcraft.formats.ReflowParser
import uz.bellissimo.pdfcraft.formats.TooLargeException
import uz.bellissimo.pdfcraft.formats.WorkbookParser
import java.io.IOException

/** A file Create PDF could not use, by name. */
class SourceFailedException(val fileName: String, cause: Throwable? = null) : Exception(fileName, cause)

/**
 * Create PDF: turns each chosen file into PDF pages (PDFs as they are, pictures one per page,
 * documents laid out as text) and joins them in order.
 */
class PdfCreator(
    private val source: DocumentSource,
    private val engine: PdfEngine,
    private val printer: PdfPrinter,
    private val reflowParsers: Map<FileKind, ReflowParser>,
    private val workbookParsers: Map<FileKind, WorkbookParser>,
    private val maxBytes: Long = DocumentLoader.MAX_FILE_BYTES,
) {
    /** A picked file and whether Create PDF can use it. */
    class Candidate(val item: MergeItem, val accepted: Boolean, val picture: Boolean)

    fun candidate(uri: String): Candidate {
        val description = source.describe(uri)
        return Candidate(MergeItem(uri, description.name), accepts(description.name, description.mimeType), isPicture(description.name, description.mimeType))
    }

    /** Whether [name] / [mimeType] is something Create PDF accepts. */
    fun accepts(name: String, mimeType: String?): Boolean = isPicture(name, mimeType) || FileKindResolver.resolve(name, mimeType) is KindResolution.Supported

    /**
     * The joined PDF. [onProgress] is told the 1-based position and name of each file as its turn comes.
     * @throws SourceFailedException naming the first file that cannot be read or converted.
     */
    @Throws(SourceFailedException::class)
    fun create(items: List<MergeItem>, onProgress: (Int, String) -> Unit = { _, _ -> }): ByteArray {
        require(items.isNotEmpty()) { "nothing to create a PDF from" }
        val merger = engine.merger()
        items.forEachIndexed { index, item ->
            onProgress(index + 1, item.name)
            try {
                merger.add(item.name, toPdf(item.uri))
            } catch (e: IOException) {
                throw SourceFailedException(item.name, e)
            } catch (e: PdfException) {
                throw SourceFailedException(item.name, e)
            } catch (e: DamagedFileException) {
                throw SourceFailedException(item.name, e)
            } catch (e: TooLargeException) {
                throw SourceFailedException(item.name, e)
            } catch (e: OutOfMemoryError) {
                throw SourceFailedException(item.name, e)
            }
        }
        return try {
            merger.finish()
        } catch (e: PdfException) {
            throw SourceFailedException(items.last().name, e)
        }
    }

    /** The file at [uri] as PDF bytes. */
    @Throws(IOException::class)
    fun toPdf(uri: String): ByteArray {
        val description = source.describe(uri)
        val bytes = source.read(uri, maxBytes)
        if (isPicture(description.name, description.mimeType)) return printer.picture(bytes)
        val kind = (FileKindResolver.resolve(description.name, description.mimeType) as? KindResolution.Supported)?.kind
            ?: throw IOException("not a file type that can become a PDF")
        return when {
            kind == FileKind.PDF -> bytes
            kind in reflowParsers -> printer.print(PrintLayout.of(reflowParsers.getValue(kind).parse(bytes)))
            kind in workbookParsers -> printer.print(PrintLayout.of(workbookParsers.getValue(kind).parse(bytes)))
            else -> throw IOException("not a file type that can become a PDF")
        }
    }

    companion object {
        private val pictureExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")

        fun isPicture(name: String, mimeType: String?): Boolean =
            mimeType?.lowercase()?.startsWith("image/") == true || name.substringAfterLast('.', "").lowercase() in pictureExtensions
    }
}
