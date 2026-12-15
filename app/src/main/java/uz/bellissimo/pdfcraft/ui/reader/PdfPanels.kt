package uz.bellissimo.pdfcraft.ui.reader

import uz.bellissimo.pdfcraft.domain.QuickKind
import uz.bellissimo.pdfcraft.domain.PageJump
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.data.LoadedDocument
import uz.bellissimo.pdfcraft.domain.ReadingColors
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.engine.OutlineEntry
import uz.bellissimo.pdfcraft.engine.PageSize
import kotlin.math.roundToInt

/** Thumbnails of every page, three to a row; a tap jumps there. [thumb] draws one page. */
@Composable
fun PagesSheet(count: Int, current: Int, onPage: (Int) -> Unit, onDismiss: () -> Unit, thumb: @Composable (Int) -> Unit) {
    ToolSheet(onDismiss) {
        val state = rememberLazyGridState((current - current % 3).coerceAtLeast(0))
        LazyVerticalGrid(
            GridCells.Fixed(3), state = state, modifier = Modifier.heightIn(max = 560.dp),
            contentPadding = PaddingValues(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(count, key = { it }) { page ->
                Column(Modifier.clickable(onClickLabel = stringResource(R.string.page_n, page + 1)) { onPage(page) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(if (page == current) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface) else Modifier) { thumb(page) }
                    Text("${page + 1}", Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** "Contents" (the document's own outline) and "Bookmarks" (the reader's own marks). */
@Composable
fun ContentsSheet(outline: List<OutlineEntry>, bookmarks: List<Int>, pageCount: Int, onPage: (Int) -> Unit, onRemoveBookmark: (Int) -> Unit, onDismiss: () -> Unit) {
    var showBookmarks by remember { mutableStateOf(false) }
    ToolSheet(onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showBookmarks, onClick = { showBookmarks = false }, label = { Text(stringResource(R.string.tab_contents)) })
            FilterChip(selected = showBookmarks, onClick = { showBookmarks = true }, label = { Text(stringResource(R.string.tab_bookmarks, bookmarks.size)) })
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.heightIn(max = 520.dp)) {
            if (showBookmarks) {
                if (bookmarks.isEmpty()) item { EmptyNote(stringResource(R.string.bookmarks_empty)) }
                items(bookmarks, key = { it }) { page ->
                    Row(Modifier.fillMaxWidth().clickable { onPage(page) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.page_n, page + 1), Modifier.weight(1f))
                        IconButton(onClick = { onRemoveBookmark(page) }) { Icon(Icons.Default.Delete, stringResource(R.string.bookmark_remove_here, page + 1)) }
                    }
                }
            } else {
                if (outline.isEmpty()) item { EmptyNote(stringResource(R.string.contents_empty)) }
                items(outline.size) { index ->
                    val entry = outline[index]
                    val target = entry.page?.takeIf { it in 0 until pageCount }
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = target != null) { target?.let(onPage) }
                            .padding(start = (16 * entry.depth.coerceAtMost(6)).dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(entry.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (target != null) Text("${target + 1}", Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** Colour pairs offered for "Custom colors": 0xRRGGBB. */
private val Swatches = listOf(0x000000, 0x1B1C22, 0x3B2F2F, 0x0B3D2E, 0x0B2545, 0xFFFFFF, 0xF4ECD8, 0xFFEB3B, 0x8BC34A, 0x90CAF9)

@Composable
fun ColorsSheet(settings: Settings, onSettings: ((Settings) -> Settings) -> Unit, onDismiss: () -> Unit) {
    val modes = listOf(
        ReadingColors.ORIGINAL to R.string.reading_off,
        ReadingColors.NIGHT to R.string.reading_night,
        ReadingColors.YELLOW_ON_BLACK to R.string.reading_yellow,
        ReadingColors.GREEN_ON_BLACK to R.string.reading_green,
        ReadingColors.CUSTOM to R.string.reading_custom,
    )
    ToolSheet(onDismiss, stringResource(R.string.reading_title), stringResource(R.string.reading_sub), icon = Icons.Default.Palette) {
        modes.forEach { (mode, label) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.RadioButton) { onSettings { it.copy(readingColors = mode) } }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = settings.readingColors == mode, onClick = null, Modifier.padding(12.dp))
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (settings.readingColors == ReadingColors.CUSTOM) {
            SwatchRow(stringResource(R.string.custom_text), settings.customText) { color -> onSettings { it.copy(customText = color) } }
            SwatchRow(stringResource(R.string.custom_page), settings.customPage) { color -> onSettings { it.copy(customPage = color) } }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        ShadeSlider(stringResource(R.string.dim_screen), settings.dimPercent) { value -> onSettings { it.copy(dimPercent = value) } }
        ShadeSlider(stringResource(R.string.warm_screen), settings.warmPercent) { value -> onSettings { it.copy(warmPercent = value) } }
    }
}

@Composable
private fun SwatchRow(label: String, selected: Int, onPick: (Int) -> Unit) {
    Text(label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Swatches.forEach { rgb ->
            val ring = if (rgb == selected and 0xFFFFFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(Color(0xFF000000 or rgb.toLong())).border(if (rgb == selected and 0xFFFFFF) 3.dp else 1.dp, ring, CircleShape)
                    .clickable(onClickLabel = label) { onPick(rgb) },
            )
        }
    }
}

@Composable
private fun ShadeSlider(label: String, percent: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.percent_read, percent), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    }
    Slider(value = percent.toFloat(), onValueChange = { onChange(it.roundToInt()) }, valueRange = 0f..Settings.MAX_SHADE.toFloat())
}

@Composable
fun GoToPageSheet(
    count: Int, current: Int, onGo: (Int) -> Unit, onDismiss: () -> Unit,
    outline: List<uz.bellissimo.pdfcraft.engine.OutlineEntry> = emptyList(), bookmarks: Collection<Int> = emptyList(),
    thumb: (@Composable (Int) -> Unit)? = null,
) {
    val last = (count - 1).coerceAtLeast(0)
    // One chosen page (0-based); the strip, the slider, the field and the chips all follow it.
    var chosen by remember { mutableIntStateOf(current.coerceIn(0, last)) }
    var text by remember { mutableStateOf("${chosen + 1}") }
    val typed = text.toIntOrNull()?.takeIf { it in 1..count }
    val strip = rememberLazyListState(initialFirstVisibleItemIndex = chosen)
    val scope = rememberCoroutineScope()
    fun choose(page: Int, scroll: Boolean = true, animate: Boolean = true) {
        chosen = page.coerceIn(0, last)
        text = "${chosen + 1}"
        if (scroll) scope.launch { if (animate) strip.animateScrollToItem(chosen) else strip.scrollToItem(chosen) }
    }
    val centred by remember {
        derivedStateOf {
            val info = strip.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - middle) }?.index ?: strip.firstVisibleItemIndex
        }
    }
    // Swiping the strip chooses the page that comes to rest in the middle.
    LaunchedEffect(strip) {
        snapshotFlow { centred to strip.isScrollInProgress }.collect { (index, moving) -> if (moving && index != chosen) choose(index, scroll = false) }
    }
    val chapter = remember(outline, chosen) { PageJump.chapterOf(outline, chosen)?.title }
    ToolSheet(onDismiss, stringResource(R.string.m_goto), stringResource(R.string.goto_hint), icon = Icons.Default.Numbers, fullHeight = thumb != null) {
        // Where the chosen page is: its number, and its chapter when the file has contents.
        Text(
            stringResource(R.string.page_of, chosen + 1, count), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        )
        Text(
            chapter ?: " ", Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        if (thumb != null && count > 0) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = (maxWidth - STRIP_ITEM) / 2
                LazyRow(
                    state = strip, flingBehavior = rememberSnapFlingBehavior(strip),
                    contentPadding = PaddingValues(horizontal = side.coerceAtLeast(0.dp)),
                    horizontalArrangement = Arrangement.spacedBy(STRIP_GAP),
                    modifier = Modifier.fillMaxWidth().height(STRIP_HEIGHT),
                ) {
                    items(count, key = { it }) { index ->
                        val on = index == chosen
                        val scale by animateFloatAsState(if (on) 1f else 0.84f, label = "thumb")
                        Column(
                            Modifier.width(STRIP_ITEM).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (on) 1f else 0.8f }
                                .clickable(onClickLabel = stringResource(R.string.page_n, index + 1)) { if (on) onGo(index) else choose(index) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp))
                                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.TopCenter,
                            ) { thumb(index) }
                            Text("${index + 1}", Modifier.padding(top = 4.dp), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        // The slider crosses a long book in one move; the strip is for the pages around it.
        if (count > 1) {
            Slider(
                value = chosen.toFloat(), onValueChange = { choose(it.roundToInt(), animate = false) },
                valueRange = 0f..last.toFloat(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        // Quick jumps: start, where you were reading, end, and the bookmarks.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageJump.quickPages(count, current, bookmarks).forEach { quick ->
                val label = when (quick.kind) {
                    QuickKind.START -> stringResource(R.string.first)
                    QuickKind.HERE -> stringResource(R.string.goto_here, quick.page + 1)
                    QuickKind.END -> stringResource(R.string.last)
                    QuickKind.BOOKMARK -> "${quick.page + 1}"
                }
                FilterChip(
                    selected = quick.page == chosen, onClick = { choose(quick.page) }, label = { Text(label) },
                    leadingIcon = if (quick.kind == QuickKind.BOOKMARK) ({ Icon(Icons.Default.Bookmark, null, Modifier.size(16.dp)) }) else null,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        // Type a number and Go, on one line.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { new ->
                    text = new.filter(Char::isDigit).take(6)
                    text.toIntOrNull()?.takeIf { it in 1..count }?.let { n -> chosen = n - 1; scope.launch { strip.animateScrollToItem(n - 1) } }
                },
                modifier = Modifier.width(120.dp),
                singleLine = true,
                isError = text.isNotEmpty() && typed == null,
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { typed?.let { onGo(it - 1) } }),
            )
            Text(stringResource(R.string.of_pages, count), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { typed?.let { onGo(it - 1) } }, enabled = typed != null, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.go), fontWeight = FontWeight.Bold) }
        }
    }
}

private val STRIP_ITEM = 96.dp
private val STRIP_GAP = 4.dp
private val STRIP_HEIGHT = 168.dp

/** "Document info" for a PDF: name, pages, size, and the size of the page being read. */
@Composable
fun PdfInfoSheet(document: LoadedDocument, pageCount: Int, page: Int, pageSize: PageSize?, onDismiss: () -> Unit) {
    ToolSheet(onDismiss, stringResource(R.string.info_title), icon = Icons.Default.Info) {
        InfoRow(stringResource(R.string.info_name), document.name)
        InfoRow(stringResource(R.string.pages), "$pageCount")
        InfoRow(stringResource(R.string.info_size), sizeText(document.sizeBytes))
        if (pageSize != null) InfoRow(stringResource(R.string.page_n, page + 1), "${pageSize.width.roundToInt()} × ${pageSize.height.roundToInt()} pt")
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, Modifier.padding(end = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End)
    }
}
