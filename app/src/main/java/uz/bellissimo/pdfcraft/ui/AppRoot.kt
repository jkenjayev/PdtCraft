package uz.bellissimo.pdfcraft.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.bellissimo.pdfcraft.MainViewModel
import uz.bellissimo.pdfcraft.ReaderState
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.ui.home.HomeScreen
import uz.bellissimo.pdfcraft.ui.home.GoalActions
import uz.bellissimo.pdfcraft.ui.reader.ReaderScreen
import uz.bellissimo.pdfcraft.ui.sheets.OpenFailureDialogs
import uz.bellissimo.pdfcraft.data.PdfCreator
import uz.bellissimo.pdfcraft.domain.MergeItem
import uz.bellissimo.pdfcraft.ui.tools.CreatePdfScreen
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Everything the system picker should offer: the MIME types of all supported kinds. */
private val pickerTypes: Array<String> =
    (FileKind.entries.flatMap { it.mimeTypes } + "application/octet-stream").distinct().toTypedArray()

@Composable
fun AppRoot(
    viewModel: MainViewModel, signatures: uz.bellissimo.pdfcraft.data.SignatureStore, creator: PdfCreator, onLanguage: (AppLanguage) -> Unit,
    notion: uz.bellissimo.pdfcraft.data.notion.NotionSync? = null,
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val readingLog by viewModel.readingLog.collectAsStateWithLifecycle()
    val thumbnailVersions by viewModel.thumbnailVersions.collectAsStateWithLifecycle()

    // Several files can be picked at once; each opens as a tab.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.openAll(uris.map { it.toString() })
    }
    val pickFile = { picker.launch(pickerTypes) }
    // The files Create PDF starts with while its screen is open; null when it is closed.
    var creating by remember { mutableStateOf<List<MergeItem>?>(null) }

    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(ui.incoming) {
        val shared = ui.incoming ?: return@LaunchedEffect
        creating = shared
        viewModel.takeIncoming()
        if (shared.size > 1) android.widget.Toast.makeText(context, context.getString(uz.bellissimo.pdfcraft.R.string.shared_n, shared.size), android.widget.Toast.LENGTH_SHORT).show()
    }

    // After several files were picked: what was left out over the limit, and how many failed.
    androidx.compose.runtime.LaunchedEffect(ui.openNotice) {
        val notice = ui.openNotice ?: return@LaunchedEffect
        val lines = buildList {
            if (notice.skipped > 0) add(context.getString(uz.bellissimo.pdfcraft.R.string.open_limit, notice.opened, notice.picked, notice.limit))
            if (notice.failed > 0) add(context.getString(uz.bellissimo.pdfcraft.R.string.open_failed_n, notice.failed))
        }
        if (lines.isNotEmpty()) android.widget.Toast.makeText(context, lines.joinToString("\n"), android.widget.Toast.LENGTH_LONG).show()
        viewModel.dismissOpenNotice()
    }

    creating?.let { initial ->
        CreatePdfScreen(
            initial, creator, pickerTypes + "image/*", onBack = { creating = null },
            onCreated = { uri ->
                creating = null
                viewModel.open(uri)
            },
        )
        return
    }

    when (val reader = ui.reader) {
        is ReaderState.Open -> {
            BackHandler(onBack = viewModel::closeReader)
            // A file that failed to open next to others has no home screen to say so on.
            val failed = ui.failure?.takeIf { ui.passwordFor == null }?.let { uz.bellissimo.pdfcraft.ui.sheets.openFailureText(it) }
            androidx.compose.runtime.LaunchedEffect(failed) {
                if (failed != null) {
                    android.widget.Toast.makeText(context, failed, android.widget.Toast.LENGTH_LONG).show()
                    viewModel.dismissFailure()
                }
            }
            androidx.compose.runtime.key(reader.document.uri) {
            ReaderScreen(
                document = reader.document,
                startPosition = reader.startPosition,
                settings = settings,
                onBack = viewModel::closeReader,
                onPosition = viewModel::onPosition,
                onOpenFile = pickFile,
                onSettings = viewModel::updateSettings,
                bookmarks = bookmarks[reader.document.uri].orEmpty(),
                onToggleBookmark = { page -> viewModel.toggleBookmark(reader.document.uri, page) },
                signatures = signatures,
                onMerge = { creating = listOf(MergeItem(reader.document.uri, reader.document.name)) },
                tabs = reader.tabs,
                onSwitch = viewModel::switchTo,
                onCloseFile = viewModel::closeFile,
                onSavedInPlace = viewModel::refreshThumbnail,
            )
            }
        }
        is ReaderState.Opening -> {
            BackHandler(onBack = viewModel::closeReader)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        ReaderState.Closed -> {
            androidx.compose.runtime.LaunchedEffect(recents) { viewModel.fillMissingThumbnails() }
            val thumbnails = androidx.compose.runtime.remember(thumbnailVersions) { uz.bellissimo.pdfcraft.ui.home.ThumbnailSource(thumbnailVersions, viewModel::thumbnailFile) }
            androidx.compose.runtime.CompositionLocalProvider(uz.bellissimo.pdfcraft.ui.home.LocalThumbnails provides thumbnails) {
                HomeScreen(
                    recents = recents,
                    library = library,
                    starredOnly = ui.starredOnly,
                    tagFilter = ui.tagFilter,
                    settings = settings,
                    actions = viewModel,
                    onOpenFile = pickFile,
                    onCreatePdf = { creating = emptyList() },
                    onOpenRecent = { viewModel.open(it.uri) },
                    onSettings = viewModel::updateSettings,
                    onLanguage = onLanguage,
                    readingLog = readingLog,
                    goals = GoalActions(viewModel::refreshUsage, viewModel::addGoal, viewModel::deleteGoal, notion),
                    failure = ui.failure?.takeIf { ui.passwordFor == null }?.let { uz.bellissimo.pdfcraft.ui.sheets.openFailureText(it) },
                    onDismissFailure = viewModel::dismissFailure,
                )
            }
        }
    }

    OpenFailureDialogs(
        failure = ui.failure,
        passwordFor = ui.passwordFor,
        onPassword = { uri, password -> viewModel.open(uri, password) },
        onDismiss = viewModel::dismissFailure,
    )
}
