package uz.bellissimo.pdfcraft.ui.tools

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.filled.Warning
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.PageArrangement
import uz.bellissimo.pdfcraft.domain.PageSlot
import uz.bellissimo.pdfcraft.domain.SplitPlan
import uz.bellissimo.pdfcraft.engine.PagePlan
import uz.bellissimo.pdfcraft.ui.home.DragController
import uz.bellissimo.pdfcraft.ui.home.dragSource
import uz.bellissimo.pdfcraft.ui.home.dropTarget

private const val GRID_COLUMNS = 3

/** The plain white bar the page tools share: back, a large title, and one action on the right. */
@Composable
fun ToolTopBar(title: String, onBack: () -> Unit, compact: Boolean = false, action: @Composable () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 8.dp, top = if (compact) 8.dp else 12.dp, bottom = if (compact) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(title, Modifier.weight(1f).padding(start = if (compact) 4.dp else 8.dp), style = if (compact) MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp) else MaterialTheme.typography.headlineSmall, maxLines = 1)
            action()
        }
    }
}

/** A small card in the middle of the screen while files are being written. */
@Composable
fun BusyDialog(message: String) {
    Dialog(onDismissRequest = {}) {
        Surface(shape = RoundedCornerShape(24.dp)) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                Text(message, Modifier.padding(start = 16.dp))
            }
        }
    }
}

private fun plan(slots: List<PageSlot>) = slots.map { PagePlan(it.source, it.turn) }

/**
 * Organize pages: select, reorder (buttons or hold and drag), turn, duplicate, delete, extract.
 * Nothing touches the document until Apply. [thumb] draws page `source` of the open document.
 */
