package uz.bellissimo.pdfcraft.ui.reader

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.ReadingProgress
import uz.bellissimo.pdfcraft.formats.CellRef
import uz.bellissimo.pdfcraft.formats.Sheet
import uz.bellissimo.pdfcraft.formats.Workbook
import uz.bellissimo.pdfcraft.formats.XlsxParser
import uz.bellissimo.pdfcraft.formats.columnLabel
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors

@Composable
fun SheetReader(
    name: String,
    workbook: Workbook,
    dark: Boolean,
    textScale: Float,
    onBack: () -> Unit,
    onPosition: (Int) -> Unit,
    onTextScale: (Float) -> Unit,
    commonActions: List<ToolAction>,
    tabsChip: @Composable () -> Unit = {},
) {
    var sizing by remember { mutableStateOf(false) }
    if (sizing) TextSizeSheet(textScale, onTextScale, onDismiss = { sizing = false })
    var selected by remember { mutableIntStateOf(0) }
    val sheet = workbook.sheets.getOrNull(selected) ?: return
    val ink = if (dark) PdfCraftColors.NightInk else PdfCraftColors.Ink
    var firstRow by remember { mutableIntStateOf(0) }
    var cell by remember { mutableStateOf<CellRef?>(null) }
    cell?.let { shown -> CellSheet(shown, onDismiss = { cell = null }) }

    // Scrolling down the rows folds the title bar away; scrolling back up brings it back.
    var barHidden by remember { mutableStateOf(false) }
    val hideOnScroll = rememberHideOnScroll(enabled = true) { barHidden = it }
    ReaderBackground(dark) {
        Column(Modifier.fillMaxSize().nestedScroll(hideOnScroll)) {
            CollapsingTopBar(!barHidden) {
                ReaderTopBar(name, stringResource(R.string.percent_read, ReadingProgress.percent(firstRow, sheet.rows.size)), onBack, commonActions) { tabsChip(); TextSizeButton { sizing = true } }
            }
            if (workbook.sheets.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    workbook.sheets.forEachIndexed { index, s -> SheetChip(s.name, index == selected, ink) { selected = index } }
                }
            }
            key(selected) {
                SheetGrid(sheet, textScale, ink, onCell = { cell = it }, onFirstRow = { row ->
                    firstRow = row
                    if (selected == 0) onPosition(row)
                })
            }
        }
    }
}

/** One sheet name above the grid; the sheet being shown is filled. */
@Composable
private fun SheetChip(name: String, selected: Boolean, ink: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.height(32.dp).clip(shape)
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier.border(1.dp, ink.copy(alpha = 0.3f), shape))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(name, maxLines = 1, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = if (selected) PdfCraftColors.Ink else ink.copy(alpha = 0.75f)) }
}

/** Rows looked at to size a column; the rest follow the width those gave. */
private const val WIDTH_SAMPLE_ROWS = 200

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SheetGrid(sheet: Sheet, scale: Float, ink: Color, onCell: (CellRef) -> Unit, onFirstRow: (Int) -> Unit) {
    val listState = rememberLazyListState()
    val columns = sheet.columnCount
    val dark = ink == PdfCraftColors.NightInk
    val line = if (dark) ink.copy(alpha = 0.25f) else Color(0xFFC9D2E3)
    val head = if (dark) Color(0xFF1E2026) else Color(0xFFE2E8F3)
    val gutter = (46 * scale).dp
    val rowHeight = (36 * scale).dp
    val size = (16 * scale).sp
    val small = (13 * scale).sp
    // Picture bytes only; each is decoded off the main thread when it scrolls into view.
    val images = sheet.images
    // A column is as wide as its longest sampled text, within sensible limits.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = remember(sheet, scale) {
        (0 until columns).map { c ->
            val longest = sheet.rows.asSequence().take(WIDTH_SAMPLE_ROWS).map { it.getOrElse(c) { "" } }.maxByOrNull { it.length }.orEmpty().take(60)
            val text = with(density) { measurer.measure(longest, TextStyle(fontSize = size), maxLines = 1).size.width.toDp() }
            (text + 52.dp * scale).coerceIn(76.dp * scale, 240.dp * scale)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.distinctUntilChanged().collect(onFirstRow)
    }
    if (sheet.rows.isEmpty() && images.isEmpty()) {
        Text(stringResource(R.string.sheet_empty), Modifier.padding(24.dp), color = ink)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
        val pictureWidth = (maxWidth - 35.dp).coerceAtLeast(120.dp)
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            LazyColumn(state = listState) {
                if (columns > 0) {
                    stickyHeader {
                        Row(Modifier.height(rowHeight).background(head)) {
                            Box(Modifier.width(gutter).fillMaxHeight().border(0.5.dp, line))
                            for (c in 0 until columns) {
                                Box(Modifier.width(widths[c]).fillMaxHeight().border(0.5.dp, line).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                                    Text(columnLabel(c), color = ink.copy(alpha = 0.75f), fontSize = small, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                itemsIndexed(sheet.rows) { index, row ->
                    Row(Modifier.height(rowHeight)) {
                        Box(Modifier.width(gutter).fillMaxHeight().background(head).border(0.5.dp, line).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text("${index + 1}", color = ink.copy(alpha = 0.6f), fontSize = small)
                        }
                        for (c in 0 until columns) {
                            val ref = CellRef.of(index, c, row.getOrElse(c) { "" })
                            // Only a cell with something in it opens; an empty one does nothing, as in the original.
                            val tap = if (ref != null) Modifier.clickable { onCell(ref) } else Modifier
                            Box(Modifier.width(widths[c]).fillMaxHeight().border(0.5.dp, line).then(tap).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                                Text(row.getOrElse(c) { "" }, color = ink, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (sheet.truncated) {
                    item { Text(stringResource(R.string.sheet_truncated, XlsxParser.MAX_ROWS), Modifier.padding(12.dp), color = ink.copy(alpha = 0.7f)) }
                }
                itemsIndexed(images) { _, bytes ->
                    LazyPicture(bytes, Modifier.padding(start = 8.dp, top = 6.dp).width(pictureWidth), ink.copy(alpha = 0.06f)) {}
                }
            }
        }
        // Outside the sideways scroll, so it stays on the screen's edge.
        ReaderScrollbar(listState, PaddingValues(top = rowHeight))
    }
}

/** "Cell A2": everything a cell holds, which the grid may have cut short, and a button to copy it. */
@Composable
private fun CellSheet(cell: CellRef, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    ToolSheet(onDismiss, stringResource(R.string.cell_title, cell.label), icon = Icons.Default.GridOn) {
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(
                cell.text,
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        androidx.compose.material3.OutlinedButton(
            onClick = {
                context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(cell.label, cell.text))
                onDismiss()
            },
            Modifier.fillMaxWidth().padding(top = 16.dp).height(40.dp),
        ) { Text(stringResource(R.string.copy), fontWeight = FontWeight.Bold) }
    }
}
