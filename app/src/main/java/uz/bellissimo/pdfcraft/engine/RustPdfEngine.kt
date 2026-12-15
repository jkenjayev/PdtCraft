package uz.bellissimo.pdfcraft.engine

import uniffi.pdfcraft_android.EngineException
import uniffi.pdfcraft_android.PdfDocument
import uniffi.pdfcraft_android.ReadingMode
import uz.bellissimo.pdfcraft.domain.PageColors

/** [PdfEngine] backed by the open-source PdfCraft engine (Rust), reached through UniFFI. */
class RustPdfEngine : PdfEngine {
    override fun open(bytes: ByteArray, password: String?): PdfSession = translating { RustPdfSession(PdfDocument.open(bytes, password)) }

    override fun merger(): PdfMerger = RustPdfMerger()
}

private class RustPdfMerger : PdfMerger {
    private val merger = uniffi.pdfcraft_android.PdfMerger()

    override fun add(name: String, pdf: ByteArray) = translating { merger.add(name, pdf, null) }

    override fun finish(): ByteArray = translating { merger.finish() }.also { merger.close() }
}

private class RustPdfSession(private val document: PdfDocument) : PdfSession {
    override val pageCount: Int get() = document.pageCount().toInt()
    override val title: String? = document.title()

    override fun pageSize(page: Int): PageSize = translating { document.pageSize(page.toUInt()).let { PageSize(it.width, it.height) } }

    override fun render(page: Int, widthPx: Int): PageRaster = translating {
        val bitmap = document.renderPage(page.toUInt(), widthPx.coerceAtLeast(1).toUInt())
        PageRaster(bitmap.width.toInt(), bitmap.height.toInt(), bitmap.rgba)
    }

    override fun text(page: Int): String = translating { document.pageText(page.toUInt()) }

    override val outline: List<OutlineEntry> get() = document.outline().map { OutlineEntry(it.title, it.page?.toInt(), it.depth.toInt()) }

    override fun setColors(colors: PageColors) = translating {
        document.setReadingMode(
            when (colors) {
                PageColors.Original -> ReadingMode.Original
                PageColors.Night -> ReadingMode.Night
                PageColors.YellowOnBlack -> ReadingMode.YellowOnBlack
                PageColors.GreenOnBlack -> ReadingMode.GreenOnBlack
                is PageColors.Custom -> ReadingMode.Custom(colors.text.toUInt(), colors.page.toUInt())
            },
        )
    }

    override fun find(page: Int, needle: String, caseSensitive: Boolean): List<PageMatch> = translating {
        document.findText(page.toUInt(), needle, caseSensitive).map { match -> PageMatch(match.rects.map { PageRect(it.x0, it.y0, it.x1, it.y1) }) }
    }

    override fun close() = document.close()

    private fun point(p: PagePoint) = uniffi.pdfcraft_android.PagePoint(p.x, p.y)

    private fun strokes(strokes: List<List<PagePoint>>) = strokes.map { stroke -> stroke.map(::point) }

    override fun select(page: Int, from: PagePoint, to: PagePoint, unit: SelectUnit): TextSelection? = translating {
        val bridgeUnit = when (unit) {
            SelectUnit.EXACT -> uniffi.pdfcraft_android.SelectUnit.EXACT
            SelectUnit.WORD -> uniffi.pdfcraft_android.SelectUnit.WORD
            SelectUnit.LINE -> uniffi.pdfcraft_android.SelectUnit.LINE
        }
        document.selectText(page.toUInt(), point(from), point(to), bridgeUnit)?.let { found ->
            TextSelection(page, found.start.toInt(), found.end.toInt(), found.text, found.rects.map { PageRect(it.x0, it.y0, it.x1, it.y1) })
        }
    }

    override fun addMarkup(selection: TextSelection, kind: MarkupKind, color: Int) = translating {
        val bridgeKind = when (kind) {
            MarkupKind.HIGHLIGHT -> uniffi.pdfcraft_android.MarkupKind.HIGHLIGHT
            MarkupKind.UNDERLINE -> uniffi.pdfcraft_android.MarkupKind.UNDERLINE
            MarkupKind.STRIKE -> uniffi.pdfcraft_android.MarkupKind.STRIKE
        }
        document.addMarkup(selection.page.toUInt(), selection.start.toUInt(), selection.end.toUInt(), bridgeKind, color.toUInt())
    }

