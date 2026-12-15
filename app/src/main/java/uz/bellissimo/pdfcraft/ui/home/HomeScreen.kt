package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.LibraryView
import uz.bellissimo.pdfcraft.domain.RecentFile
import androidx.compose.material.icons.outlined.NewLabel
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.clickable
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.ui.sheets.AboutSheet
import uz.bellissimo.pdfcraft.ui.sheets.LanguageSheet
import uz.bellissimo.pdfcraft.ui.sheets.SettingsSheet
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors

import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import uz.bellissimo.pdfcraft.LibraryActions
import uz.bellissimo.pdfcraft.domain.Folder
import uz.bellissimo.pdfcraft.domain.HomeEntry
import uz.bellissimo.pdfcraft.domain.HomeList
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.Tag
import kotlin.math.roundToInt

private enum class HomeSheet { SETTINGS, LANGUAGE, ABOUT, GOALS }

/** What the goals sheet can ask for. */
class GoalActions(val refresh: () -> Unit, val add: (uz.bellissimo.pdfcraft.domain.GoalDraft) -> Unit, val delete: (String) -> Unit)

/** The name-and-colour sheet that is open, and what it is for. */
private sealed interface Editor {
    data class NewFolder(val moveUri: String?) : Editor
    data class EditFolder(val folder: Folder) : Editor
    data class NewTag(val forUri: String?) : Editor
    data class EditTag(val tag: Tag) : Editor
}

