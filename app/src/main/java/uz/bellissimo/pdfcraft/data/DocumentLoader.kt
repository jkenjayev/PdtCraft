package uz.bellissimo.pdfcraft.data

import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.FileKindResolver
import uz.bellissimo.pdfcraft.domain.KindResolution
import uz.bellissimo.pdfcraft.engine.PdfEngine
import uz.bellissimo.pdfcraft.engine.PdfException
import uz.bellissimo.pdfcraft.engine.PdfSession
import uz.bellissimo.pdfcraft.formats.DamagedFileException
import uz.bellissimo.pdfcraft.formats.ReflowDocument
import uz.bellissimo.pdfcraft.formats.ReflowParser
import uz.bellissimo.pdfcraft.formats.TooLargeException
import uz.bellissimo.pdfcraft.formats.Workbook
import uz.bellissimo.pdfcraft.formats.WorkbookParser
import java.io.IOException

/** The content of an opened file, in the shape its reader needs. */
sealed interface DocumentContent {
    /** Reading positions: pages, blocks or rows. */
    val length: Int

    class Pdf(val session: PdfSession) : DocumentContent {
        override val length: Int get() = session.pageCount
    }

    class Reflow(val document: ReflowDocument) : DocumentContent {
        override val length: Int get() = document.blocks.size
    }

    class Sheets(val workbook: Workbook) : DocumentContent {
        override val length: Int get() = workbook.sheets.firstOrNull()?.rows?.size ?: 0
    }
}

class LoadedDocument(val uri: String, val name: String, val kind: FileKind, val sizeBytes: Long, val content: DocumentContent)

/** Why a file did not open, in terms the UI can explain. */
sealed interface OpenFailure {
    val name: String

    data class Legacy(override val name: String) : OpenFailure
    data class Unsupported(override val name: String) : OpenFailure
    data class TooLarge(override val name: String) : OpenFailure
    data class Damaged(override val name: String) : OpenFailure
    data class NoAccess(override val name: String) : OpenFailure
    data class OutOfMemory(override val name: String) : OpenFailure
    data class NeedsPassword(override val name: String) : OpenFailure
    data class WrongPassword(override val name: String) : OpenFailure
}

sealed interface LoadResult {
    class Opened(val document: LoadedDocument) : LoadResult
    class Failed(val failure: OpenFailure) : LoadResult
}

/**
 * Opens a document: finds out what it is, reads it, and hands it to the parser for its type.
 * New file types are added by registering a parser, not by changing this class.
 */
class DocumentLoader(
    private val source: DocumentSource,
    private val pdfEngine: PdfEngine,
    private val reflowParsers: Map<FileKind, ReflowParser>,
    private val workbookParsers: Map<FileKind, WorkbookParser>,
    private val maxBytes: Long = MAX_FILE_BYTES,
) {
    /** Whether a file the system could not even name a type for can be read at all. */
    private fun readable(uri: String): Boolean = try {
        source.read(uri, maxBytes)
        true
    } catch (_: IOException) {
        false
    } catch (_: TooLargeException) {
        true
    }

    fun load(uri: String, password: String? = null): LoadResult {
        val description = source.describe(uri)
        val name = description.name
        if (!description.reachable) return LoadResult.Failed(OpenFailure.NoAccess(name))
        val kind = when (val resolution = FileKindResolver.resolve(name, description.mimeType)) {
            is KindResolution.Supported -> resolution.kind
            KindResolution.Legacy -> return LoadResult.Failed(OpenFailure.Legacy(name))
            KindResolution.Unsupported -> return LoadResult.Failed(if (description.mimeType == null && !readable(uri)) OpenFailure.NoAccess(name) else OpenFailure.Unsupported(name))
        }
        if ((description.size ?: 0) > maxBytes) return LoadResult.Failed(OpenFailure.TooLarge(name))
        return try {
            val bytes = source.read(uri, maxBytes)
            val content = parse(kind, bytes, password) ?: return LoadResult.Failed(OpenFailure.Unsupported(name))
            LoadResult.Opened(LoadedDocument(uri, name, kind, bytes.size.toLong(), content))
        } catch (e: TooLargeException) {
            LoadResult.Failed(OpenFailure.TooLarge(name))
        } catch (e: DamagedFileException) {
            LoadResult.Failed(OpenFailure.Damaged(name))
        } catch (e: PdfException.NeedsPassword) {
            LoadResult.Failed(OpenFailure.NeedsPassword(name))
        } catch (e: PdfException.WrongPassword) {
            LoadResult.Failed(OpenFailure.WrongPassword(name))
        } catch (e: PdfException) {
            LoadResult.Failed(OpenFailure.Damaged(name))
        } catch (e: IOException) {
            LoadResult.Failed(OpenFailure.NoAccess(name))
        } catch (e: OutOfMemoryError) {
            LoadResult.Failed(OpenFailure.OutOfMemory(name))
        }
    }

    private fun parse(kind: FileKind, bytes: ByteArray, password: String?): DocumentContent? = when {
        kind == FileKind.PDF -> DocumentContent.Pdf(pdfEngine.open(bytes, password))
        kind in reflowParsers -> DocumentContent.Reflow(reflowParsers.getValue(kind).parse(bytes))
        kind in workbookParsers -> DocumentContent.Sheets(workbookParsers.getValue(kind).parse(bytes))
        else -> null
    }

    companion object {
        const val MAX_FILE_BYTES = 300L * 1024 * 1024
    }
}
