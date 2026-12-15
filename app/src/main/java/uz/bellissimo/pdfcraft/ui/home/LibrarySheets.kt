package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.Folder
import uz.bellissimo.pdfcraft.domain.LabelColors
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.Tag
import uz.bellissimo.pdfcraft.ui.reader.ToolSheet
import kotlin.math.roundToInt

private val EditBlue = Color(0xFF4C8DF6)
private val DeleteRed = Color(0xFFB3261E)

/** One line of a sheet: something at the start, a label, optionally something at the end. */
@Composable
private fun SheetRow(label: String, onClick: () -> Unit, leading: @Composable () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { leading() }
        Text(label, Modifier.weight(1f).padding(start = 18.dp), style = MaterialTheme.typography.titleMedium)
        trailing()
    }
}

@Composable
private fun RowIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) = Icon(icon, null, Modifier.size(26.dp), tint = tint)

@Composable
private fun Dot(rgb: Int) = Box(Modifier.size(26.dp).clip(CircleShape).background(labelColor(rgb)))

@Composable
private fun Tick() = Icon(Icons.Default.Check, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)

/** What holding a file offers. */
@Composable
fun FileMenuSheet(file: RecentFile, inFolder: Boolean, onStar: () -> Unit, onMove: () -> Unit, onTakeOut: () -> Unit, onTags: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    ToolSheet(onDismiss, file.name) {
        SheetRow(stringResource(if (file.starred) R.string.unfavorite else R.string.favorite), onStar, { RowIcon(if (file.starred) Icons.Default.Star else Icons.Default.StarBorder) })
        SheetRow(stringResource(R.string.file_move), onMove, { RowIcon(Icons.Outlined.Folder) })
        if (inFolder) SheetRow(stringResource(R.string.file_take_out), onTakeOut, { RowIcon(Icons.Outlined.FolderOff) })
        SheetRow(stringResource(R.string.tags_title), onTags, { RowIcon(Icons.Default.BookmarkBorder) })
        SheetRow(stringResource(R.string.remove_recent), onRemove, { RowIcon(Icons.Default.Close) })
    }
}

/** "Move to folder": the main list, every folder, and a way to make a new one. */
@Composable
fun MoveSheet(file: RecentFile, library: Library, onMove: (String?) -> Unit, onNewFolder: () -> Unit, onDismiss: () -> Unit) {
    val current = library.folder(file.uri)?.id
    ToolSheet(onDismiss, stringResource(R.string.file_move), file.name) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            SheetRow(stringResource(R.string.move_main), { onMove(null) }, {}, { if (current == null) Tick() })
            library.folders.forEach { folder ->
                SheetRow(folder.name, { onMove(folder.id) }, { Dot(folder.color) }, { if (current == folder.id) Tick() })
            }
        }
        SheetRow(stringResource(R.string.folder_new), onNewFolder, { RowIcon(Icons.Default.CreateNewFolder) })
    }
}

/** A square button that a swipe or the three dots reveal. */
@Composable
private fun RevealedButton(icon: ImageVector, label: String, color: Color, last: Boolean, onClick: () -> Unit) {
    val shape = if (last) RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp) else RoundedCornerShape(0.dp)
    Box(Modifier.size(60.dp, 46.dp).clip(shape).background(color).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White)
    }
}

@Composable
private fun TagRow(tag: Tag, chosen: Boolean, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var revealed by remember(tag.id) { mutableStateOf(false) }
    var pulled by remember { mutableFloatStateOf(0f) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onToggle)
            .pointerInput(tag.id) {
                detectHorizontalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (pulled < -REVEAL_PULL) revealed = true else if (pulled > REVEAL_PULL) revealed = false },
                ) { change, by -> change.consume(); pulled += by }
            }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!revealed) Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { Dot(tag.color) }
        Text(tag.name, Modifier.weight(1f).padding(start = if (revealed) 0.dp else 18.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        if (chosen) Tick()
        if (revealed) {
            Spacer(Modifier.width(8.dp))
            RevealedButton(Icons.Default.Edit, stringResource(R.string.tag_edit), EditBlue, last = false, onClick = onEdit)
            RevealedButton(Icons.Default.Delete, stringResource(R.string.tag_delete), DeleteRed, last = true, onClick = onDelete)
        }
    }
}

private const val REVEAL_PULL = 60f