@Composable
fun HomeScreen(
    recents: List<RecentFile>,
    library: Library,
    starredOnly: Boolean,
    tagFilter: String?,
    settings: Settings,
    actions: LibraryActions,
    onOpenFile: () -> Unit,
    onCreatePdf: () -> Unit,
    onOpenRecent: (RecentFile) -> Unit,
    onSettings: ((Settings) -> Settings) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    readingLog: uz.bellissimo.pdfcraft.domain.ReadingLog,
    goals: GoalActions,
    /** Why the last file did not open; shown as a card until closed. */
    failure: String? = null,
    onDismissFailure: () -> Unit = {},
) {
    var sheet by rememberSaveable { mutableStateOf<HomeSheet?>(null) }
    var removing by remember { mutableStateOf<RecentFile?>(null) }
    // Sheets are kept by file uri and folder id, so they always show the file or folder as it is now.
    var menuFor by remember { mutableStateOf<String?>(null) }
    var movingUri by remember { mutableStateOf<String?>(null) }
    var taggingUri by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var deletingFolder by remember { mutableStateOf<Folder?>(null) }
    var editor by remember { mutableStateOf<Editor?>(null) }
    val drag = remember { DragController<RecentFile>() }
    var origin by remember { mutableStateOf(Offset.Zero) }

    val tag = library.tags.firstOrNull { it.id == tagFilter }
    val entries = HomeList.entries(recents, library, starredOnly, tag?.id)
    val icons = settings.libraryView == LibraryView.ICONS
    fun file(uri: String?) = recents.firstOrNull { it.uri == uri }

    @Composable
    fun Modifier.asFile(target: RecentFile): Modifier =
        alpha(if (drag.item?.uri == target.uri) 0.35f else 1f).clip(RoundedCornerShape(14.dp)).clickable { onOpenRecent(target) }
            .dragSource(drag, target, onHeld = { menuFor = target.uri }, onDrop = { dropped, folderId -> actions.moveToFolder(dropped.uri, folderId) })

    @Composable
    fun Modifier.asFolder(folder: Folder): Modifier =
        dropTarget(drag, folder.id).clip(RoundedCornerShape(16.dp)).clickable { openFolder = folder.id }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).onGloballyPositioned { origin = it.positionInWindow() }) {
        LazyColumn(
            Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { sheet = HomeSheet.SETTINGS }) {
                        Icon(Icons.Default.Settings, stringResource(R.string.settings_title), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = { sheet = HomeSheet.LANGUAGE }) {
                        Icon(Icons.Default.Language, stringResource(R.string.language_title), Modifier.size(20.dp))
                        Text(languageCode(settings.language), Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { goals.refresh(); sheet = HomeSheet.GOALS }) {
                        Icon(Icons.Default.Flag, stringResource(R.string.goals_open), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Image(painterResource(R.drawable.app_logo), stringResource(R.string.app_name), Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(R.string.home_tagline),
                    Modifier.padding(horizontal = 54.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onOpenFile, Modifier.weight(1f)) { Text(stringResource(R.string.open_file_btn)) }
                    OutlinedButton(onClick = onCreatePdf, Modifier.weight(1f)) { Text(stringResource(R.string.merge_pdfs)) }
                }
                Spacer(Modifier.height(16.dp))
                if (failure != null) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(failure, color = MaterialTheme.colorScheme.onErrorContainer)
                            TextButton(onClick = { onDismissFailure(); onOpenFile() }) { Text(stringResource(R.string.open_file_btn), fontWeight = FontWeight.Bold) }
                        }
                        IconButton(onClick = onDismissFailure) { Icon(Icons.Default.Close, stringResource(R.string.close), tint = MaterialTheme.colorScheme.onErrorContainer) }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (recents.isNotEmpty() || library.folders.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Chip(selected = !starredOnly && tag == null, label = stringResource(R.string.recent), onClick = { actions.setStarredOnly(false); actions.setTagFilter(null) }) {
                            Icon(Icons.Default.Schedule, null, Modifier.size(20.dp))
                        }
                        Chip(selected = starredOnly, label = stringResource(R.string.filter_starred), onClick = { actions.setStarredOnly(!starredOnly) }) {
                            Icon(Icons.Default.Star, null, Modifier.size(20.dp), tint = PdfCraftColors.Star)
                        }
                        Spacer(Modifier.weight(1f))
                        SquareButton(Icons.Outlined.NewLabel, stringResource(R.string.tag_new)) { editor = Editor.NewTag(null) }
                        SquareButton(Icons.Default.CreateNewFolder, stringResource(R.string.folder_new)) { editor = Editor.NewFolder(null) }
                        if (icons) SquareButton(Icons.AutoMirrored.Filled.ViewList, stringResource(R.string.view_list)) { onSettings { it.copy(libraryView = LibraryView.LIST) } }
                        else SquareButton(Icons.Default.GridView, stringResource(R.string.view_icons)) { onSettings { it.copy(libraryView = LibraryView.ICONS) } }
                    }
                    if (library.tags.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            library.tags.forEach { item ->
                                Chip(selected = item.id == tag?.id, label = item.name, onClick = { actions.setTagFilter(if (item.id == tag?.id) null else item.id) }) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(labelColor(item.color)))
                                    Text(item.name, Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (entries.isEmpty()) {
                item {
                    val (title, body) = when {
                        tag != null && starredOnly -> stringResource(R.string.empty_starred_tag_title, tag.name) to stringResource(R.string.empty_starred_tag_body)
                        tag != null -> stringResource(R.string.empty_tag_title, tag.name) to stringResource(R.string.empty_tag_body)
                        starredOnly && recents.isNotEmpty() -> stringResource(R.string.empty_starred_title) to stringResource(R.string.empty_starred_body)
                        else -> stringResource(R.string.empty_files_title) to stringResource(R.string.empty_files_body)
                    }
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (tag != null) {
                            Box(Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        if (tag != null || starredOnly) {
                            TextButton(onClick = { actions.setStarredOnly(false); actions.setTagFilter(null) }, Modifier.padding(top = 8.dp)) {
                                Text(stringResource(R.string.empty_show_all), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            if (icons) {
                items(entries.chunked(TILE_COLUMNS), key = { row -> row.first().key }) { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { entry ->
                            when (entry) {
                                is HomeEntry.OfFolder -> FolderTile(entry.folder, entry.files, drag.hovered == entry.folder.id, Modifier.weight(1f).asFolder(entry.folder))
                                is HomeEntry.OfFile -> FileTile(entry.file, library.tags(entry.file.uri), Modifier.weight(1f).asFile(entry.file))
                            }
                        }
                        repeat(TILE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                    when (entry) {
                        is HomeEntry.OfFolder -> FolderRow(entry.folder, entry.files, drag.hovered == entry.folder.id, index % 2 == 0, Modifier.asFolder(entry.folder))
                        is HomeEntry.OfFile -> FileRow(entry.file, library.tags(entry.file.uri), index % 2 == 0, Modifier.asFile(entry.file))
                    }
                }
            }
        }
        drag.item?.let { carried ->
            Dragged(carried.kind, Modifier.offset { IntOffset((drag.position.x - origin.x - 32.dp.toPx()).roundToInt(), (drag.position.y - origin.y - 60.dp.toPx()).roundToInt()) }.alpha(0.9f))
        }
    }

    when (sheet) {
        HomeSheet.SETTINGS -> SettingsSheet(settings, onSettings, onLanguage = { sheet = HomeSheet.LANGUAGE }, onAbout = { sheet = HomeSheet.ABOUT }, onDismiss = { sheet = null })
        HomeSheet.LANGUAGE -> LanguageSheet(settings.language, onSelect = { sheet = null; onLanguage(it) }, onDismiss = { sheet = null })
        HomeSheet.ABOUT -> AboutSheet(onDismiss = { sheet = null })
        HomeSheet.GOALS -> GoalsSheet(readingLog, java.time.LocalDate.now().toEpochDay(), recents, goals.add, goals.delete, onDismiss = { sheet = null })
        null -> Unit
    }

    library.folders.firstOrNull { it.id == openFolder }?.let { folder ->
        FolderSheet(
            folder, HomeList.filesIn(recents, library, folder.id), library,
            onOpen = { openFolder = null; onOpenRecent(it) }, onHeld = { menuFor = it.uri }, onTakeOut = { actions.moveToFolder(it.uri, null) },
            onEdit = { editor = Editor.EditFolder(folder) }, onDelete = { deletingFolder = folder }, onDismiss = { openFolder = null },
        )
    }
    file(menuFor)?.let { target ->
        FileMenuSheet(
            target, inFolder = library.folder(target.uri) != null,
            onStar = { menuFor = null; actions.setStar(target.uri, !target.starred) },
            onMove = { menuFor = null; movingUri = target.uri },
            onTakeOut = { menuFor = null; actions.moveToFolder(target.uri, null) },
            onTags = { menuFor = null; taggingUri = target.uri },
            onRemove = { menuFor = null; removing = target },
            onDismiss = { menuFor = null },
        )
    }
    file(movingUri)?.let { target ->
        MoveSheet(
            target, library, onMove = { folderId -> movingUri = null; actions.moveToFolder(target.uri, folderId) },
            onNewFolder = { movingUri = null; editor = Editor.NewFolder(target.uri) }, onDismiss = { movingUri = null },
        )
    }
    file(taggingUri)?.let { target ->
        TagsSheet(
            target, library, onToggle = { actions.toggleTag(target.uri, it.id) }, onEdit = { editor = Editor.EditTag(it) },
            onDelete = { actions.deleteTag(it.id) }, onNew = { editor = Editor.NewTag(target.uri) }, onDismiss = { taggingUri = null },
        )
    }
    when (val open = editor) {
        is Editor.NewFolder -> LabelEditorSheet(
            stringResource(R.string.folder_new), stringResource(R.string.folder_name_hint), stringResource(R.string.folder_create),
            onConfirm = { name, color -> editor = null; actions.createFolder(name, color, open.moveUri) }, onDismiss = { editor = null },
        )
        is Editor.EditFolder -> LabelEditorSheet(
            stringResource(R.string.folder_rename), stringResource(R.string.folder_name_hint), stringResource(R.string.folder_save),
            onConfirm = { name, color -> editor = null; actions.editFolder(open.folder.id, name, color) }, onDismiss = { editor = null },
            initialName = open.folder.name, initialColor = open.folder.color,
        )
        is Editor.NewTag -> LabelEditorSheet(
            stringResource(R.string.tag_new), stringResource(R.string.tag_name_hint), stringResource(R.string.tag_add),
            onConfirm = { name, color -> editor = null; actions.createTag(name, color, open.forUri) }, onDismiss = { editor = null },
        )
        is Editor.EditTag -> LabelEditorSheet(
            stringResource(R.string.tag_edit), stringResource(R.string.tag_name_hint), stringResource(R.string.tag_save),
            onConfirm = { name, color -> editor = null; actions.editTag(open.tag.id, name, color) }, onDismiss = { editor = null },
            initialName = open.tag.name, initialColor = open.tag.color,
        )
        null -> Unit
    }
    deletingFolder?.let { folder ->
        DeleteFolderDialog(folder, onDelete = { deletingFolder = null; openFolder = null; actions.deleteFolder(folder.id) }, onDismiss = { deletingFolder = null })
    }

    removing?.let { target ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.remove_recent_q)) },
            text = { Text(stringResource(R.string.remove_recent_body, target.name)) },
            confirmButton = { TextButton(onClick = { actions.removeRecent(target.uri); removing = null }) { Text(stringResource(R.string.remove_btn)) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A filter chip: filled when chosen, outlined otherwise. */
@Composable
private fun Chip(selected: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.height(40.dp).clip(shape)
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape))
            .clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun SquareButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }
}

/** The two-letter code beside the globe; "System default" shows the language the app is running in. */
@Composable
private fun languageCode(language: AppLanguage): String =
    language.shortLabel.ifEmpty { androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language.uppercase().take(2) }
