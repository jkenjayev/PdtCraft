package uz.bellissimo.pdfcraft

import android.app.Application
import android.content.Context
import uz.bellissimo.pdfcraft.data.AndroidLocaleController
import uz.bellissimo.pdfcraft.data.BookmarksStore
import uz.bellissimo.pdfcraft.data.ContentDocumentSource
import uz.bellissimo.pdfcraft.data.PrefsBookmarksStore
import uz.bellissimo.pdfcraft.data.LibraryStore
import uz.bellissimo.pdfcraft.data.PrefsLibraryStore
import uz.bellissimo.pdfcraft.data.PrefsSignatureStore
import uz.bellissimo.pdfcraft.data.SignatureStore
import uz.bellissimo.pdfcraft.data.DocumentLoader
import uz.bellissimo.pdfcraft.data.DocumentSource
import uz.bellissimo.pdfcraft.data.LocaleController
import uz.bellissimo.pdfcraft.data.PrefsRecentFilesStore
import uz.bellissimo.pdfcraft.data.PrefsSettingsStore
import uz.bellissimo.pdfcraft.data.RecentFilesStore
import uz.bellissimo.pdfcraft.data.SettingsStore
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.engine.RustPdfEngine
import uz.bellissimo.pdfcraft.engine.PdfEngine
import uz.bellissimo.pdfcraft.data.PdfPrinter
import uz.bellissimo.pdfcraft.data.AndroidPdfPrinter
import uz.bellissimo.pdfcraft.data.PdfCreator
import uz.bellissimo.pdfcraft.formats.ReflowParser
import uz.bellissimo.pdfcraft.formats.WorkbookParser
import uz.bellissimo.pdfcraft.formats.CsvParser
import uz.bellissimo.pdfcraft.formats.DocxParser
import uz.bellissimo.pdfcraft.formats.MarkdownParser
import uz.bellissimo.pdfcraft.formats.PlainTextParser
import uz.bellissimo.pdfcraft.formats.PptxParser
import uz.bellissimo.pdfcraft.formats.XlsxParser

/** The one place where implementations are chosen. Everything else depends on interfaces. */
class AppContainer(context: Context) {
    val settings: SettingsStore = PrefsSettingsStore(context.getSharedPreferences("settings", Context.MODE_PRIVATE))
    val recents: RecentFilesStore = PrefsRecentFilesStore(context.getSharedPreferences("library", Context.MODE_PRIVATE))
    val library: LibraryStore = PrefsLibraryStore(context.getSharedPreferences("folders_tags", Context.MODE_PRIVATE))
    val widgetTargets: uz.bellissimo.pdfcraft.data.WidgetTargetStore =
        uz.bellissimo.pdfcraft.data.PrefsWidgetTargetStore(context.getSharedPreferences("widgets", Context.MODE_PRIVATE))
    val bookmarks: BookmarksStore = PrefsBookmarksStore(context.getSharedPreferences("bookmarks", Context.MODE_PRIVATE))
    val signatures: SignatureStore = PrefsSignatureStore(context.getSharedPreferences("signature", Context.MODE_PRIVATE))
    val readingLog: uz.bellissimo.pdfcraft.data.ReadingLogStore =
        uz.bellissimo.pdfcraft.data.PrefsReadingLogStore(context.getSharedPreferences("reading_log", Context.MODE_PRIVATE))
    val notion = notionSync(context, readingLog, settings)
    val usage = uz.bellissimo.pdfcraft.domain.UsageTracker(
        record = readingLog::update,
        nowMs = System::currentTimeMillis,
        dayOf = { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay() },
    )
    val source: DocumentSource = ContentDocumentSource(context.contentResolver)
    val locale: LocaleController = AndroidLocaleController()
    private val engine: PdfEngine = RustPdfEngine()
    private val reflowParsers = mapOf(
        FileKind.DOCX to DocxParser(),
        FileKind.PPTX to PptxParser(),
        FileKind.TXT to PlainTextParser(),
        FileKind.MD to MarkdownParser(),
    )
    private val workbookParsers = mapOf(FileKind.XLSX to XlsxParser(), FileKind.CSV to CsvParser())
    val loader = DocumentLoader(source, engine, reflowParsers, workbookParsers)
    val printer: PdfPrinter = AndroidPdfPrinter()
    val creator = PdfCreator(source, engine, printer, reflowParsers, workbookParsers)
    val thumbnails: uz.bellissimo.pdfcraft.data.Thumbnails = uz.bellissimo.pdfcraft.data.FileThumbnails(
        java.io.File(context.filesDir, "thumbnails"),
        uz.bellissimo.pdfcraft.data.AndroidThumbnailRenderer(),
        knownUris = { recents.files.value.map { it.uri } },
    )
}

/** Notion goals and tracking; runs its calls on a background scope that lives as long as the app. */
internal fun notionSync(context: Context, readingLog: uz.bellissimo.pdfcraft.data.ReadingLogStore, settings: SettingsStore) = uz.bellissimo.pdfcraft.data.notion.NotionSync(
    prefs = context.getSharedPreferences("notion", Context.MODE_PRIVATE),
    keys = uz.bellissimo.pdfcraft.data.notion.SecretStore(context.getSharedPreferences("notion_key", Context.MODE_PRIVATE)),
    readingLog = readingLog,
    settings = settings,
    scheduler = uz.bellissimo.pdfcraft.data.notion.JobNotionScheduler(context),
    scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
    today = { java.time.LocalDate.now().toEpochDay() },
)

class PdfCraftApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // Plans (or keeps) the background Notion check the user chose.
        container.notion.restoreSchedule()
    }
}
