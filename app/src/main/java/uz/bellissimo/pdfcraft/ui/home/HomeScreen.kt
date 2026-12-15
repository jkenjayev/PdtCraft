package uz.bellissimo.pdfcraft.ui.home

import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.Label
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

private enum class HomeSheet { SETTINGS, LANGUAGE, ABOUT, GOALS, NOTION }

/** What the goals sheet can ask for. */
/** [notion]: the Notion link, or null where the app has none (previews, tests). */
class GoalActions(val refresh: () -> Unit, val add: (uz.bellissimo.pdfcraft.domain.GoalDraft) -> Unit, val delete: (String) -> Unit, val notion: uz.bellissimo.pdfcraft.data.notion.NotionSync? = null)

/** The name-and-colour sheet that is open, and what it is for. */
private sealed interface Editor {
    /** [moveUris]: files that go into the new folder (one from "Move to folder", two from stacking a file on another). */
    data class NewFolder(val moveUris: List<String>) : Editor
    data class EditFolder(val folder: Folder) : Editor
    /** Tags are created only from the home screen's "New tag" button, never while tagging a file. */
    data object NewTag : Editor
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
    // Where closing the Notion card returns to: Settings or Goals.
    var notionFrom by rememberSaveable { mutableStateOf<HomeSheet?>(HomeSheet.GOALS) }
    var removing by remember { mutableStateOf<RecentFile?>(null) }
    // Sheets are kept by file uri and folder id, so they always show the file or folder as it is now.
    var taggingUri by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var deletingFolder by remember { mutableStateOf<Folder?>(null) }
    var editor by remember { mutableStateOf<Editor?>(null) }
    val drag = remember { DragController<RecentFile>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // The one item whose swipe buttons are showing, by its list key.
    var revealed by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(drag.item) { if (drag.item != null) revealed = null }

    val tag = library.tags.firstOrNull { it.id == tagFilter }
    val entries = HomeList.entries(recents, library, starredOnly, tag?.id)
    val icons = settings.libraryView == LibraryView.ICONS
    fun file(uri: String?) = recents.firstOrNull { it.uri == uri }

    /** A tap while swipe buttons show only hides them. */
    fun tap(action: () -> Unit) {
        if (revealed != null) revealed = null else action()
    }

    /**
     * Only files outside folders stack into a new folder: stacking never quietly takes a file out
     * of a folder (as it could in the Starred or tag view, which lists files of every folder).
     */
    fun stackable(uri: String): Boolean = library.folder(uri) == null

    /** Whether a file is being carried over [target], ready to be stacked with it into a new folder. */
    fun stacking(target: RecentFile): Boolean {
        val carried = drag.item ?: return false
        return drag.hovered == fileTarget(target.uri) && carried.uri != target.uri && stackable(carried.uri) && stackable(target.uri)
    }

    @Composable
    fun Modifier.asFile(target: RecentFile): Modifier =
        (if (stackable(target.uri)) dropTarget(drag, fileTarget(target.uri)) else this).alpha(if (drag.item?.uri == target.uri) 0.35f else 1f).clip(RoundedCornerShape(14.dp)).clickable { tap { onOpenRecent(target) } }
            .dragSource(drag, target, onHeld = {}, onDrop = { dropped, key ->
                val stackedOn = fileUriOf(key)
                when {
                    stackedOn == null -> actions.moveToFolder(dropped.uri, key)
                    stackedOn != dropped.uri && stackable(stackedOn) && stackable(dropped.uri) -> editor = Editor.NewFolder(listOf(stackedOn, dropped.uri))
                }
            })

    @Composable
    fun Modifier.asFolder(folder: Folder): Modifier =
        dropTarget(drag, folder.id).clip(RoundedCornerShape(16.dp)).clickable { tap { openFolder = folder.id } }

    val favourite = stringResource(R.string.favorite)
    val unfavourite = stringResource(R.string.unfavorite)
    val tagsLabel = stringResource(R.string.tags_title)
    val removeLabel = stringResource(R.string.remove_recent)
    val editLabel = stringResource(R.string.edit)
    val deleteLabel = stringResource(R.string.delete)
    fun fileActions(target: RecentFile) = listOf(
        SwipeAction(if (target.starred) Icons.Default.Star else Icons.Default.StarBorder, if (target.starred) unfavourite else favourite, SwipeStar) { actions.setStar(target.uri, !target.starred) },
        SwipeAction(Icons.AutoMirrored.Filled.Label, tagsLabel, SwipeTag) { taggingUri = target.uri },
        SwipeAction(Icons.Default.Delete, removeLabel, SwipeDelete) { removing = target },
    )
    fun folderActions(folder: Folder) = listOf(
        SwipeAction(Icons.Default.Edit, editLabel, SwipeEdit) { editor = Editor.EditFolder(folder) },
        SwipeAction(Icons.Default.Delete, deleteLabel, SwipeDelete) { deletingFolder = folder },
    )

    @Composable
    fun Swiped(key: String, swipeActions: List<SwipeAction>, modifier: Modifier, tile: Boolean, content: @Composable () -> Unit) =
        SwipeReveal(swipeActions, revealed == key, { open ->
            revealed = if (open) key else if (revealed == key) null else revealed
            // Using the swipe once is enough to retire the tip.
            if (open && !settings.swipeHintSeen) onSettings { it.copy(swipeHintSeen = true) }
        }, modifier, vertical = tile, coverAspect = if (tile) TILE_PAGE_ASPECT else null, content = content)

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
                if (settings.profileName.isNotBlank()) {
                    Text(stringResource(R.string.hello_name, settings.profileName), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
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
                        SquareButton(Icons.Outlined.NewLabel, stringResource(R.string.tag_new)) { editor = Editor.NewTag }
                        SquareButton(Icons.Default.CreateNewFolder, stringResource(R.string.folder_new)) { editor = Editor.NewFolder(emptyList()) }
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
                    if (!settings.swipeHintSeen && entries.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer).padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.swipe_hint), Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { onSettings { it.copy(swipeHintSeen = true) } }) {
                                Icon(Icons.Default.Close, stringResource(R.string.close), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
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
                                is HomeEntry.OfFolder -> Swiped(entry.key, folderActions(entry.folder), Modifier.weight(1f), tile = true) {
                                    FolderTile(entry.folder, entry.files, drag.hovered == entry.folder.id, Modifier.asFolder(entry.folder))
                                }
                                is HomeEntry.OfFile -> Swiped(entry.key, fileActions(entry.file), Modifier.weight(1f), tile = true) {
                                    FileTile(entry.file, library.tags(entry.file.uri), Modifier.asFile(entry.file), hovered = stacking(entry.file))
                                }
                            }
                        }
                        repeat(TILE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                    when (entry) {
                        is HomeEntry.OfFolder -> Swiped(entry.key, folderActions(entry.folder), Modifier, tile = false) {
                            FolderRow(entry.folder, entry.files, drag.hovered == entry.folder.id, index % 2 == 0, Modifier.asFolder(entry.folder))
                        }
                        is HomeEntry.OfFile -> Swiped(entry.key, fileActions(entry.file), Modifier, tile = false) {
                            FileRow(entry.file, library.tags(entry.file.uri), index % 2 == 0, Modifier.asFile(entry.file), hovered = stacking(entry.file))
                        }
                    }
                }
            }
        }
        drag.item?.let { carried ->
            Dragged(carried, Modifier.offset { IntOffset((drag.position.x - origin.x - 36.dp.toPx()).roundToInt(), (drag.position.y - origin.y - 60.dp.toPx()).roundToInt()) }.alpha(0.9f))
        }
    }

    when (sheet) {
        HomeSheet.SETTINGS -> {
            val notionState = goals.notion?.notion?.collectAsStateWithLifecycle()?.value
            SettingsSheet(
                settings, onSettings, onAbout = { sheet = HomeSheet.ABOUT }, onDismiss = { sheet = null },
                onNotion = goals.notion?.let { { notionFrom = HomeSheet.SETTINGS; sheet = HomeSheet.NOTION } },
                notionConnected = notionState?.connected == true && notionState.page != null,
            )
        }
        HomeSheet.LANGUAGE -> LanguageSheet(settings.language, onSelect = { sheet = null; onLanguage(it) }, onDismiss = { sheet = null })
        HomeSheet.ABOUT -> AboutSheet(onDismiss = { sheet = null })
        HomeSheet.GOALS -> GoalsSheet(
            readingLog, java.time.LocalDate.now().toEpochDay(), recents, goals.add, goals.delete,
            onNotion = goals.notion?.let { { notionFrom = HomeSheet.GOALS; sheet = HomeSheet.NOTION } }, onDismiss = { sheet = null },
        )
        HomeSheet.NOTION -> goals.notion?.let { NotionSheet(it, settings, onSettings, onDismiss = { sheet = notionFrom }) }
        null -> Unit
    }

    library.folders.firstOrNull { it.id == openFolder }?.let { folder ->
        FolderSheet(
            folder, HomeList.filesIn(recents, library, folder.id), library,
            onOpen = { openFolder = null; onOpenRecent(it) }, onTakeOut = { actions.moveToFolder(it.uri, null) },
            fileActions = ::fileActions,
            onEdit = { editor = Editor.EditFolder(folder) }, onDelete = { deletingFolder = folder }, onDismiss = { openFolder = null },
        )
    }
    file(taggingUri)?.let { target ->
        TagsSheet(
            target, library, onToggle = { actions.toggleTag(target.uri, it.id) }, onEdit = { editor = Editor.EditTag(it) },
            onDelete = { actions.deleteTag(it.id) }, onDismiss = { taggingUri = null },
        )
    }
    when (val open = editor) {
        is Editor.NewFolder -> LabelEditorSheet(
            stringResource(R.string.folder_new), stringResource(R.string.folder_name_hint), stringResource(R.string.folder_create),
            onConfirm = { name, color -> editor = null; actions.createFolder(name, color, open.moveUris) }, onDismiss = { editor = null },
        )
        is Editor.EditFolder -> LabelEditorSheet(
            stringResource(R.string.folder_rename), stringResource(R.string.folder_name_hint), stringResource(R.string.folder_save),
            onConfirm = { name, color -> editor = null; actions.editFolder(open.folder.id, name, color) }, onDismiss = { editor = null },
            initialName = open.folder.name, initialColor = open.folder.color,
        )
        is Editor.NewTag -> LabelEditorSheet(
            stringResource(R.string.tag_new), stringResource(R.string.tag_name_hint), stringResource(R.string.tag_add),
            onConfirm = { name, color -> editor = null; actions.createTag(name, color, null) }, onDismiss = { editor = null },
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
        uz.bellissimo.pdfcraft.ui.components.TintedDialog(
            stringResource(R.string.remove_recent_q), onDismiss = { removing = null },
            confirm = stringResource(R.string.remove_btn), onConfirm = { actions.removeRecent(target.uri); removing = null },
            dismiss = stringResource(R.string.cancel), tone = uz.bellissimo.pdfcraft.ui.components.Tone.DANGER, icon = Icons.Default.Delete,
        ) { Text(stringResource(R.string.remove_recent_body, target.name), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

private const val FILE_TARGET = "file:"

/** The drop target key of a file, kept apart from folder ids. */
private fun fileTarget(uri: String) = FILE_TARGET + uri

/** The file a drop target key names, or null for a folder. */
private fun fileUriOf(key: String): String? = if (key.startsWith(FILE_TARGET)) key.removePrefix(FILE_TARGET) else null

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
