package uz.bellissimo.pdfcraft.ui.reader

import uz.bellissimo.pdfcraft.domain.TextPicking
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.EditNote
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import android.content.ClipData
import android.net.Uri
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import uz.bellissimo.pdfcraft.domain.PenWidth
import uz.bellissimo.pdfcraft.engine.noteAt
import androidx.compose.ui.graphics.drawscope.Stroke
import uz.bellissimo.pdfcraft.engine.fieldAt
import uz.bellissimo.pdfcraft.engine.FormKind
import uz.bellissimo.pdfcraft.engine.FormField
import uz.bellissimo.pdfcraft.domain.Zoom
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import uz.bellissimo.pdfcraft.data.SignatureStore
import uz.bellissimo.pdfcraft.domain.EditTool
import uz.bellissimo.pdfcraft.domain.Signature
import uz.bellissimo.pdfcraft.domain.StrokePoint
import uz.bellissimo.pdfcraft.engine.Comment
import uz.bellissimo.pdfcraft.engine.MarkupKind
import uz.bellissimo.pdfcraft.engine.PagePoint
import uz.bellissimo.pdfcraft.engine.SelectUnit
import uz.bellissimo.pdfcraft.engine.TextSelection
import kotlin.math.roundToInt
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Toc
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.data.FileActions
import uz.bellissimo.pdfcraft.data.LoadedDocument
import uz.bellissimo.pdfcraft.domain.PageColors
import uz.bellissimo.pdfcraft.domain.ReadingProgress
import uz.bellissimo.pdfcraft.domain.SearchResults
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.engine.PageMatch
import uz.bellissimo.pdfcraft.engine.PageRaster
import uz.bellissimo.pdfcraft.engine.PdfException
import uz.bellissimo.pdfcraft.engine.PdfSession
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors
import java.io.IOException
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import uz.bellissimo.pdfcraft.domain.OutputNames
import uz.bellissimo.pdfcraft.engine.PagePlan
import uz.bellissimo.pdfcraft.ui.tools.BusyDialog
import uz.bellissimo.pdfcraft.ui.tools.OrganizeScreen
import uz.bellissimo.pdfcraft.ui.tools.SplitScreen
import java.nio.ByteBuffer

/** Widest page raster the reader asks for; wider screens scale the image up. */
private const val MAX_RENDER_WIDTH = 1600
private const val THUMB_WIDTH = 260
private const val CACHE_BYTES = 96 * 1024 * 1024
private const val SEARCH_DEBOUNCE_MS = 300L

private data class PageKey(val page: Int, val width: Int, val colors: PageColors, val revision: Int)

/** Width of the quick, blurry first draw of a page, shown while the sharp one is made. */
private fun previewWidth(widthPx: Int): Int = (widthPx / 4).coerceIn(120, 320)

/** Pages drawn ahead of the reader, below the last one on screen. */
private const val PREFETCH_PAGES = 2

/** Draws one page into [cache] unless it is there; null when the page cannot be drawn. */
private fun renderInto(session: PdfSession, cache: LruCache<PageKey, ImageBitmap>, key: PageKey): ImageBitmap? =
    cache.get(key) ?: try {
        session.render(key.page, key.width).toBitmap().asImageBitmap().also { cache.put(key, it) }
    } catch (_: PdfException) {
        null
    } catch (_: OutOfMemoryError) {
        cache.evictAll()
        null
    }

private sealed interface PageImage {
    class Ready(val bitmap: ImageBitmap) : PageImage
    /** The quick, blurry draw shown until [Ready] arrives. */
    class Preview(val bitmap: ImageBitmap) : PageImage
    data object Failed : PageImage
}

private enum class Panel { MORE, PAGES, CONTENTS, COLORS, GOTO, INFO }

/** A full-screen page tool opened from More. */
private enum class PageTool { ORGANIZE, SPLIT }

/** A sheet or dialog an edit tool opens for a spot on a page. */
private sealed interface Entry {
    val page: Int
    val at: PagePoint

    data class Note(override val page: Int, override val at: PagePoint) : Entry
    data class Typed(override val page: Int, override val at: PagePoint) : Entry
    data class Sign(override val page: Int, override val at: PagePoint) : Entry

    /** Filling in a text or drop-down form field. */
    data class Fill(val target: FormField) : Entry {
        override val page: Int get() = target.page
        override val at: PagePoint get() = PagePoint(target.rect.x0, target.rect.y0)
    }
}

/** What a page does with touches while a tool is active. Points are in page points. */
/** The jobs of the open document: the last change asked for, and the text selection being looked up. */
private class ChangeQueue {
    var last: kotlinx.coroutines.Job? = null
    var selecting: kotlinx.coroutines.Job? = null
}

private class PageGestures(
    val tool: EditTool,
    val onTap: (PagePoint) -> Unit,
    val onLongPress: (PagePoint) -> Unit,
    val onStroke: (List<StrokePoint>) -> Unit,
    val onRange: (PagePoint, PagePoint) -> Unit,
    /** Dragging after a hold: stretches the held word's selection to the finger. */
    val onExtend: (PagePoint, PagePoint) -> Unit = onRange,
)

/** Edit-mode drawing on one page: the selected text and the strokes not yet committed. */
/** The notes on one page while reading, and what a tap on one does. */
private class PageNotes(val spots: List<Comment>, val onOpen: ((Comment) -> Unit)?)

/**
 * Hold on text while reading: [onHold] selects the held word (switching to the Highlight tool),
 * and dragging without lifting stretches the selection through [onExtend]. [active] is checked
 * when the hold starts, so edit mode's own gestures are not doubled.
 */
private class PageHold(val active: () -> Boolean, val onHold: (PagePoint) -> Unit, val onExtend: (PagePoint, PagePoint) -> Unit)

private class PageEdits(
    val gestures: PageGestures, val selection: TextSelection?, val ink: List<List<StrokePoint>>, val inkColor: Color,
    /** Form fields to highlight on this page; empty unless the Form tool is chosen. */
    val fields: List<FormField> = emptyList(),
)

/** Height the reading toolbar takes with its gap, in dp. */
private const val TOOLBAR_SPACE = 64

/** Room kept under the scroll bar for the page pill and the toolbar. */
private const val SCROLLBAR_BOTTOM_CLEARANCE = 132

private val NOTE_MARK = Color(0xFF0A7563)
private val NOTE_SHADOW = Color(0x33000000)
private val FIELD_FILL = Color(0x331E88E5)
private val FIELD_EDGE = Color(0xFF1E88E5)
private const val SIGNATURE_WIDTH_PT = 160f

