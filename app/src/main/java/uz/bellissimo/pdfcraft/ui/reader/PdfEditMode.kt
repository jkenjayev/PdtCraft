package uz.bellissimo.pdfcraft.ui.reader

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Save
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.path
import uz.bellissimo.pdfcraft.domain.PenWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Subject
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.CommentKind
import uz.bellissimo.pdfcraft.domain.EditTool
import uz.bellissimo.pdfcraft.domain.Signature
import uz.bellissimo.pdfcraft.domain.StrokePoint
import uz.bellissimo.pdfcraft.domain.ToolPalette
import uz.bellissimo.pdfcraft.engine.Comment

internal fun rgbColor(rgb: Int): Color = Color(0xFF000000 or (rgb.toLong() and 0xFFFFFF))

internal val EditTool.icon: ImageVector
    get() = when (this) {
        EditTool.MARKUP -> Icons.Default.BorderColor
        EditTool.NOTE -> Icons.Default.ChatBubbleOutline
        EditTool.DRAW -> Icons.Default.Edit
        EditTool.TEXT -> Icons.Default.Title
        EditTool.TICK -> Icons.Default.Check
        EditTool.SIGN -> SignIcon
        EditTool.FORM -> FormIcon
    }

@Composable
internal fun EditTool.label(): String = stringResource(
    when (this) {
        EditTool.MARKUP -> R.string.tool_markup
        EditTool.NOTE -> R.string.tool_note
        EditTool.DRAW -> R.string.tool_draw
        EditTool.TEXT -> R.string.tool_text
        EditTool.TICK -> R.string.tool_tick
        EditTool.SIGN -> R.string.tool_sign
        EditTool.FORM -> R.string.tool_form
    },
)

@Composable
internal fun EditTool.hint(): String = stringResource(
    when (this) {
        EditTool.MARKUP -> R.string.hint_markup
        EditTool.NOTE -> R.string.hint_note
        EditTool.DRAW -> R.string.hint_draw
        EditTool.TEXT -> R.string.hint_text
        EditTool.TICK -> R.string.hint_tick
        EditTool.SIGN -> R.string.hint_sign
        EditTool.FORM -> R.string.hint_form
    },
)

/** The top card while editing: back, short title, progress, Undo, Redo, Done. */
@Composable
fun EditTopBar(
    title: String, progress: String, canUndo: Boolean, canRedo: Boolean, onBack: () -> Unit, onUndo: () -> Unit, onRedo: () -> Unit, onDone: () -> Unit,
    dirty: Boolean = false, onSave: () -> Unit = {},
) {
    Surface(shadowElevation = 4.dp, shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(if (dirty) "• $title" else title, Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                progress,
                Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            if (dirty) IconButton(onClick = onSave) { Icon(Icons.Default.Save, stringResource(R.string.m_save), tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo)) }
            IconButton(onClick = onRedo, enabled = canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo)) }
            TextButton(onClick = onDone) { Text(stringResource(R.string.done), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
        }
    }
}

/** The card at the bottom while editing: the tool in use, its hint, its colour and the Tools button. */
@Composable
fun EditToolCard(tool: EditTool, color: Int, onTools: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(tool.icon, null, tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(tool.label(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(tool.hint(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.copy(letterSpacing = 0.sp))
            }
            ColorDot(color, selected = false, size = 32, label = stringResource(R.string.colour), onClick = onTools)
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)).clickable(onClick = onTools).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.GridView, null, Modifier.size(20.dp))
                Text(stringResource(R.string.tools), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun ColorDot(rgb: Int, selected: Boolean, size: Int, label: String, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(rgbColor(rgb)).border(if (selected) 3.dp else 1.5.dp, ring, CircleShape).clickable(onClickLabel = label, onClick = onClick),
    )
}

@Composable
internal fun ColorRow(selected: Int, size: Int, onPick: (Int) -> Unit) {
    val label = stringResource(R.string.colour)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolPalette.all.forEach { rgb -> ColorDot(rgb, rgb == selected, size, label) { onPick(rgb) } }
    }
}

