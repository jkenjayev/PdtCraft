package uz.bellissimo.pdfcraft.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.security.MessageDigest

/**
 * The picture of each file's first page, shown on its tile and in the list. Pictures are made
 * when a file is opened (the content is already in memory then), so nothing is read twice.
 */
interface Thumbnails {
    /** File uri to the version of its picture; a new version means a new picture to show. */
    val pictures: StateFlow<Map<String, Long>>

    /** Where the picture of [uri] is kept; only meaningful while [pictures] has [uri]. */
    fun fileOf(uri: String): File?

    /** Draws and keeps the first page of [document]. Never throws: a file without a picture keeps its type badge. */
    fun make(document: LoadedDocument)

    fun forget(uri: String)

    /** Keeps nothing; used where pictures are not wanted (tests). */
    object None : Thumbnails {
        override val pictures: StateFlow<Map<String, Long>> = MutableStateFlow(emptyMap<String, Long>()).asStateFlow()
        override fun fileOf(uri: String): File? = null
        override fun make(document: LoadedDocument) = Unit
        override fun forget(uri: String) = Unit
    }
}

/** Draws the first page of an opened document as an encoded picture (JPEG), or null when it cannot. */
fun interface ThumbnailRenderer {
    fun render(document: LoadedDocument): ByteArray?
}

/**
 * Pictures kept as files in [dir], one per file, named by a hash of the uri so that no part of
 * the uri (which can carry a file name) appears on disk. The uri-to-picture index lives in
 * memory and is rebuilt from [knownUris] at start, so a picture of a file that left the list is
 * never shown again.
 */
class FileThumbnails(
    private val dir: File,
    private val renderer: ThumbnailRenderer,
    knownUris: () -> List<String>,
    private val clock: () -> Long = System::currentTimeMillis,
) : Thumbnails {
    private val state = MutableStateFlow(emptyMap<String, Long>())
    override val pictures: StateFlow<Map<String, Long>> = state.asStateFlow()

    init {
        val found = try {
            knownUris().mapNotNull { uri -> file(uri).takeIf { it.isFile }?.let { uri to it.lastModified() } }.toMap()
        } catch (_: Exception) {
            emptyMap()
        }
        state.value = found
    }

    private fun file(uri: String): File = File(dir, hash(uri) + ".jpg")

    override fun fileOf(uri: String): File? = if (uri in state.value) file(uri) else null

    override fun make(document: LoadedDocument) {
        val bytes = try {
            renderer.render(document)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } ?: return
        try {
            dir.mkdirs()
            val target = file(document.uri)
            // Written aside and renamed, so a half-written picture is never shown.
            val partial = File(dir, target.name + ".part")
            partial.writeBytes(bytes)
            if (!partial.renameTo(target)) {
                partial.delete()
                return
            }
            val version = clock()
            state.update { it + (document.uri to version) }
        } catch (_: Exception) {
            // Full storage or a read-only folder: the tile keeps its badge.
        }
    }

    override fun forget(uri: String) {
        file(uri).delete()
        state.update { it - uri }
    }

    companion object {
        fun hash(uri: String): String =
            MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
    }
}