/** Search marks to draw on one page. */
private class PageMarks(val matches: List<PageMatch>, val current: Int?, val all: Boolean)

internal fun PageRaster.toBitmap(): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(ByteBuffer.wrap(rgba)) }

@Composable
fun PdfReader(
    document: LoadedDocument,
    session: PdfSession,
    startPosition: Int,
    settings: Settings,
    colors: PageColors,
    bookmarks: Set<Int>,
    onToggleBookmark: (Int) -> Unit,
    onBack: () -> Unit,
    onPosition: (Int) -> Unit,
    onOpenFile: () -> Unit,
    onSettings: ((Settings) -> Settings) -> Unit,
    onShowSettings: () -> Unit,
    signatures: SignatureStore,
    onMerge: () -> Unit,
    tabsChip: @Composable () -> Unit = {},
    closeRequests: Int = 0,
    /** The changes were written into the open file itself (not a copy). */
    onSavedInPlace: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var count by remember(session) { mutableStateOf(session.pageCount) }
    val listState = rememberLazyListState(startPosition.coerceIn(0, (count - 1).coerceAtLeast(0)))
    val current by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    var panel by remember { mutableStateOf<Panel?>(null) }
    // The colours the engine currently draws in; null until they have been set once.
    var applied by remember(session) { mutableStateOf<PageColors?>(null) }
    val cache = remember(session) {
        object : LruCache<PageKey, ImageBitmap>(CACHE_BYTES) {
            override fun sizeOf(key: PageKey, value: ImageBitmap): Int = value.width * value.height * 4
        }
    }

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var highlightAll by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf(SearchResults()) }
    val matches = remember(session) { mutableStateMapOf<Int, List<PageMatch>>() }
    var viewport by remember { mutableStateOf(Size.Zero) }

    var zoom by remember(document.uri) { mutableFloatStateOf(Zoom.MIN) }
    var panX by remember(document.uri) { mutableFloatStateOf(0f) }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    var editing by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf(EditTool.MARKUP) }
    var pen by remember { mutableStateOf(PenWidth.DEFAULT) }
    // A tap on the page, or scrolling on through the pages, hides the bars; a tap or scrolling back brings them back.
    var immersive by remember(document.uri) { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Comment?>(null) }
    var rewording by remember { mutableStateOf<Comment?>(null) }
    val toolColors = remember { mutableStateMapOf<EditTool, Int>() }
    fun colorOf(which: EditTool): Int = toolColors[which] ?: which.defaultColor
    var selection by remember { mutableStateOf<TextSelection?>(null) }
    val ink = remember { mutableStateListOf<List<StrokePoint>>() }
    var inkPage by remember { mutableStateOf(-1) }
    var revision by remember(session) { mutableStateOf(0) }
    // Every comment with its place on the page, so a tap on a note's marker can open it.
    var pageNotes by remember(session) { mutableStateOf(emptyList<Comment>()) }
    LaunchedEffect(session, revision) {
        pageNotes = withContext(Dispatchers.Default) {
            try {
                session.comments()
            } catch (_: PdfException) {
                emptyList()
            }
        }
    }
    // The fillable form fields, read again after every change so ticks and values stay current.
    var formFields by remember(session) { mutableStateOf(emptyList<FormField>()) }
    LaunchedEffect(session, revision) {
        formFields = withContext(Dispatchers.Default) {
            try {
                session.formFields()
            } catch (_: PdfException) {
                emptyList()
            }
        }
    }
    var canUndo by remember(session) { mutableStateOf(false) }
    var canRedo by remember(session) { mutableStateOf(false) }
    var dirty by remember(session) { mutableStateOf(session.hasUnsavedChanges) }
    var pageTool by remember { mutableStateOf<PageTool?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var entry by remember { mutableStateOf<Entry?>(null) }
    var showTools by remember { mutableStateOf(false) }
    var comments by remember { mutableStateOf<List<Comment>?>(null) }
    var unsavedPrompt by remember { mutableStateOf(false) }
    var signature by remember { mutableStateOf(signatures.load()) }

    // Document changes run one after another, in the order they were asked for, so a Save
    // started right after a change (or after the last stroke is committed) always includes it.
    val queue = remember(session) { ChangeQueue() }

    /** Runs one change of the document off the main thread, after the ones before it, then redraws the pages. */
    fun change(after: () -> Unit = {}, block: () -> Unit) {
        val previous = queue.last
        queue.last = scope.launch {
            previous?.join()
            val error = withContext(Dispatchers.Default) {
                try {
                    block()
                    null
                } catch (e: PdfException) {
                    e.message ?: ""
                }
            }
            if (error != null) toast(context.getString(R.string.err_change, error)) else {
                cache.evictAll()
                revision++
                after()
            }
            canUndo = session.canUndo
            canRedo = session.canRedo
            dirty = session.hasUnsavedChanges
            count = session.pageCount
        }
    }

    fun commitInk() {
        if (ink.isEmpty() || inkPage < 0) return
        val strokes = ink.map { stroke -> stroke.map { PagePoint(it.x, it.y) } }
        val page = inkPage
        ink.clear()
        inkPage = -1
        change { session.addInk(page, strokes, colorOf(EditTool.DRAW), pen.points) }
    }

    fun pickTool(next: EditTool) {
        commitInk()
        selection = null
        tool = next
        showTools = false
    }

    fun leaveEdit() {
        commitInk()
        selection = null
        editing = false
    }

    /**
     * Selects text; only the newest request counts, so a drag never shows an older selection.
     * A hold that lands between words tries the points around it; when nothing is found the user
     * is told why (no text on a scanned page, or no word under the finger).
     */
    fun select(page: Int, from: PagePoint, to: PagePoint, unit: SelectUnit) {
        queue.selecting?.cancel()
        queue.selecting = scope.launch {
            val found = withContext(Dispatchers.Default) {
                TextPicking.near(from, to, unit).firstNotNullOfOrNull { (a, b) ->
                    try {
                        session.select(page, a, b, unit)
                    } catch (_: PdfException) {
                        null
                    }
                }
            }
            if (found != null) {
                selection = found
            } else if (unit == SelectUnit.WORD) {
                val hasText = withContext(Dispatchers.Default) {
                    try {
                        session.text(page).isNotBlank()
                    } catch (_: PdfException) {
                        false
                    }
                }
                toast(context.getString(if (hasText) R.string.no_text_here else R.string.no_text_page))
            }
        }
    }

    fun placeSignature(page: Int, at: PagePoint, drawn: Signature) {
        val size = try {
            session.pageSize(page)
        } catch (_: PdfException) {
            return
        }
        val strokes = drawn.placed(at.x, at.y, minOf(SIGNATURE_WIDTH_PT, size.width * 0.5f), size.width, size.height).map { stroke -> stroke.map { PagePoint(it.x, it.y) } }
        change { session.addSignature(page, strokes, colorOf(EditTool.SIGN)) }
    }

    fun gesturesFor(page: Int) = PageGestures(
        tool,
        onTap = { at ->
            when (tool) {
                EditTool.NOTE -> entry = Entry.Note(page, at)
                EditTool.TEXT -> entry = Entry.Typed(page, at)
                EditTool.TICK -> change { session.addTick(page, at, colorOf(EditTool.TICK)) }
                EditTool.SIGN -> signature?.let { placeSignature(page, at, it) } ?: run { entry = Entry.Sign(page, at) }
                EditTool.FORM -> formFields.fieldAt(page, at)?.let { field ->
                    when (field.kind) {
                        FormKind.TEXT, FormKind.CHOICE -> entry = Entry.Fill(field)
                        FormKind.CHECK -> change { session.fillCheck(field.name, !field.checked) }
                        FormKind.RADIO -> change { session.fillRadio(field.name, field.state) }
                    }
                }
                EditTool.MARKUP, EditTool.DRAW -> Unit
            }
        },
        onLongPress = { at -> select(page, at, at, SelectUnit.WORD) },
        onStroke = { stroke ->
            if (inkPage != page) commitInk()
            inkPage = page
            if (stroke.isNotEmpty()) ink += stroke
        },
        onRange = { from, to -> select(page, from, to, SelectUnit.EXACT) },
        onExtend = { held, to ->
            // Start from the beginning of the held word, not the middle where the finger landed.
            val word = selection?.takeIf { it.page == page }?.rects?.firstOrNull { held.x in it.x0..it.x1 && held.y in it.y0..it.y1 }
            val from = word?.let { PagePoint(it.x0 + 0.5f, (it.y0 + it.y1) / 2f) } ?: held
            select(page, from, to, SelectUnit.EXACT)
        },
    )

    fun loadComments() {
        scope.launch {
            comments = withContext(Dispatchers.Default) {
                try {
                    session.comments()
                } catch (_: PdfException) {
                    emptyList()
                }
            }
        }
    }

    fun markup(kind: MarkupKind) {
        val chosen = selection ?: return
        selection = null
        change(after = { if (kind == MarkupKind.HIGHLIGHT) toast(context.getString(R.string.marks_added)) }) { session.addMarkup(chosen, kind, colorOf(EditTool.MARKUP)) }
    }

    LaunchedEffect(session, colors) {
        withContext(Dispatchers.Default) { session.setColors(colors) }
        applied = colors
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.distinctUntilChanged().collect(onPosition)
    }
    LaunchedEffect(session, searching, query, caseSensitive) {
        matches.clear()
        results = SearchResults()
        if (!searching || query.isBlank()) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MS)
        results = SearchResults(searching = true)
        val startPage = listState.firstVisibleItemIndex
        for (page in 0 until count) {
            val found = withContext(Dispatchers.Default) {
                try {
                    session.find(page, query, caseSensitive)
                } catch (_: PdfException) {
                    emptyList()
                }
            }
            if (found.isNotEmpty()) {
                matches[page] = found
                results = results.withPage(page, found.size, startPage)
            }
            if (results.capped) break
        }
        results = results.finished()
    }
    val hit = results.currentHit
    LaunchedEffect(hit, viewport) {
        if (hit == null || viewport.width <= 0f) return@LaunchedEffect
        val rect = matches[hit.page]?.getOrNull(hit.index)?.rects?.firstOrNull() ?: return@LaunchedEffect
        val pageWidth = try {
            session.pageSize(hit.page).width
        } catch (_: PdfException) {
            return@LaunchedEffect
        }
        if (pageWidth <= 0f) return@LaunchedEffect
        val offset = rect.y0 * (viewport.width / pageWidth) - viewport.height / 3f
        listState.scrollToItem(hit.page, offset.toInt().coerceAtLeast(0))
    }

    /** The document with every change so far, or null with a message shown when it cannot be produced. */
    suspend fun bytesNow(): ByteArray? = withContext(Dispatchers.Default) {
        try {
            session.toBytes()
        } catch (_: PdfException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** The document as bytes, once every change asked for so far is done. */
    suspend fun editedBytes(): ByteArray? {
        queue.last?.join()
        return bytesNow()
    }

    fun saved() {
        session.markSaved()
        dirty = false
        toast(context.getString(R.string.saved))
    }

    var afterSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val then = afterSave
        afterSave = null
        if (target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = editedBytes()
            val error = if (bytes == null) "" else withContext(Dispatchers.IO) {
                try {
                    FileActions.write(context.contentResolver, target, bytes)
                    null
                } catch (e: IOException) {
                    e.message ?: ""
                }
            }
            if (error == null) {
                saved()
                then?.invoke()
            } else toast(context.getString(R.string.err_save, error))
        }
    }

    /** Writes the changes into the open file; where that is not allowed, offers to save a copy. */
    fun saveInPlace(then: () -> Unit) {
        scope.launch {
            val bytes = editedBytes()
            val ok = bytes != null && withContext(Dispatchers.IO) {
                try {
                    FileActions.write(context.contentResolver, Uri.parse(document.uri), bytes)
                    true
                } catch (_: IOException) {
                    false
                }
            }
            if (ok) {
                saved()
                onSavedInPlace()
                then()
            } else {
                toast(context.getString(R.string.save_copy_instead))
                afterSave = then
                saveCopy.launch(document.name)
            }
        }
    }

    var extracting by remember { mutableStateOf<List<PagePlan>?>(null) }
    val extractTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val plan = extracting
        extracting = null
        if (target == null || plan.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            busy = context.getString(R.string.progress_saving)
            val error = withContext(Dispatchers.Default) {
                try {
                    FileActions.write(context.contentResolver, target, session.extract(plan))
                    null
                } catch (e: PdfException) {
                    e.message ?: ""
                } catch (e: IOException) {
                    e.message ?: ""
                } catch (_: OutOfMemoryError) {
                    context.getString(R.string.reason_memory)
                }
            }
            busy = null
            toast(if (error == null) context.getString(R.string.saved_file, OutputNames.extracted(document.name)) else context.getString(R.string.err_save, error))
        }
    }

    var splitting by remember { mutableStateOf<List<IntRange>?>(null) }
    val splitInto = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        val parts = splitting
        splitting = null
        if (folder == null || parts.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val error = withContext(Dispatchers.Default) {
                var name = ""
                try {
                    parts.forEachIndexed { index, pages ->
                        busy = context.getString(R.string.progress_split, index + 1, parts.size)
                        val bytes = session.extract(pages.map { PagePlan(it - 1) })
                        name = OutputNames.part(document.name, index + 1)
                        val target = try {
                            FileActions.createInFolder(context.contentResolver, folder, name)
                        } catch (_: IOException) {
                            return@withContext context.getString(R.string.err_create_in_folder, name)
                        }
                        FileActions.write(context.contentResolver, target, bytes)
                    }
                    null
                } catch (e: PdfException) {
                    context.getString(R.string.err_split, e.message ?: "")
                } catch (e: IOException) {
                    context.getString(R.string.err_split, e.message ?: name)
                } catch (_: OutOfMemoryError) {
                    context.getString(R.string.err_split, context.getString(R.string.reason_memory))
                }
            }
            busy = null
            if (error == null) {
                toast(context.getString(R.string.saved_n_files, parts.size))
                pageTool = null
            } else toast(error)
        }
    }

    fun requestClose() {
        if (dirty) unsavedPrompt = true else onBack()
    }
    // The "Open files" panel asked to close this file.
    LaunchedEffect(closeRequests) { if (closeRequests > 0) requestClose() }

    fun copyPageText() {
        scope.launch {
            val text = withContext(Dispatchers.Default) {
                try {
                    session.text(current)
                } catch (_: PdfException) {
                    ""
                }
            }
            if (text.isBlank()) toast(context.getString(R.string.no_text_to_copy)) else {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(document.name, text))
                toast(context.getString(R.string.page_text_copied))
            }
        }
    }

    fun toggleBookmark() {
        val page = current
        toast(context.getString(if (page in bookmarks) R.string.bookmark_removed else R.string.bookmark_added, page + 1))
        onToggleBookmark(page)
    }

    fun jump(page: Int) {
        panel = null
        scope.launch { listState.scrollToItem(page.coerceIn(0, (count - 1).coerceAtLeast(0))) }
    }

    @Composable
    fun tile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, onClick: () -> Unit) = ToolAction(icon, stringResource(label), onClick)

    val bookmarked = current in bookmarks
    val more = listOf(
        tile(Icons.AutoMirrored.Filled.ArrowForward, R.string.m_goto) { panel = Panel.GOTO },
        tile(Icons.AutoMirrored.Filled.Toc, R.string.m_contents) { panel = Panel.CONTENTS },
        tile(if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, if (bookmarked) R.string.m_unbookmark else R.string.m_bookmark) { panel = null; toggleBookmark() },
        tile(Icons.Default.Palette, R.string.m_colours) { panel = Panel.COLORS },
        tile(Icons.Default.ContentCopy, R.string.m_copy_text) { panel = null; copyPageText() },
        tile(Icons.Default.ChatBubbleOutline, R.string.m_comments) { panel = null; loadComments() },
        tile(Icons.Default.Settings, R.string.m_settings) { panel = null; onShowSettings() },
        tile(Icons.Default.GridView, R.string.m_organize) { panel = null; pageTool = PageTool.ORGANIZE },
        tile(Icons.AutoMirrored.Filled.CallSplit, R.string.m_split) { panel = null; pageTool = PageTool.SPLIT },
        tile(Icons.AutoMirrored.Filled.CallMerge, R.string.merge) { panel = null; onMerge() },
        tile(Icons.Default.Save, R.string.m_save_copy) { panel = null; saveCopy.launch(document.name) },
        tile(Icons.Default.Share, R.string.share) {
            panel = null
            if (dirty) {
                toast(context.getString(R.string.save_first_share))
                return@tile
            }
            val send = FileActions.shareIntent(context.contentResolver, document.uri, document.name)
            context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser, document.name)))
        },
        tile(Icons.Default.Info, R.string.m_info) { panel = Panel.INFO },
        tile(Icons.Default.FolderOpen, R.string.m_open_file) { panel = null; if (dirty) unsavedPrompt = true else onOpenFile() },
    )
    val toolbar = listOf(
        tile(Icons.Default.Search, R.string.search) { searching = true },
        tile(Icons.AutoMirrored.Filled.List, R.string.pages) { panel = Panel.PAGES },
        // Edit opens with the tool used last; the Tools button on the tool card changes it.
        tile(Icons.Default.Edit, R.string.edit) { searching = false; immersive = false; editing = true; showTools = true },
        tile(Icons.Default.MoreVert, R.string.more) { panel = Panel.MORE },
    )

    BackHandler(enabled = dirty && !editing && !searching && pageTool == null) { unsavedPrompt = true }
    BackHandler(enabled = searching) { searching = false }
    BackHandler(enabled = editing) { leaveEdit() }

    // A page tool takes the whole screen; the reader under it is not drawn, so it cannot be touched through it.
    val pageBackground = if (colors.isDark) PdfCraftColors.NightPage else MaterialTheme.colorScheme.background
    // The bars float over the pages: the list keeps a fixed top padding the size of the title bar,
    // so hiding and showing the bars slides them without moving the page under the finger.
    var topBarPx by remember { mutableIntStateOf(0) }
    var toolCardPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val hideOnScroll = rememberHideOnScroll(enabled = !editing && !searching) { immersive = it }
    if (pageTool == null) Box(Modifier.fillMaxSize().background(pageBackground)) {
        val progress = "${current + 1}/$count · ${stringResource(R.string.percent_read, ReadingProgress.percent(current, count))}"
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(hideOnScroll)) {
                viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                val viewWidth = constraints.maxWidth.toFloat()
                val widthPx = (constraints.maxWidth * Zoom.renderScale(zoom)).coerceIn(1, MAX_RENDER_WIDTH)
                fun zoomTo(next: Float, at: Offset) {
                    val to = Zoom.clamp(next)
                    if (to == zoom) return
                    listState.dispatchRawDelta(Zoom.scrollFor(at.y, zoom, to))
                    panX = Zoom.panAfter(at.x, viewWidth, panX, zoom, to)
                    zoom = to
                }
                LazyColumn(
                    state = listState, verticalArrangement = Arrangement.spacedBy(6.dp),
                    // While editing, the last page can scroll up clear of the tool card.
                    contentPadding = PaddingValues(top = with(density) { topBarPx.toDp() }, bottom = if (editing) with(density) { toolCardPx.toDp() } + 64.dp else 0.dp),
                    modifier = Modifier.fillMaxSize()
                        // Two fingers zoom; one finger still scrolls the list and, when zoomed, slides the page sideways.
                        .pointerInput(viewWidth) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.size >= 2) {
                                        zoomTo(zoom * event.calculateZoom(), event.calculateCentroid(useCurrent = true))
                                        panX = Zoom.clampPan(panX + event.calculatePan().x, viewWidth, zoom)
                                        event.changes.forEach { it.consume() }
                                    } else if (pressed.size == 1 && Zoom.isZoomed(zoom) && !editing) {
                                        panX = Zoom.clampPan(panX + pressed[0].positionChange().x, viewWidth, zoom)
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(editing, viewWidth) {
                            if (!editing) detectTapGestures(onDoubleTap = { zoomTo(Zoom.toggled(zoom), it) }, onTap = { if (!searching) immersive = !immersive })
                        }
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = panX
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        },
                ) {
                    items(count, key = { it }) { page ->
                        val marks = matches[page]?.let { PageMarks(it, hit?.takeIf { h -> h.page == page }?.index, highlightAll) }
                        val edits = if (editing) {
                            PageEdits(
                                gesturesFor(page), selection?.takeIf { it.page == page }, if (inkPage == page) ink else emptyList(), rgbColor(colorOf(EditTool.DRAW)),
                                if (tool == EditTool.FORM) formFields.filter { it.page == page } else emptyList(),
                            )
                        } else null
                        val notes = PageNotes(pageNotes.filter { it.page == page && it.kind == "Text" }, if (editing) null else { note -> viewing = note })
                        val hold = PageHold(
                            active = { !editing },
                            onHold = { at ->
                                searching = false
                                immersive = false
                                tool = EditTool.MARKUP
                                editing = true
                                select(page, at, at, SelectUnit.WORD)
                            },
                            onExtend = { held, to -> gesturesFor(page).onExtend(held, to) },
                        )
                        PdfPage(session, page, widthPx, applied, cache, marks, revision, edits, notes, pen.points, hold)
                    }
                }
                // Draws the next pages ahead while reading, so they are ready when they scroll in.
                LaunchedEffect(session, widthPx, applied, revision) {
                    val colorsNow = applied ?: return@LaunchedEffect
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }.distinctUntilChanged().collectLatest { last ->
                        if (last < 0) return@collectLatest
                        for (page in last + 1..minOf(last + PREFETCH_PAGES, count - 1)) {
                            withContext(Dispatchers.Default) { renderInto(session, cache, PageKey(page, widthPx, colorsNow, revision)) }
                        }
                    }
                }
                PageShade(settings)
                // Clear of the title bar above and the page pill and toolbar below.
                ReaderScrollbar(
                    listState,
                    PaddingValues(top = with(density) { topBarPx.toDp() } + 8.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SCROLLBAR_BOTTOM_CLEARANCE.dp),
                )
                val pill = @Composable {
                    Text(
                        if (Zoom.isZoomed(zoom)) "${current + 1} / $count  ·  ${Zoom.percent(zoom)}%" else "${current + 1} / $count",
                        Modifier.clip(RoundedCornerShape(50)).background(PdfCraftColors.Pill).padding(horizontal = 16.dp, vertical = 8.dp),
                        color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    )
                }
                if (editing) {
                    // The page pill sits just above the tool card (and the selection card when it shows).
                    Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                        pill()
                        Spacer(Modifier.height(8.dp))
                        selection?.let { chosen ->
                            SelectionCard(
                                chosen.text, colorOf(EditTool.MARKUP), onColor = { toolColors[EditTool.MARKUP] = it },
                                onHighlight = { markup(MarkupKind.HIGHLIGHT) }, onUnderline = { markup(MarkupKind.UNDERLINE) }, onStrike = { markup(MarkupKind.STRIKE) },
                                onCopy = {
                                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(document.name, chosen.text))
                                    toast(context.getString(R.string.text_copied))
                                    selection = null
                                },
                                onSelectLine = {
                                    chosen.rects.firstOrNull()?.let { r ->
                                        val inside = PagePoint(r.x0 + 1f, (r.y0 + r.y1) / 2f)
                                        select(chosen.page, inside, inside, SelectUnit.LINE)
                                    }
                                },
                                onCancel = { selection = null },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        EditToolCard(tool, colorOf(tool), onTools = { showTools = true }, Modifier.onSizeChanged { toolCardPx = it.height })
                    }
                } else {
                    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        pill()
                        // The pill stays where it is when the bars are hidden, as in the original.
                        Box(Modifier.fillMaxWidth().heightIn(min = TOOLBAR_SPACE.dp), contentAlignment = Alignment.BottomCenter) {
                            // Plain (not ColumnScope) overload: the toolbar slides, the box keeps its height.
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !immersive,
                                enter = slideInVertically(tween(BAR_ANIMATION_MS)) { it } + fadeIn(tween(BAR_ANIMATION_MS)),
                                exit = slideOutVertically(tween(BAR_ANIMATION_MS)) { it } + fadeOut(tween(BAR_ANIMATION_MS)),
                            ) { ReaderToolbar(toolbar, Modifier.padding(top = 8.dp)) }
                        }
                    }
                }
            }
            // Keeps the status bar readable over the pages while the title bar is hidden.
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(pageBackground))
            Box(Modifier.fillMaxWidth().onSizeChanged { if (it.height > 0) topBarPx = it.height }) {
                if (editing) {
                    // Strokes not yet committed count as the newest change: Undo takes the last one back,
                    // Redo waits until they are committed, and Save commits them first.
                    val pending = ink.isNotEmpty()
                    EditTopBar(
                        document.name, progress, canUndo || pending, canRedo && !pending, onBack = ::leaveEdit,
                        onUndo = {
                            selection = null
                            if (pending) {
                                ink.removeAt(ink.lastIndex)
                                if (ink.isEmpty()) inkPage = -1
                            } else {
                                change { session.undo() }
                            }
                        },
                        onRedo = { selection = null; change { session.redo() } }, onDone = ::leaveEdit, dirty = dirty || pending,
                        onSave = { commitInk(); saveInPlace {} },
                    )
                } else if (searching) {
                    SearchBar(
                        query, onQuery = { query = it }, caseSensitive, onCase = { caseSensitive = !caseSensitive }, results,
                        highlightAll, onHighlightAll = { highlightAll = !highlightAll },
                        onPrevious = { results = results.previous() }, onNext = { results = results.next() }, onClose = { searching = false },
                    )
                } else {
                    AnimatedVisibility(
                        !immersive,
                        enter = slideInVertically(tween(BAR_ANIMATION_MS)) { -it } + fadeIn(tween(BAR_ANIMATION_MS)),
                        exit = slideOutVertically(tween(BAR_ANIMATION_MS)) { -it } + fadeOut(tween(BAR_ANIMATION_MS)),
                    ) { PdfTopBar(document.name, progress, ::requestClose, dirty, onSave = { saveInPlace {} }, tabsChip) }
                }
            }
        }
    }

    when (panel) {
        Panel.MORE -> ToolSheet(onDismiss = { panel = null }) { ActionGrid(more) }
        Panel.PAGES -> PagesSheet(count, current, ::jump, onDismiss = { panel = null }) { page -> PdfPage(session, page, THUMB_WIDTH, applied, cache, null, revision, null) }
        Panel.CONTENTS -> ContentsSheet(session.outline, bookmarks.sorted(), count, ::jump, onToggleBookmark, onDismiss = { panel = null })
        Panel.COLORS -> ColorsSheet(settings, onSettings, onDismiss = { panel = null })
        Panel.GOTO -> GoToPageSheet(count, current, ::jump, onDismiss = { panel = null }, outline = session.outline, bookmarks = bookmarks) { page ->
            PdfPage(session, page, THUMB_WIDTH, applied, cache, null, revision, null)
        }
        Panel.INFO -> {
            val size = remember(session, current) {
                try {
                    session.pageSize(current)
                } catch (_: PdfException) {
                    null
                }
            }
            PdfInfoSheet(document, count, current, size, onDismiss = { panel = null })
        }
        null -> Unit
    }

    if (showTools) {
        ToolsSheet(
            tool, colorOf(tool), pen, hasSignature = signature != null, hasForm = formFields.isNotEmpty(), onTool = ::pickTool, onColor = { toolColors[tool] = it }, onPen = { pen = it },
            onRedrawSignature = { showTools = false; signature = null }, onDismiss = { showTools = false },
        )
    }
    when (val open = entry) {
        is Entry.Note -> TextEntrySheet(
            stringResource(R.string.new_note), stringResource(R.string.write_note), stringResource(R.string.save_note),
            onConfirm = { text -> entry = null; change { session.addNote(open.page, open.at, text, colorOf(EditTool.NOTE)) } }, onDismiss = { entry = null },
            icon = androidx.compose.material.icons.Icons.Default.EditNote, tone = uz.bellissimo.pdfcraft.ui.components.Tone.NOTE,
        )
        is Entry.Typed -> TextEntrySheet(
            stringResource(R.string.add_text), stringResource(R.string.type_here), stringResource(R.string.add),
            onConfirm = { text -> entry = null; change { session.addText(open.page, open.at, text, colorOf(EditTool.TEXT)) } }, onDismiss = { entry = null },
            icon = androidx.compose.material.icons.Icons.Default.TextFields,
        )
        is Entry.Fill -> if (open.target.kind == FormKind.CHOICE) {
            ChoiceSheet(
                open.target.name, open.target.options, open.target.value,
                onChoose = { value -> entry = null; change { session.fillChoice(open.target.name, value) } }, onDismiss = { entry = null },
            )
        } else {
            TextEntrySheet(
                open.target.name, stringResource(R.string.type_here), stringResource(R.string.fill),
                onConfirm = { text -> entry = null; change { session.fillText(open.target.name, text) } }, onDismiss = { entry = null },
                initial = open.target.value, allowEmpty = true,
            )
        }
        is Entry.Sign -> SignatureDialog(
            onUse = { drawn ->
                entry = null
                signatures.save(drawn)
                signature = drawn
                placeSignature(open.page, open.at, drawn)
            },
            onDismiss = { entry = null },
        )
        null -> Unit
    }
    comments?.let { list ->
        CommentsSheet(
            list, onOpen = { comment -> comments = null; jump(comment.page); viewing = comment },
            onDelete = { comment -> change(after = ::loadComments) { session.deleteComment(comment) } }, onDismiss = { comments = null },
        )
    }
    viewing?.let { comment ->
        NoteSheet(
            comment,
            onCopy = {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(document.name, comment.text))
                toast(context.getString(R.string.copied))
                viewing = null
            },
            onEdit = { viewing = null; rewording = comment },
            onDelete = { viewing = null; change { session.deleteComment(comment) } },
            onDismiss = { viewing = null },
        )
    }
    rewording?.let { comment ->
        TextEntrySheet(
            stringResource(R.string.edit_note), stringResource(R.string.write_note), stringResource(R.string.save),
            icon = androidx.compose.material.icons.Icons.Default.EditNote, tone = uz.bellissimo.pdfcraft.ui.components.Tone.NOTE,
            onConfirm = { text -> rewording = null; change { session.setCommentText(comment, text) } }, onDismiss = { rewording = null; viewing = comment },
            initial = comment.text,
        )
    }
    if (unsavedPrompt) {
        ToolSheet(onDismiss = { unsavedPrompt = false }, title = stringResource(R.string.unsaved_title), subtitle = stringResource(R.string.unsaved_body_here), icon = androidx.compose.material.icons.Icons.Default.Save) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = { unsavedPrompt = false; saveInPlace(onBack) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.m_save), fontWeight = FontWeight.Bold) }
                TextButton(onClick = { unsavedPrompt = false; onBack() }) { Text(stringResource(R.string.discard_changes), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
                TextButton(onClick = { unsavedPrompt = false }) { Text(stringResource(R.string.cancel), fontWeight = FontWeight.Bold) }
            }
        }
    }

    when (pageTool) {
        PageTool.ORGANIZE -> OrganizeScreen(
            count, onBack = { pageTool = null },
            onApply = { plan -> pageTool = null; change { session.organize(plan) } },
            onExtract = { plan -> extracting = plan; extractTo.launch(OutputNames.extracted(document.name)) },
        ) { page -> PdfPage(session, page, THUMB_WIDTH, applied, cache, null, revision, null) }
        PageTool.SPLIT -> SplitScreen(document.name, count, onBack = { pageTool = null }) { parts -> splitting = parts; splitInto.launch(null) }
        null -> Unit
    }
    busy?.let { BusyDialog(it) }
}

