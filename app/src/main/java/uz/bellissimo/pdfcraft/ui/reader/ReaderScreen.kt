package uz.bellissimo.pdfcraft.ui.reader

import androidx.compose.material.icons.filled.Tab
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.bellissimo.pdfcraft.R
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalContext
import uz.bellissimo.pdfcraft.data.FileActions
import uz.bellissimo.pdfcraft.data.DocumentContent
import uz.bellissimo.pdfcraft.data.LoadedDocument
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.FileSize
import uz.bellissimo.pdfcraft.domain.OpenTab
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.formats.columnLabel
import uz.bellissimo.pdfcraft.ui.sheets.SettingsSheet

/** Picks the reader for the document's content and wraps the settings every reader obeys. */
@Composable
fun ReaderScreen(
    document: LoadedDocument,
    startPosition: Int,
    settings: Settings,
    onBack: () -> Unit,
    onPosition: (Int) -> Unit,
    onOpenFile: () -> Unit,
    onSettings: ((Settings) -> Settings) -> Unit,
    bookmarks: Set<Int>,
    onToggleBookmark: (Int) -> Unit,
    signatures: uz.bellissimo.pdfcraft.data.SignatureStore,
    onMerge: () -> Unit,
    tabs: List<OpenTab>,
    onSwitch: (String) -> Unit,
    onCloseFile: (String) -> Unit,
    /** Changes were saved into the file [document] came from. */
    onSavedInPlace: (String) -> Unit = {},
) {
    // Pages are white with black text unless the reader picks other colours; the phone's theme is not followed.
    val colors = settings.pageColors(phoneIsDark = false)
    val dark = colors.isDark
    var showInfo by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTabs by remember { mutableStateOf(false) }
    // Counts the times the panel asked to close the file on screen; the PDF reader asks about unsaved changes first.
    var closeRequests by remember { mutableStateOf(0) }
    val tabsChip: @Composable () -> Unit = { if (tabs.size > 1) OpenFilesChip(tabs.size) { showTabs = true } }

    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // The "More" tiles every non-PDF reader ends with, in the original's order.
    val context = LocalContext.current
    val common = listOf(
        ToolAction(Icons.Default.Save, stringResource(R.string.m_save_pdf), onMerge),
        ToolAction(Icons.Default.Info, stringResource(R.string.m_info)) { showInfo = true },
        ToolAction(Icons.Default.Share, stringResource(R.string.share)) {
            val send = FileActions.shareIntent(context.contentResolver, document.uri, document.name)
            try {
                context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser, document.name)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.cant_share, Toast.LENGTH_SHORT).show()
            }
        },
        ToolAction(Icons.Default.FolderOpen, stringResource(R.string.m_open_file), onOpenFile),
        ToolAction(Icons.Default.Close, stringResource(R.string.close), onBack),
    )

    when (val content = document.content) {
        is DocumentContent.Pdf -> PdfReader(
            document, content.session, startPosition, settings, colors, bookmarks, onToggleBookmark, onBack, onPosition, onOpenFile, onSettings,
            onShowSettings = { showSettings = true },
            signatures = signatures,
            onMerge = onMerge,
            tabsChip = tabsChip,
            closeRequests = closeRequests,
            onSavedInPlace = { onSavedInPlace(document.uri) },
        )
        is DocumentContent.Reflow -> ReflowReader(
            document.name, content.document, startPosition, dark, settings.textScale, onBack, onPosition,
            onTextScale = { scale -> onSettings { it.copy(textScale = scale) } }, common, tabsChip,
        )
        is DocumentContent.Sheets -> SheetReader(document.name, content.workbook, dark, settings.textScale, onBack, onPosition, onTextScale = { scale -> onSettings { it.copy(textScale = scale) } }, common, tabsChip)
    }

    if (showInfo) InfoSheet(document, onDismiss = { showInfo = false })
    if (showTabs) {
        OpenFilesSheet(
            tabs, current = document.uri,
            onSwitch = { showTabs = false; onSwitch(it) },
            onClose = { uri ->
                if (tabs.size <= 2) showTabs = false
                if (uri == document.uri && document.content is DocumentContent.Pdf) closeRequests++ else onCloseFile(uri)
            },
            onOpenAnother = { showTabs = false; onOpenFile() },
            onDismiss = { showTabs = false },
        )
    }
    if (showSettings) SettingsSheet(settings, onSettings, onAbout = null, onDismiss = { showSettings = false }, showLanguage = false)
}

