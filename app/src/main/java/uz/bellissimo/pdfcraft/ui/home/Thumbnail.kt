package uz.bellissimo.pdfcraft.ui.home

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Where the home screen finds first-page pictures: [versions] says which files have one (and
 * changes when a picture is redrawn), [fileOf] where it is kept. Decoded pictures are cached in
 * memory so scrolling does not decode them again.
 */
class ThumbnailSource(val versions: Map<String, Long>, private val fileOf: (String) -> File?) {
    internal fun key(uri: String): String? = versions[uri]?.let { "$it@$uri" }

    internal fun cached(uri: String): ImageBitmap? = key(uri)?.let { cache.get(it) }

    internal fun decode(uri: String): ImageBitmap? {
        val key = key(uri) ?: return null
        cache.get(key)?.let { return it }
        val file = fileOf(uri) ?: return null
        val picture = try {
            BitmapFactory.decodeFile(file.path)?.asImageBitmap()
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null
        cache.put(key, picture)
        return picture
    }

    companion object {
        /** About 40 tiles' worth of pictures (each is about 0.6 MB decoded). */
        private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
        }
        val None = ThumbnailSource(emptyMap()) { null }
    }
}

val LocalThumbnails = compositionLocalOf { ThumbnailSource.None }

/** The first-page picture of [uri], or null while it loads or when there is none. */
@Composable
internal fun rememberThumbnail(uri: String): ImageBitmap? {
    val source = LocalThumbnails.current
    val key = source.key(uri)
    // Keeps showing the previous picture while a redrawn one decodes, so tiles do not flicker.
    val picture = remember(uri) { mutableStateOf(source.cached(uri)) }
    LaunchedEffect(key) {
        picture.value = if (key == null) null else withContext(Dispatchers.IO) { source.decode(uri) }
    }
    return picture.value
}
