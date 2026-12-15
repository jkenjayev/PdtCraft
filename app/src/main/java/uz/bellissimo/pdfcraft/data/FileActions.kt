package uz.bellissimo.pdfcraft.data

import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import java.io.IOException

/** Handing a file to other apps or to a place the user picked. Nothing here needs a permission. */
object FileActions {

    /** A share intent for a file this app can read; the receiver gets read access to that file only. */
    fun shareIntent(resolver: ContentResolver, uri: String, name: String): Intent {
        val target = Uri.parse(uri)
        return Intent(Intent.ACTION_SEND)
            .setType(resolver.getType(target) ?: "application/octet-stream")
            .putExtra(Intent.EXTRA_STREAM, target)
            .putExtra(Intent.EXTRA_TITLE, name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .also { it.clipData = ClipData.newRawUri(name, target) }
    }

    /** Copies the file at [from] into the document the user created at [to]. */
    @Throws(IOException::class)
    fun copy(resolver: ContentResolver, from: String, to: Uri) {
        try {
            val input = resolver.openInputStream(Uri.parse(from)) ?: throw IOException("source is gone")
            input.use { source ->
                val output = resolver.openOutputStream(to, "wt") ?: throw IOException("target is gone")
                output.use { source.copyTo(it) }
            }
        } catch (e: SecurityException) {
            throw IOException(e)
        }
    }

    /** Writes [bytes] over the document at [to]. */
    @Throws(IOException::class)
    fun write(resolver: ContentResolver, to: Uri, bytes: ByteArray) {
        try {
            val output = resolver.openOutputStream(to, "wt") ?: throw IOException("target is gone")
            output.use { it.write(bytes) }
        } catch (e: SecurityException) {
            throw IOException(e)
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        } catch (e: UnsupportedOperationException) {
            throw IOException(e)
        }
    }

    /** Creates an empty PDF called [name] in the folder the user picked. */
    @Throws(IOException::class)
    fun createInFolder(resolver: ContentResolver, folder: Uri, name: String): Uri {
        try {
            val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(folder, android.provider.DocumentsContract.getTreeDocumentId(folder))
            return android.provider.DocumentsContract.createDocument(resolver, parent, "application/pdf", name) ?: throw IOException("the folder refused the file")
        } catch (e: SecurityException) {
            throw IOException(e)
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        } catch (e: UnsupportedOperationException) {
            throw IOException(e)
        }
    }
}
