package uz.bellissimo.pdfcraft.ui.reader

import androidx.compose.material.icons.filled.TextFields
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import uz.bellissimo.pdfcraft.domain.ReflowSearch
import uz.bellissimo.pdfcraft.domain.SearchHit
import uz.bellissimo.pdfcraft.domain.SearchResults
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.ReadingProgress
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.formats.Block
import uz.bellissimo.pdfcraft.formats.ReflowDocument
import uz.bellissimo.pdfcraft.formats.Span
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors

/** Longest side an embedded picture is decoded to; larger ones are sampled down. */
private const val MAX_IMAGE_SIDE = 1600

/** Decodes an embedded picture without loading more pixels than the screen can show. */
internal fun decodeImage(bytes: ByteArray): ImageBitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > MAX_IMAGE_SIDE || bounds.outHeight / sample > MAX_IMAGE_SIDE) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
} catch (_: OutOfMemoryError) {
    null
} catch (_: RuntimeException) {
    null
}

/** Width over height of an embedded picture, read from its header only (cheap), or null. */
internal fun imageAspect(bytes: ByteArray): Float? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth > 0 && bounds.outHeight > 0) bounds.outWidth.toFloat() / bounds.outHeight else null
} catch (_: RuntimeException) {
    null
}

/**
 * An embedded picture decoded off the main thread when it scrolls into view. Its space is kept
 * from the start (from the picture's own shape), so the text does not jump when it appears.
 */
@Composable
internal fun LazyPicture(bytes: ByteArray, modifier: Modifier, placeholder: Color, missing: @Composable () -> Unit) {
    val aspect = remember(bytes) { imageAspect(bytes) }
    if (aspect == null) {
        missing()
        return
    }
    var bitmap by remember(bytes) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(bytes) { bitmap = withContext(Dispatchers.Default) { decodeImage(bytes) } }
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.aspectRatio(aspect.coerceIn(0.1f, 10f)).clip(shape).background(placeholder)) {
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}

/** What search found in one block: the ranges to mark, and which of them the reader stands on. */
internal class BlockMarks(val ranges: List<IntRange>, val current: IntRange?)

private fun AnnotatedString.Builder.mark(marks: BlockMarks?, length: Int) {
    marks?.ranges?.forEach { range ->
        if (range.first < 0 || range.last >= length) return@forEach
        val color = if (range == marks.current) PdfCraftColors.MatchCurrent.copy(alpha = 0.7f) else PdfCraftColors.Match.copy(alpha = 0.55f)
        addStyle(SpanStyle(background = color), range.first, range.last + 1)
    }
}

internal fun List<Span>.styled(marks: BlockMarks? = null): AnnotatedString = buildAnnotatedString {
    for (span in this@styled) {
        val style = SpanStyle(
            fontWeight = if (span.bold) FontWeight.Bold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            fontFamily = if (span.code) FontFamily.Monospace else null,
        )
        withStyle(style) { append(span.text) }
    }
    mark(marks, length)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReflowReader(
    name: String,
    document: ReflowDocument,
    startPosition: Int,
    dark: Boolean,
    textScale: Float,
    onBack: () -> Unit,
    onPosition: (Int) -> Unit,
    onTextScale: (Float) -> Unit,
    commonActions: List<ToolAction>,
    tabsChip: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val count = document.blocks.size
    val listState = rememberLazyListState(startPosition.coerceIn(0, (count - 1).coerceAtLeast(0)))
    val current by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    var sizing by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var standing by remember { mutableStateOf(SearchResults.NONE) }
    val searchable = remember(document) { document.searchable }
    val hits = remember(searchable, query, searching) { if (searching) ReflowSearch.find(searchable, query) else emptyList() }
    LaunchedEffect(hits) { standing = ReflowSearch.startAt(hits, listState.firstVisibleItemIndex) }
    val hit = hits.getOrNull(standing)
    LaunchedEffect(hit) { if (hit != null) listState.animateScrollToItem(hit.block) }
    val marksByBlock = remember(hits, hit) {
        hits.filter { it.range != null }.groupBy { it.block }.mapValues { (block, found) -> BlockMarks(found.map { it.range!! }, hit?.takeIf { it.block == block }?.range) }
    }
    BackHandler(enabled = searching) { searching = false }
    val ink = if (dark) PdfCraftColors.NightInk else PdfCraftColors.Ink

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.distinctUntilChanged().collect(onPosition)
    }

    val copyAll = ToolAction(androidx.compose.material.icons.Icons.Default.ContentCopy, stringResource(R.string.m_copy_all)) {
        val text = document.plainText
        val message = if (text.isBlank()) R.string.no_text_here else {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(name, text))
            R.string.text_copied
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // Scrolling on through the text folds the title bar away; scrolling back brings it back.
    var barHidden by remember { mutableStateOf(false) }
    val hideOnScroll = rememberHideOnScroll(enabled = !searching) { barHidden = it }
    ReaderBackground(dark) {
        Column(Modifier.fillMaxSize().nestedScroll(hideOnScroll)) {
            if (searching) {
                SearchBar(
                    query, onQuery = { query = it }, caseSensitive = false, onCase = {},
                    results = SearchResults(hits.mapIndexed { index, found -> SearchHit(found.block, index) }, standing, capped = hits.size >= SearchResults.MAX_HITS),
                    highlightAll = true, onHighlightAll = {},
                    onPrevious = { if (hits.isNotEmpty()) standing = Math.floorMod(standing - 1, hits.size) },
                    onNext = { if (hits.isNotEmpty()) standing = Math.floorMod(standing + 1, hits.size) },
                    onClose = { searching = false }, pdfOptions = false,
                )
            } else {
                CollapsingTopBar(!barHidden) {
                    ReaderTopBar(name, stringResource(R.string.percent_read, ReadingProgress.percent(current, count)), onBack, listOf(copyAll) + commonActions) {
                        tabsChip()
                        IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, stringResource(R.string.search)) }
                        TextSizeButton { sizing = true }
                    }
                }
            }
            if (document.blocks.isEmpty()) {
                Text(stringResource(R.string.reader_empty), Modifier.padding(24.dp), color = ink)
            }
            Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(document.blocks) { index, block -> BlockView(block, textScale, ink, marksByBlock[index]) }
                }
                ReaderScrollbar(listState)
            }
        }
    }

    if (sizing) TextSizeSheet(textScale, onTextScale, onDismiss = { sizing = false })
}