    override fun addNote(page: Int, at: PagePoint, text: String, color: Int) = translating { document.addNote(page.toUInt(), point(at), text, color.toUInt()) }

    override fun addInk(page: Int, strokes: List<List<PagePoint>>, color: Int, width: Float) =
        translating { document.addInk(page.toUInt(), strokes(strokes), color.toUInt(), width) }

    override fun addText(page: Int, at: PagePoint, text: String, color: Int) = translating { document.addText(page.toUInt(), point(at), text, color.toUInt()) }

    override fun addTick(page: Int, at: PagePoint, color: Int) = translating { document.addTick(page.toUInt(), point(at), color.toUInt()) }

    override fun addSignature(page: Int, strokes: List<List<PagePoint>>, color: Int) =
        translating { document.addSignature(page.toUInt(), strokes(strokes), color.toUInt()) }

    override fun comments(): List<Comment> = translating { document.comments().map { c -> Comment(c.page.toInt(), c.index.toInt(), c.kind, c.text, c.author, c.rect?.let { PageRect(it.x0, it.y0, it.x1, it.y1) }) } }

    override fun formFields(): List<FormField> = translating {
        document.formFields().map { f ->
            FormField(
                f.name,
                when (f.kind) {
                    uniffi.pdfcraft_android.FormFieldKind.TEXT -> FormKind.TEXT
                    uniffi.pdfcraft_android.FormFieldKind.CHECK -> FormKind.CHECK
                    uniffi.pdfcraft_android.FormFieldKind.RADIO -> FormKind.RADIO
                    uniffi.pdfcraft_android.FormFieldKind.CHOICE -> FormKind.CHOICE
                },
                f.page.toInt(), PageRect(f.rect.x0, f.rect.y0, f.rect.x1, f.rect.y1), f.value, f.checked, f.state,
                f.options.map { FormOption(it.value, it.label) }, f.multiline,
            )
        }
    }

    override fun fillText(name: String, text: String) = translating { document.fillText(name, text) }

    override fun fillCheck(name: String, checked: Boolean) = translating { document.fillCheck(name, checked) }

    override fun fillRadio(name: String, state: String) = translating { document.fillRadio(name, state) }

    override fun fillChoice(name: String, value: String) = translating { document.fillChoice(name, value) }

    override fun deleteComment(comment: Comment) = translating { document.deleteComment(comment.page.toUInt(), comment.index.toUInt()) }

    override fun setCommentText(comment: Comment, text: String) = translating { document.setCommentText(comment.page.toUInt(), comment.index.toUInt(), text) }

    override val canUndo: Boolean get() = document.canUndo()
    override val canRedo: Boolean get() = document.canRedo()

    override fun undo(): Boolean = translating { document.undo() }

    override fun redo(): Boolean = translating { document.redo() }

    override val hasUnsavedChanges: Boolean get() = document.hasUnsavedChanges()

    private fun bridge(plan: List<PagePlan>) = plan.map { uniffi.pdfcraft_android.PagePlan(it.source.toUInt(), it.turn) }

    override fun organize(plan: List<PagePlan>) = translating { document.organize(bridge(plan)) }

    override fun extract(plan: List<PagePlan>): ByteArray = translating { document.extract(bridge(plan)) }

    override fun toBytes(): ByteArray = translating { document.toBytes() }

    override fun markSaved() = document.markSaved()
}

private inline fun <T> translating(block: () -> T): T = try {
    block()
} catch (e: EngineException) {
    throw when (e) {
        is EngineException.NeedsPassword -> PdfException.NeedsPassword()
        is EngineException.WrongPassword -> PdfException.WrongPassword()
        is EngineException.Invalid -> PdfException.Damaged(e.reason)
        is EngineException.Unsupported -> PdfException.Damaged(e.reason)
        is EngineException.NoSuchPage -> PdfException.RenderFailed("no page ${e.page}")
        is EngineException.Render -> PdfException.RenderFailed(e.reason)
        is EngineException.Edit -> PdfException.EditFailed(e.reason)
    }
}