/** The rounded bar every reader has: back, file name, progress chip, extra buttons, More menu. */
@Composable
fun ReaderTopBar(title: String, progress: String, onBack: () -> Unit, actions: List<ToolAction>, extra: @Composable () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(title, Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Normal))
            Text(
                progress,
                Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
            extra()
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
        }
    }
    if (menu) {
        ToolSheet(onDismiss = { menu = false }) {
            ActionGrid(actions.map { action -> ToolAction(action.icon, action.label) { menu = false; action.onClick() } }, columns = 3)
        }
    }
}

@Composable
fun kindName(kind: FileKind): String = when (kind) {
    FileKind.PDF -> "PDF"
    FileKind.DOCX -> stringResource(R.string.type_docx)
    FileKind.XLSX -> stringResource(R.string.type_xlsx)
    FileKind.PPTX -> stringResource(R.string.type_pptx)
    FileKind.TXT -> stringResource(R.string.type_txt)
    FileKind.MD -> stringResource(R.string.type_md)
    FileKind.CSV -> stringResource(R.string.type_csv)
}

@Composable
fun sizeText(bytes: Long): String = when (val size = FileSize.of(bytes)) {
    is FileSize.Bytes -> stringResource(R.string.size_b, size.value.toInt())
    is FileSize.Kilobytes -> stringResource(R.string.size_kb, size.value)
    is FileSize.Megabytes -> stringResource(R.string.size_mb, size.value)
}

/** "Document info" for everything that is not a PDF: name, type, size and what the kind can count. */
@Composable
private fun InfoSheet(document: LoadedDocument, onDismiss: () -> Unit) {
    val rows = buildList {
        add(stringResource(R.string.info_name) to document.name)
        add(stringResource(R.string.info_type) to kindName(document.kind))
        add(stringResource(R.string.info_size) to sizeText(document.sizeBytes))
        when (val content = document.content) {
            is DocumentContent.Pdf -> add(stringResource(R.string.pages) to content.session.pageCount.toString())
            is DocumentContent.Reflow -> add(stringResource(R.string.info_words) to content.document.wordCount.toString())
            is DocumentContent.Sheets -> {
                add(stringResource(R.string.info_sheets) to content.workbook.sheets.size.toString())
                content.workbook.sheets.firstOrNull()?.let { sheet ->
                    add(stringResource(R.string.info_rows) to sheet.rows.size.toString())
                    add(stringResource(R.string.info_cols) to "${sheet.columnCount}" + if (sheet.columnCount > 0) " (A–${columnLabel(sheet.columnCount - 1)})" else "")
                }
            }
        }
    }
    ToolSheet(onDismiss, stringResource(R.string.info_title), icon = Icons.Default.Info) {
        rows.forEach { (label, value) -> InfoRow(label, value) }
    }
}

/** Fills the reader area with the page colour of the current mode. */
@Composable
fun ReaderBackground(dark: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(if (dark) uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors.NightPage else MaterialTheme.colorScheme.background)) { content() }
}

/** The square with the number of open files; the top bar shows it once a second file is open. */
@Composable
internal fun OpenFilesChip(count: Int, onClick: () -> Unit) {
    val label = stringResource(R.string.open_files_count, count)
    Box(
        Modifier.padding(horizontal = 2.dp).size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text("$count", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
}

/** "Open files": the file on screen first, a cross to close each, and "Open another file". */
@Composable
private fun OpenFilesSheet(
    tabs: List<OpenTab>, current: String, onSwitch: (String) -> Unit, onClose: (String) -> Unit, onOpenAnother: () -> Unit, onDismiss: () -> Unit,
) {
    ToolSheet(onDismiss, stringResource(R.string.open_files), icon = Icons.Default.Tab) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEach { tab ->
                val viewing = tab.uri == current
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(if (viewing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .clickable { onSwitch(tab.uri) }.heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(tab.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, fontWeight = if (viewing) FontWeight.SemiBold else FontWeight.Normal)
                        if (viewing) Text(stringResource(R.string.tab_current), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = { onClose(tab.uri) }) { Icon(Icons.Default.Close, stringResource(R.string.close_file), tint = MaterialTheme.colorScheme.primary) }
                }
            }
            TextButton(onClick = onOpenAnother, Modifier.padding(top = 4.dp)) {
                Icon(Icons.Default.Add, null)
                Text(stringResource(R.string.tab_add), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