/** The bold "T" of the top bar. */
@Composable
internal fun TextSizeButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Default.Title, stringResource(R.string.text_size)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TextSizeSheet(textScale: Float, onTextScale: (Float) -> Unit, onDismiss: () -> Unit) {
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(onDismiss, stringResource(R.string.text_size), icon = Icons.Default.TextFields) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("A", fontSize = 14.sp)
                Slider(textScale, onValueChange = onTextScale, valueRange = Settings.MIN_TEXT_SCALE..Settings.MAX_TEXT_SCALE, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Text("A", fontSize = 24.sp)
            }
            androidx.compose.material3.OutlinedButton(onClick = { onTextScale(1f) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.reset)) }
        }
    }
}

@Composable
private fun BlockView(block: Block, scale: Float, ink: Color, marks: BlockMarks?) {
    // Sizes measured on the original: 16sp text on 24sp lines, 28sp and 23sp headings.
    val body = (16 * scale).sp
    val gap = Modifier.padding(vertical = 4.dp)
    when (block) {
        is Block.Heading -> {
            val size = when (block.level) { 1 -> 28; 2 -> 23; 3 -> 20; else -> 18 }
            Text(block.spans.styled(marks), gap.padding(top = 16.dp, bottom = 2.dp), color = ink, fontSize = (size * scale).sp, lineHeight = (size * scale * 1.25f).sp, fontWeight = FontWeight.Bold)
        }
        is Block.Paragraph -> Text(block.spans.styled(marks), gap, color = ink, fontSize = body, lineHeight = body * 1.5f, letterSpacing = 0.5.sp)
        is Block.ListItem -> Row(gap) {
            Text(block.marker, Modifier.width((28 * scale).dp), color = ink, fontSize = body)
            Text(block.spans.styled(marks), color = ink, fontSize = body, lineHeight = body * 1.5f, letterSpacing = 0.5.sp)
        }
        is Block.Quote -> Text(
            block.spans.styled(marks),
            gap.fillMaxWidth().border(0.dp, Color.Transparent).background(ink.copy(alpha = 0.06f), RoundedCornerShape(8.dp)).padding(12.dp),
            color = ink, fontSize = body, fontStyle = FontStyle.Italic,
        )
        is Block.Code -> Text(
            buildAnnotatedString { append(block.text); mark(marks, length) },
            gap.fillMaxWidth().background(ink.copy(alpha = 0.06f), RoundedCornerShape(8.dp)).horizontalScroll(rememberScrollState()).padding(12.dp),
            color = ink, fontSize = body * 0.9f, fontFamily = FontFamily.Monospace,
        )
        is Block.Image -> {
            LazyPicture(block.bytes, gap.fillMaxWidth(), ink.copy(alpha = 0.06f)) {
                Text(stringResource(R.string.reader_image), gap, color = ink.copy(alpha = 0.6f), fontSize = body)
            }
        }
        Block.MissingImage -> Text(stringResource(R.string.reader_image), gap, color = ink.copy(alpha = 0.6f), fontSize = body)
        is Block.Table -> TableView(block.rows, scale, ink, gap)
        Block.Divider -> HorizontalDivider(Modifier.padding(vertical = 14.dp), color = ink.copy(alpha = 0.2f))
    }
}

@Composable
internal fun TableView(rows: List<List<String>>, scale: Float, ink: Color, modifier: Modifier = Modifier) {
    val columns = rows.maxOfOrNull { it.size } ?: return
    Column(modifier.horizontalScroll(rememberScrollState()).border(1.dp, ink.copy(alpha = 0.25f), RoundedCornerShape(4.dp))) {
        rows.forEach { row ->
            Row {
                for (c in 0 until columns) {
                    Text(
                        row.getOrElse(c) { "" },
                        Modifier.width((110 * scale).dp).border(0.5.dp, ink.copy(alpha = 0.25f)).padding(horizontal = 8.dp, vertical = 8.dp),
                        color = ink,
                        fontSize = (15 * scale).sp,
                    )
                }
            }
        }
    }
}
