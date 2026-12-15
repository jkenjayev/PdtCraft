package uz.bellissimo.pdfcraft.ui.reader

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
    ToolSheet(onDismiss, stringResource(R.string.reading_title), stringResource(R.string.reading_sub)) {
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
fun GoToPageSheet(count: Int, current: Int, onGo: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("${current + 1}") }
    val page = text.toIntOrNull()?.takeIf { it in 1..count }
    ToolSheet(onDismiss, stringResource(R.string.m_goto)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = text,
                onValueChange = { new -> text = new.filter(Char::isDigit).take(6) },
                modifier = Modifier.width(150.dp),
                singleLine = true,
                isError = text.isNotEmpty() && page == null,
                textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { page?.let { onGo(it - 1) } }),
            )
            Text(stringResource(R.string.of_pages, count), Modifier.padding(start = 12.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { text = "1" }) { Text(stringResource(R.string.first)) }
            TextButton(onClick = { text = "$count" }) { Text(stringResource(R.string.last)) }
        }
        Button(onClick = { page?.let { onGo(it - 1) } }, Modifier.fillMaxWidth(), enabled = page != null) { Text(stringResource(R.string.go)) }
    }
}

/** "Document info" for a PDF: name, pages, size, and the size of the page being read. */
@Composable
fun PdfInfoSheet(document: LoadedDocument, pageCount: Int, page: Int, pageSize: PageSize?, onDismiss: () -> Unit) {
    ToolSheet(onDismiss, stringResource(R.string.info_title)) {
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