/** The rounded card at the top of the PDF reader: back, file name, "page/pages · percent". */
@Composable
private fun PdfTopBar(title: String, progress: String, onBack: () -> Unit, dirty: Boolean, onSave: () -> Unit, tabsChip: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(if (dirty) "• $title" else title, Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                progress,
                Modifier.padding(start = 12.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            )
            tabsChip()
            if (dirty) {
                FilledTonalButton(onClick = onSave, Modifier.padding(start = 6.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.m_save), Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/** The search bar of every reader. [pdfOptions] adds what only PDFs have: match case and "highlight all". */
@Composable
internal fun SearchBar(
    query: String, onQuery: (String) -> Unit, caseSensitive: Boolean, onCase: () -> Unit, results: SearchResults,
    highlightAll: Boolean, onHighlightAll: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onClose: () -> Unit,
    pdfOptions: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val status = when {
        query.isBlank() -> stringResource(R.string.type_to_search)
        results.hits.isNotEmpty() && results.current >= 0 ->
            stringResource(if (results.capped) R.string.match_of_capped else R.string.match_of, results.current + 1, results.hits.size)
        results.searching || results.hits.isNotEmpty() -> stringResource(R.string.searching)
        else -> stringResource(R.string.no_matches)
    }
    Surface(shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                Box(Modifier.weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(stringResource(R.string.search_in_doc), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                    BasicTextField(
                        value = query,
                        onValueChange = { onQuery(it.take(200)) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    )
                }
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, stringResource(R.string.clear_search)) }
            }
            Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val chip = RoundedCornerShape(8.dp)
                if (pdfOptions) Text(
                    "Aa",
                    Modifier.clip(chip).background(if (caseSensitive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .border(1.dp, MaterialTheme.colorScheme.outline, chip).clickable(onClick = onCase).padding(horizontal = 16.dp, vertical = 6.dp),
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(status, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onPrevious, enabled = results.hits.isNotEmpty()) { Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.prev_match)) }
                IconButton(onClick = onNext, enabled = results.hits.isNotEmpty()) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.next_match)) }
            }
            if (pdfOptions && query.isNotBlank()) {
                TextButton(onClick = onHighlightAll, Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.highlight_all), fontWeight = FontWeight.Bold, color = if (highlightAll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PdfPage(
    session: PdfSession, page: Int, widthPx: Int, colors: PageColors?, cache: LruCache<PageKey, ImageBitmap>, marks: PageMarks?, revision: Int, edits: PageEdits?,
    notes: PageNotes? = null, penPoints: Float = PenWidth.DEFAULT.points, hold: PageHold? = null,
) {
    val holdNow = rememberUpdatedState(hold)
    val size = remember(session, page, revision) {
        try {
            session.pageSize(page)
        } catch (_: PdfException) {
            null
        }
    }
    val image by produceState<PageImage?>(initialValue = colors?.let { cache.get(PageKey(page, widthPx, it, revision)) }?.let(PageImage::Ready), session, page, widthPx, colors, revision) {
        // After a zoom or colour change the previous picture stays up until the new one is drawn.
        if (colors == null) return@produceState
        val key = PageKey(page, widthPx, colors, revision)
        cache.get(key)?.let { value = PageImage.Ready(it); return@produceState }
        // A quick small draw first, so a page scrolled into view shows at once, then the sharp one.
        // While an edit redraws a page, the old picture stays instead of the blurry one.
        if (value == null) {
            val preview = withContext(Dispatchers.Default) { renderInto(session, cache, PageKey(page, previewWidth(widthPx), colors, revision)) }
            if (preview != null && value == null) value = PageImage.Preview(preview)
        }
        value = withContext(Dispatchers.Default) { renderInto(session, cache, key) }?.let(PageImage::Ready) ?: PageImage.Failed
    }
    val pageWidth = size?.width ?: 0f
    var boxWidth by remember { mutableStateOf(0) }
    var live by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    val gestures = rememberUpdatedState(edits?.gestures)
    val selectionTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    Box(
        Modifier.fillMaxWidth().aspectRatio((size?.aspect ?: 0.707f).coerceIn(0.05f, 20f)).onSizeChanged { boxWidth = it.width }
            .pointerInput(notes?.spots, notes?.onOpen != null, pageWidth) {
                // While reading, a tap on a note's marker opens the note; any other tap is left to the reader.
                val spots = notes?.spots.orEmpty()
                if (spots.isEmpty() || pageWidth <= 0f || notes?.onOpen == null) return@pointerInput
                val perPixel = pageWidth / this.size.width.coerceAtLeast(1)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val hit = spots.noteAt(page, PagePoint(down.position.x * perPixel, down.position.y * perPixel)) ?: return@awaitEachGesture
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    up.consume()
                    notes?.onOpen?.invoke(hit)
                }
            }
            // Reading mode: hold on text to select it, then drag to stretch the selection.
            .pointerInput(pageWidth) {
                if (pageWidth <= 0f) return@pointerInput
                val perPixel = pageWidth / this.size.width.coerceAtLeast(1)
                var anchor = PagePoint(0f, 0f)
                var on = false
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        val hold = holdNow.value
                        on = hold != null && hold.active()
                        if (on) {
                            anchor = PagePoint(it.x * perPixel, it.y * perPixel)
                            hold?.onHold?.invoke(anchor)
                        }
                    },
                    onDrag = { change, _ ->
                        if (on) {
                            change.consume()
                            holdNow.value?.onExtend?.invoke(anchor, PagePoint(change.position.x * perPixel, change.position.y * perPixel))
                        }
                    },
                    onDragEnd = { on = false },
                    onDragCancel = { on = false },
                )
            }
            .pointerInput(edits?.gestures?.tool, pageWidth) {
                val active = gestures.value?.tool ?: return@pointerInput
                if (pageWidth <= 0f) return@pointerInput
                val perPixel = pageWidth / this.size.width.coerceAtLeast(1)
                fun point(o: Offset) = PagePoint(o.x * perPixel, o.y * perPixel)
                when (active) {
                    EditTool.DRAW -> detectDragGestures(
                        onDragStart = { live = listOf(StrokePoint(it.x * perPixel, it.y * perPixel)) },
                        onDrag = { change, _ -> change.consume(); live = live + StrokePoint(change.position.x * perPixel, change.position.y * perPixel) },
                        onDragEnd = { gestures.value?.onStroke?.invoke(live); live = emptyList() },
                        onDragCancel = { live = emptyList() },
                    )
                    // Hold on a word to select it, then drag without lifting to stretch the selection.
                    EditTool.MARKUP -> {
                        var anchor = PagePoint(0f, 0f)
                        detectDragGesturesAfterLongPress(
                            onDragStart = { anchor = point(it); gestures.value?.onLongPress?.invoke(anchor) },
                            onDrag = { change, _ -> change.consume(); gestures.value?.onExtend?.invoke(anchor, point(change.position)) },
                        )
                    }
                    else -> detectTapGestures(onTap = { gestures.value?.onTap?.invoke(point(it)) })
                }
            }
            .drawWithContent {
            drawContent()
            if (pageWidth > 0f) {
                // The app's own round marker over each note, as the original draws it.
                val scale = this.size.width / pageWidth
                notes?.spots?.forEach { note ->
                    val r = note.rect ?: return@forEach
                    val centre = Offset((r.x0 + r.x1) / 2f * scale, (r.y0 + r.y1) / 2f * scale)
                    val radius = 9.dp.toPx()
                    drawCircle(NOTE_SHADOW, radius, centre + Offset(-1.dp.toPx(), 1.5.dp.toPx()))
                    drawCircle(NOTE_MARK, radius, centre)
                    val bubble = Size(9.dp.toPx(), 6.5.dp.toPx())
                    val corner = Offset(centre.x - bubble.width / 2f, centre.y - bubble.height / 2f - 0.5.dp.toPx())
                    drawRoundRect(Color.White, corner, bubble, androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    drawPath(
                        androidx.compose.ui.graphics.Path().apply {
                            moveTo(corner.x + 1.5.dp.toPx(), corner.y + bubble.height - 0.5.dp.toPx())
                            lineTo(corner.x + 1.5.dp.toPx(), corner.y + bubble.height + 2.dp.toPx())
                            lineTo(corner.x + 4.dp.toPx(), corner.y + bubble.height - 0.5.dp.toPx())
                            close()
                        },
                        Color.White,
                    )
                }
            }
            if (pageWidth > 0f && edits != null) {
                val scale = this.size.width / pageWidth
                edits.fields.forEach { f ->
                    val corner = Offset(f.rect.x0 * scale, f.rect.y0 * scale)
                    val extent = Size((f.rect.x1 - f.rect.x0) * scale, (f.rect.y1 - f.rect.y0) * scale)
                    drawRect(FIELD_FILL, corner, extent)
                    drawRect(FIELD_EDGE, corner, extent, style = Stroke(1.dp.toPx()))
                }
                edits.selection?.rects?.forEach { r -> drawRect(selectionTint, Offset(r.x0 * scale, r.y0 * scale), Size((r.x1 - r.x0) * scale, (r.y1 - r.y0) * scale)) }
                drawStrokes(edits.ink + listOf(live), edits.inkColor, penPoints * scale, scale)
            }
            if (marks == null || pageWidth <= 0f) return@drawWithContent
            val scale = this.size.width / pageWidth
            marks.matches.forEachIndexed { index, match ->
                val isCurrent = index == marks.current
                if (!isCurrent && !marks.all) return@forEachIndexed
                val color = (if (isCurrent) PdfCraftColors.MatchCurrent else PdfCraftColors.Match).copy(alpha = 0.5f)
                match.rects.forEach { r -> drawRect(color, Offset(r.x0 * scale, r.y0 * scale), Size((r.x1 - r.x0) * scale, (r.y1 - r.y0) * scale)) }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        when (val shown = image) {
            is PageImage.Ready -> Image(shown.bitmap, stringResource(R.string.page_n, page + 1), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            is PageImage.Preview -> Image(shown.bitmap, stringResource(R.string.page_n, page + 1), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Low)
            PageImage.Failed -> Text(stringResource(R.string.reason_generic), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // A blank sheet with its number, instead of a spinner, while the first draw is made.
            null -> Box(Modifier.fillMaxSize().background(if (colors?.isDark == true) PdfCraftColors.NightPage else Color.White), contentAlignment = Alignment.Center) {
                Text((page + 1).toString(), color = Color(0x33000000).takeUnless { colors?.isDark == true } ?: Color(0x33FFFFFF), style = MaterialTheme.typography.headlineMedium)
            }
        }
        val chosen = edits?.selection
        val first = chosen?.rects?.firstOrNull()
        val last = chosen?.rects?.lastOrNull()
        if (edits != null && first != null && last != null && boxWidth > 0 && pageWidth > 0f) {
            val scale = boxWidth / pageWidth
            SelectionHandle(first.x0 * scale, first.y1 * scale) { at ->
                edits.gestures.onRange(PagePoint(at.x / scale, at.y / scale - (first.y1 - first.y0) / 2f), PagePoint(last.x1 - 1f, (last.y0 + last.y1) / 2f))
            }
            SelectionHandle(last.x1 * scale, last.y1 * scale) { at ->
                edits.gestures.onRange(PagePoint(first.x0 + 1f, (first.y0 + first.y1) / 2f), PagePoint(at.x / scale, at.y / scale - (last.y1 - last.y0) / 2f))
            }
        }
    }
}

/** A round handle hanging under one end of the selection; dragging it moves that end. */
@Composable
private fun BoxScope.SelectionHandle(x: Float, y: Float, onMoved: (Offset) -> Unit) {
    val anchor = rememberUpdatedState(Offset(x, y))
    val moved = rememberUpdatedState(onMoved)
    var dragged by remember { mutableStateOf<Offset?>(null) }
    val at = dragged ?: anchor.value
    val radius = 11.dp
    Box(
        Modifier.align(Alignment.TopStart).offset { IntOffset((at.x - radius.toPx()).roundToInt(), at.y.roundToInt()) }.size(radius * 2)
            .clip(CircleShape).background(MaterialTheme.colorScheme.primary).border(4.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragged = anchor.value },
                    onDrag = { change, delta ->
                        change.consume()
                        val next = (dragged ?: anchor.value) + delta
                        dragged = next
                        moved.value(next)
                    },
                    onDragEnd = { dragged = null },
                    onDragCancel = { dragged = null },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White)) }
}
