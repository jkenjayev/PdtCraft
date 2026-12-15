package uz.bellissimo.pdfcraft.data

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import uz.bellissimo.pdfcraft.formats.TooLargeException
import java.io.ByteArrayOutputStream
import java.io.IOException

/** What the system says about a file before it is read. */
/** [reachable] is false when the system refused even to say what the file is: access to it is gone. */
data class FileDescription(val name: String, val mimeType: String?, val size: Long?, val reachable: Boolean = true)

/** Where document bytes come from. The app only ever reads files the user handed to it. */
interface DocumentSource {
    fun describe(uri: String): FileDescription

    /** @throws IOException when the file can no longer be reached, [TooLargeException] over [maxBytes]. */
    fun read(uri: String, maxBytes: Long): ByteArray

    /** Asks to keep read access across restarts, where the provider allows it. */
    fun keepAccess(uri: String)
}

class ContentDocumentSource(private val resolver: ContentResolver) : DocumentSource {

    override fun describe(uri: String): FileDescription {
        val parsed = Uri.parse(uri)
        var name: String? = null
        var size: Long? = null
        var reachable = true
        try {
            resolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = cursor.getString(it) }
                    cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }?.let { size = cursor.getLong(it) }
                }
            }
        } catch (_: SecurityException) {
            reachable = false
        } catch (_: Exception) {
            // Some providers refuse queries; the last path segment still names the file.
        }
        return FileDescription(name ?: parsed.lastPathSegment?.substringAfterLast('/') ?: "document", resolver.getType(parsed), size, reachable)
    }

    override fun read(uri: String, maxBytes: Long): ByteArray {
        val stream = try {
            resolver.openInputStream(Uri.parse(uri))
        } catch (e: SecurityException) {
            throw IOException("access to the file was withdrawn", e)
        } ?: throw IOException("the provider returned no data")
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(256 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > maxBytes) throw TooLargeException("file over the size limit")
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
    }

    override fun keepAccess(uri: String) {
        try {
            resolver.takePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // The grant was for this session only (a file shared from another app).
        }
    }
}