/** The Tools sheet: the six tools, then the colour of the one in use. */
@Composable
fun ToolsSheet(
    tool: EditTool, color: Int, pen: PenWidth, hasSignature: Boolean, hasForm: Boolean, onTool: (EditTool) -> Unit, onColor: (Int) -> Unit, onPen: (PenWidth) -> Unit,
    onRedrawSignature: () -> Unit, onDismiss: () -> Unit) {
    ToolSheet(onDismiss, stringResource(R.string.tools), tool.hint()) {
        EditTool.entries.filter { it != EditTool.FORM || hasForm }.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)) {
                row.forEach { item ->
                    val active = item == tool
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onTool(item) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(if (active) MaterialTheme.colorScheme.primary else TOOL_TILE),
                            contentAlignment = Alignment.Center,
                        ) { Icon(item.icon, null, tint = if (active) Color.White else TOOL_INK) }
                        Text(item.label(), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.color_label), Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
            ColorRow(color, 30, onColor)
        }
        if (tool == EditTool.DRAW) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pen_width), Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                PenWidth.entries.forEach { width ->
                    Box(
                        Modifier.padding(end = 12.dp).size(40.dp).clip(CircleShape)
                            .background(if (width == pen) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable(onClickLabel = stringResource(R.string.pen_width)) { onPen(width) },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(width.dotSize().dp).clip(CircleShape).background(rgbColor(color))) }
                }
            }
        }
        if (tool == EditTool.SIGN && hasSignature) {
            TextButton(onClick = onRedrawSignature) { Text(stringResource(R.string.redraw_signature)) }
        }
    }
}

/** The card shown over the page while text is selected in Markup. */
@Composable
fun SelectionCard(
    text: String, color: Int, onColor: (Int) -> Unit, onHighlight: () -> Unit, onUnderline: () -> Unit, onStrike: () -> Unit,
    onCopy: () -> Unit, onSelectLine: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth().padding(horizontal = 12.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(3.dp, 20.dp).background(MaterialTheme.colorScheme.primary))
                Text(text, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = onCancel) { Icon(Icons.Default.Close, stringResource(R.string.cancel)) }
            }
            Box(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp)) { ColorRow(color, 22, onColor) }
            Row(Modifier.fillMaxWidth()) {
                SelectionAction(Icons.Default.BorderColor, stringResource(R.string.highlight), onHighlight)
                SelectionAction(Icons.Default.FormatUnderlined, stringResource(R.string.underline), onUnderline)
                SelectionAction(Icons.Default.FormatStrikethrough, stringResource(R.string.strike), onStrike)
                SelectionAction(Icons.Default.ContentCopy, stringResource(R.string.copy), onCopy)
                SelectionAction(Icons.AutoMirrored.Filled.Subject, stringResource(R.string.select_line), onSelectLine)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SelectionAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = label, onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        }
        Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** "New note" and "Add text": one field, Cancel and the confirming button. */
@Composable
fun TextEntrySheet(title: String, placeholder: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit, initial: String = "", allowEmpty: Boolean = false) {
    // Starts with the cursor after what is already there, so typing adds to it.
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val text = field.text
    ToolSheet(onDismiss, title) {
        OutlinedTextField(
            value = field, onValueChange = { field = if (it.text.length > MAX_ENTRY_CHARS) it.copy(text = it.text.take(MAX_ENTRY_CHARS)) else it }, modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
            placeholder = { Text(placeholder) }, maxLines = 6,
        )
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onDismiss, Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
            Button(onClick = { onConfirm(text.trim()) }, Modifier.weight(1f), enabled = allowEmpty || text.isNotBlank()) { Text(confirm) }
        }
    }
}

/** A filled card with three bulleted lines cut out of it: the Form tool. */
private val FormIcon: ImageVector by lazy {
    ImageVector.Builder("Form", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
            moveTo(5f, 3f); horizontalLineTo(19f); curveTo(20.1f, 3f, 21f, 3.9f, 21f, 5f); verticalLineTo(19f)
            curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f); horizontalLineTo(5f); curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f); verticalLineTo(5f)
            curveTo(3f, 3.9f, 3.9f, 3f, 5f, 3f); close()
            for (y in listOf(7f, 11f, 15f)) {
                moveTo(7f, y); horizontalLineTo(9f); verticalLineTo(y + 2f); horizontalLineTo(7f); close()
                moveTo(11f, y); horizontalLineTo(17f); verticalLineTo(y + 2f); horizontalLineTo(11f); close()
            }
        }
    }.build()
}

/** A handwritten squiggle over a line: the Sign tool. */
private val SignIcon: ImageVector by lazy {
    ImageVector.Builder("Sign", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 14.5f); curveTo(5.5f, 9f, 7.5f, 7f, 8.5f, 9f); curveTo(9.5f, 11f, 7.5f, 14.5f, 9f, 14.5f)
            curveTo(10.5f, 14.5f, 11.5f, 9.5f, 13f, 9.5f); curveTo(14.5f, 9.5f, 13.5f, 13f, 15f, 13f); curveTo(16.5f, 13f, 17f, 10.5f, 20f, 10.5f)
        }
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round) { moveTo(4f, 19f); horizontalLineTo(20f) }
    }.build()
}

// Measured from the original app's Tools sheet.
private val TOOL_INK = Color(0xFF0A3C8A)
private val TOOL_TILE = Color(0xFFE6F0FF)