/** "Tags" for one file: tap a tag to put it on or take it off; swipe it left to edit or delete it. */
@Composable
fun TagsSheet(file: RecentFile, library: Library, onToggle: (Tag) -> Unit, onEdit: (Tag) -> Unit, onDelete: (Tag) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    val chosen = library.tagsOf[file.uri].orEmpty()
    ToolSheet(onDismiss, stringResource(R.string.tags_title), file.name) {
        if (library.tags.isEmpty()) {
            Text(stringResource(R.string.tags_empty), Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                library.tags.forEach { tag -> TagRow(tag, tag.id in chosen, { onToggle(tag) }, { onEdit(tag) }, { onDelete(tag) }) }
            }
            Text(stringResource(R.string.tag_swipe_hint), Modifier.padding(start = 4.dp, top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        SheetRow(stringResource(R.string.tag_new), onNew, { RowIcon(Icons.Default.Add) })
    }
}

/** "New tag", "Edit tag", "New folder", "Edit folder": a name and one of twelve colours. */
@Composable
fun LabelEditorSheet(title: String, hint: String, confirm: String, onConfirm: (String, Int) -> Unit, onDismiss: () -> Unit, initialName: String = "", initialColor: Int = LabelColors.DEFAULT) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableIntStateOf(LabelColors.valid(initialColor)) }
    ToolSheet(onDismiss, title) {
        TextField(
            value = name, onValueChange = { name = it.take(Library.MAX_NAME) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(hint) }, shape = RoundedCornerShape(22.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            ),
        )
        Text(stringResource(R.string.color_label), Modifier.padding(top = 12.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val pick = stringResource(R.string.colour)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabelColors.all.forEach { rgb ->
                val selected = rgb == color
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(labelColor(rgb))
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable(onClickLabel = pick) { color = rgb },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDismiss, Modifier.weight(1f)) { Text(stringResource(R.string.cancel), fontWeight = FontWeight.SemiBold) }
            Button(onClick = { onConfirm(name, color) }, Modifier.weight(2f).height(48.dp), enabled = Library.cleanName(name) != null) { Text(confirm) }
        }
    }
}

@Composable
fun DeleteFolderDialog(folder: Folder, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.folder_delete_q)) },
        text = { Text(stringResource(R.string.folder_delete_body, folder.name)) },
        confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val OUT_OF_FOLDER = "out"

/**
 * An open folder. Tap a file to read it, hold it for its menu, or hold and drag it to the strip
 * at the top to take it out of the folder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSheet(
    folder: Folder, files: List<RecentFile>, library: Library,
    onOpen: (RecentFile) -> Unit, onHeld: (RecentFile) -> Unit, onTakeOut: (RecentFile) -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit,
) {
    val drag = remember { DragController<RecentFile>() }
    var actions by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val color = labelColor(folder.color)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().onGloballyPositioned { origin = it.positionInWindow() }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Box(Modifier.fillMaxWidth().height(64.dp)) {
                    if (drag.item != null) {
                        val over = drag.hovered == OUT_OF_FOLDER
                        Box(
                            Modifier.matchParentSize().dropTarget(drag, OUT_OF_FOLDER).clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (over) 0.28f else 0.10f))
                                .border(if (over) 3.dp else 1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(R.string.drop_take_out), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                    } else {
                        Row(Modifier.matchParentSize(), verticalAlignment = Alignment.CenterVertically) {
                            if (!actions) {
                                Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Folder, null, Modifier.size(22.dp), tint = Color.White)
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(folder.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(stringResource(R.string.folder_count, files.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else Spacer(Modifier.weight(1f))
                            IconButton(onClick = { actions = !actions }) { Icon(Icons.Default.MoreVert, stringResource(R.string.file_more)) }
                            if (actions) {
                                Spacer(Modifier.width(8.dp))
                                RevealedButton(Icons.Default.Edit, stringResource(R.string.edit), EditBlue, last = false, onClick = onEdit)
                                RevealedButton(Icons.Default.Delete, stringResource(R.string.delete), DeleteRed, last = true, onClick = onDelete)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (files.isEmpty()) {
                    Text(stringResource(R.string.folder_empty), Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                    files.chunked(TILE_COLUMNS).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { file ->
                                FileTile(
                                    file, library.tags(file.uri),
                                    Modifier.weight(1f).alpha(if (drag.item?.uri == file.uri) 0.35f else 1f).clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpen(file) }
                                        .dragSource(drag, file, onHeld = { onHeld(file) }, onDrop = { dropped, _ -> onTakeOut(dropped) }),
                                )
                            }
                            repeat(TILE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            drag.item?.let { carried ->
                Dragged(carried.kind, Modifier.offset { IntOffset((drag.position.x - origin.x - 32.dp.toPx()).roundToInt(), (drag.position.y - origin.y - 60.dp.toPx()).roundToInt()) }.alpha(0.9f))
            }
        }
    }
}

internal const val TILE_COLUMNS = 3