@Composable
fun OrganizeScreen(pageCount: Int, onBack: () -> Unit, onApply: (List<PagePlan>) -> Unit, onExtract: (List<PagePlan>) -> Unit, thumb: @Composable (Int) -> Unit) {
    val context = LocalContext.current
    var pages by remember { mutableStateOf(PageArrangement.of(pageCount)) }
    var confirmLeave by remember { mutableStateOf(false) }
    val drag = remember { DragController<Int>() }
    val leave = { if (pages.changed) confirmLeave = true else onBack() }
    BackHandler(onBack = leave)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ToolTopBar(stringResource(R.string.organize_title), leave) {
            TextButton(onClick = { onApply(plan(pages.slots)) }, enabled = pages.changed) {
                Text(stringResource(R.string.apply_changes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        val some = pages.selected.isNotEmpty()
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (some) stringResource(R.string.n_of_m_selected, pages.selected.size, pages.count) else stringResource(R.string.pages_tap_to_select, pages.count),
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal,
            )
            TextButton(onClick = { pages = pages.allSelected() }) { Text(stringResource(R.string.all), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            TextButton(onClick = { pages = pages.noneSelected() }, enabled = some) { Text(stringResource(R.string.none), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        }
        Text(stringResource(R.string.drag_to_reorder), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyVerticalGrid(
            GridCells.Fixed(GRID_COLUMNS), Modifier.weight(1f).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(pages.slots, key = { _, slot -> slot.id }) { index, slot ->
                val chosen = slot.id in pages.selected
                val key = slot.id.toString()
                val shape = RoundedCornerShape(8.dp)
                val frame = when {
                    drag.item != null && drag.item != slot.id && drag.hovered == key -> Modifier.border(3.dp, MaterialTheme.colorScheme.tertiary, shape)
                    chosen -> Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
                    else -> Modifier
                }
                Column(
                    Modifier.semantics { selected = chosen }.alpha(if (drag.item == slot.id) 0.4f else 1f).dropTarget(drag, key)
                        .dragSource(drag, slot.id, onHeld = {}) { id, target ->
                            val from = pages.slots.indexOfFirst { it.id == id }
                            val to = pages.slots.indexOfFirst { it.id.toString() == target }
                            pages = pages.moved(from, to)
                        }
                        .clickable(onClickLabel = stringResource(R.string.page_n, index + 1)) { pages = pages.toggled(slot.id) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.81f).clip(shape).background(Color.White).then(frame), contentAlignment = Alignment.Center) {
                        val sideways = slot.turn % 180 != 0
                        Box(Modifier.padding(3.dp).rotate(slot.turn.toFloat()).scale(if (sideways) 0.78f else 1f), contentAlignment = Alignment.Center) { thumb(slot.source) }
                        if (chosen) {
                            Icon(
                                Icons.Default.Check, null,
                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(2.dp), tint = Color.White,
                            )
                        }
                    }
                    Text(if (slot.turn == 0) "${index + 1}" else "${index + 1} · ${slot.turn}°", Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
            // Every action fits on screen as an icon; long-press names it.
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                @Composable
                fun tool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, danger: Boolean = false, onClick: () -> Unit) {
                    val name = stringResource(label).trim('◀', '▶', '↺', '↻', ' ')
                    val tint = when {
                        !some -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        danger -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                            enabled = some, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = name,
                            onLongClick = { Toast.makeText(context, name, Toast.LENGTH_SHORT).show() }, onClick = onClick,
                        ).semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, null, tint = tint) }
                }
                tool(Icons.AutoMirrored.Filled.RotateLeft, R.string.rotate_left) { pages = pages.turned(clockwise = false) }
                tool(Icons.AutoMirrored.Filled.RotateRight, R.string.rotate_right) { pages = pages.turned(clockwise = true) }
                tool(Icons.AutoMirrored.Filled.KeyboardArrowLeft, R.string.earlier) { pages = pages.earlier() }
                tool(Icons.AutoMirrored.Filled.KeyboardArrowRight, R.string.later) { pages = pages.later() }
                tool(Icons.Default.ContentCopy, R.string.duplicate) { pages = pages.duplicated() }
                tool(Icons.Default.PostAdd, R.string.extract_to_file) { onExtract(plan(pages.selection())) }
                tool(Icons.Default.Delete, R.string.delete, danger = true) {
                    val next = pages.deleted()
                    if (next == null) Toast.makeText(context, R.string.keep_one_page, Toast.LENGTH_SHORT).show() else pages = next
                }
            }
        }
    }

    if (confirmLeave) {
        uz.bellissimo.pdfcraft.ui.components.TintedDialog(
            stringResource(R.string.discard_changes_q), onDismiss = { confirmLeave = false },
            confirm = stringResource(R.string.discard), onConfirm = { confirmLeave = false; onBack() },
            dismiss = stringResource(R.string.keep_editing), tone = uz.bellissimo.pdfcraft.ui.components.Tone.DANGER, icon = Icons.Default.Warning,
        ) { Text(stringResource(R.string.changes_unsaved), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Split document: every N pages or at chosen pages. [onSplit] gets the 1-based page ranges of the parts. */
@Composable
fun SplitScreen(name: String, pageCount: Int, onBack: () -> Unit, onSplit: (List<IntRange>) -> Unit) {
    var everyN by remember { mutableStateOf(true) }
    var perFile by remember { mutableStateOf("") }
    var starts by remember { mutableStateOf("") }
    val parts = if (everyN) SplitPlan.everyN(pageCount, perFile.toIntOrNull()) else SplitPlan.atPages(pageCount, starts)
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ToolTopBar(stringResource(R.string.split_title), onBack)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.split_has_pages, name, pageCount), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChip(stringResource(R.string.every_n), everyN) { everyN = true }
                ModeChip(stringResource(R.string.at_chosen), !everyN) { everyN = false }
            }
            if (everyN) {
                OutlinedTextField(
                    perFile, { text -> perFile = text.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(0.72f), singleLine = true,
                    label = { Text(stringResource(R.string.pages_per_file)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            } else {
                OutlinedTextField(
                    starts, { text -> starts = text.filter { it.isDigit() || it == ',' || it == ' ' }.take(400) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.starts_at)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Text(
                if (parts.isEmpty()) stringResource(R.string.split_one_piece) else stringResource(R.string.split_n_files, parts.size, SplitPlan.describe(parts)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { onSplit(parts) }, enabled = parts.isNotEmpty()) { Text(stringResource(R.string.choose_folder_split), fontWeight = FontWeight.Bold) }
            Text(stringResource(R.string.split_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        label,
        Modifier.clip(shape).then(if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        fontWeight = FontWeight.SemiBold,
    )
}