private fun PenWidth.dotSize(): Int = when (this) {
    PenWidth.THIN -> 8
    PenWidth.MEDIUM -> 11
    PenWidth.THICK -> 17
}

/** One comment opened from the page or the Comments list: its text, and Copy, Edit, Delete. */
@Composable
fun NoteSheet(comment: Comment, onCopy: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val where = stringResource(R.string.page_n, comment.page + 1) + if (comment.author.isBlank()) "" else " · ${comment.author}"
    ToolSheet(onDismiss, CommentKind.of(comment.kind).label(), where) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).heightIn(max = 240.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(comment.text.ifBlank { stringResource(R.string.no_comment_text) }, style = MaterialTheme.typography.bodyLarge)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCopy, Modifier.weight(1f)) { Text(stringResource(R.string.copy), fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onEdit, Modifier.weight(1f)) { Text(stringResource(R.string.edit), fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onDelete, Modifier.weight(1f)) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
        }
    }
}

/** A drop-down form field: its choices, the current one marked. Choosing one fills the field. */
@Composable
fun ChoiceSheet(title: String, options: List<uz.bellissimo.pdfcraft.engine.FormOption>, chosen: String, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    ToolSheet(onDismiss, title) {
        options.forEach { option ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChoose(option.value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(selected = option.value == chosen, onClick = { onChoose(option.value) })
                Text(option.label.ifEmpty { option.value }, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private const val MAX_ENTRY_CHARS = 4000

internal fun DrawScope.drawStrokes(strokes: List<List<StrokePoint>>, color: Color, widthPx: Float, scale: Float = 1f) {
    strokes.forEach { stroke ->
        if (stroke.size == 1) {
            drawCircle(color, widthPx / 2, Offset(stroke[0].x * scale, stroke[0].y * scale))
        } else if (stroke.size > 1) {
            val path = Path().apply {
                moveTo(stroke[0].x * scale, stroke[0].y * scale)
                for (i in 1 until stroke.size) lineTo(stroke[i].x * scale, stroke[i].y * scale)
            }
            drawPath(path, color, style = Stroke(widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** "Draw your signature": a white pad, Clear, Cancel and Use. */
@Composable
fun SignatureDialog(onUse: (Signature) -> Unit, onDismiss: () -> Unit) {
    val strokes = remember { mutableStateListOf<List<StrokePoint>>() }
    var live by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    val drawn = strokes.isNotEmpty()
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(Modifier.padding(24.dp)) {
                Text(stringResource(R.string.sig_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(8.dp)).background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { live = listOf(StrokePoint(it.x, it.y)) },
                                onDrag = { change, _ -> change.consume(); live = live + StrokePoint(change.position.x, change.position.y) },
                                onDragEnd = { if (live.size > 1) strokes += live; live = emptyList() },
                                onDragCancel = { live = emptyList() },
                            )
                        },
                ) { drawStrokes(strokes + listOf(live), Color.Black, 3.dp.toPx()) }
                Text(stringResource(R.string.sig_note), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { strokes.clear() }, enabled = drawn) { Text(stringResource(R.string.clear)) }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = { Signature.of(strokes.toList())?.let(onUse) }, enabled = drawn) { Text(stringResource(R.string.use)) }
                }
            }
        }
    }
}

@Composable
internal fun CommentKind.label(): String = stringResource(
    when (this) {
        CommentKind.HIGHLIGHT -> R.string.kind_highlight
        CommentKind.UNDERLINE -> R.string.kind_underline
        CommentKind.STRIKE -> R.string.kind_strike
        CommentKind.NOTE -> R.string.kind_note
        CommentKind.DRAWING -> R.string.kind_drawing
        CommentKind.TEXT -> R.string.kind_text
        CommentKind.STAMP -> R.string.kind_stamp
        CommentKind.LINE -> R.string.kind_line
        CommentKind.SHAPE -> R.string.kind_shape
    },
)

/** "Comments": every note and mark in the document; a tap goes to its page, the bin deletes it. */
@Composable
fun CommentsSheet(comments: List<Comment>, onOpen: (Comment) -> Unit, onDelete: (Comment) -> Unit, onDismiss: () -> Unit) {
    ToolSheet(onDismiss, stringResource(R.string.m_comments), stringResource(R.string.n_in_doc, comments.size)) {
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            if (comments.isEmpty()) item { Text(stringResource(R.string.comments_empty), Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(comments) { comment ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable { onOpen(comment) }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${CommentKind.of(comment.kind).label()} · ${stringResource(R.string.page_n, comment.page + 1)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
                        )
                        Text(comment.text.ifBlank { stringResource(R.string.no_comment_text) }, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onDelete(comment) }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                }
            }
        }
    }
}
