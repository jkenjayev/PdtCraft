//! Editing: text selection, comments (markup, notes, ink, typed text, ticks, signatures), undo and
//! redo, and the bytes to save. All coordinates the app passes are in page view space: points,
//! origin top-left, y down, the same space pages are displayed in.

use std::sync::Arc;

use pdfcraft_annot::{FillMark, Markup, Meta, NewAnnotation, NoteIcon, Shape, Style};
use pdfcraft_cos::{Document, SaveOptions, write_incremental};
use pdfcraft_render::{PageInfo, PageRenderer, PageText, RenderRequest, RequestKind};

use crate::{EngineError, PdfDocument, TextRect, render_config};

/// Most undo steps kept.
const MAX_UNDO: usize = 50;
/// Most points accepted for one drawing or signature.
const MAX_INK_POINTS: usize = 20_000;
/// Longest note or typed text accepted, in characters.
const MAX_TEXT_CHARS: usize = 4_000;
const TYPED_FONT_SIZE: f64 = 12.0;

pub(crate) fn poisoned() -> EngineError {
    EngineError::Edit { reason: "the document stopped after an earlier failure".into() }
}

pub(crate) fn edit_error(e: impl std::fmt::Display) -> EngineError {
    EngineError::Edit { reason: e.to_string() }
}

/// The document as edited so far.
pub(crate) struct EditState {
    /// The bytes pages are drawn from: the file as opened plus every edit so far.
    current: Arc<Vec<u8>>,
    original: Arc<Vec<u8>>,
    /// Parsed on the first edit; reading alone never pays for it.
    doc: Option<Document>,
    undo: Vec<Document>,
    redo: Vec<Document>,
    /// Undo depth at the last save, to tell whether there is anything unsaved.
    saved_depth: Option<usize>,
    counter: u64,
    text: Option<(u32, PageText)>,
}

impl EditState {
    pub(crate) fn new(bytes: Arc<Vec<u8>>) -> Self {
        Self { current: bytes.clone(), original: bytes, doc: None, undo: Vec::new(), redo: Vec::new(), saved_depth: Some(0), counter: 0, text: None }
    }

    pub(crate) fn bytes(&self) -> Arc<Vec<u8>> {
        self.current.clone()
    }
}

/// How far a selection reaches around the touched points.
#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum SelectUnit {
    /// From one touched letter to the other.
    Exact,
    Word,
    Line,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum MarkupKind {
    Highlight,
    Underline,
    Strike,
}

/// Selected text on a page. `start..end` are positions in the page's text, to hand back to
/// [`PdfDocument::add_markup`].
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct TextSelection {
    pub start: u32,
    pub end: u32,
    pub text: String,
    pub rects: Vec<TextRect>,
}

#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct PagePoint {
    pub x: f32,
    pub y: f32,
}

/// The author written on everything the app adds, as the original app does.
const AUTHOR: &str = "PdfCraft";

/// One entry of the Comments list.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct Comment {
    pub page: u32,
    /// Position among the page's annotations; valid until the next edit.
    pub index: u32,
    /// The PDF subtype: `Highlight`, `Underline`, `StrikeOut`, `Text` (a note), `Ink`, `FreeText`, `Stamp`…
    pub kind: String,
    pub text: String,
    /// Who wrote it, when the file says.
    pub author: String,
    /// Where it sits on the page, in view space; `None` when the file gives no usable place.
    pub rect: Option<TextRect>,
}

fn rgb(color: u32) -> [f64; 3] {
    [f64::from((color >> 16) as u8) / 255.0, f64::from((color >> 8) as u8) / 255.0, f64::from(color as u8) / 255.0]
}

fn clean_text(text: &str) -> Result<String, EngineError> {
    let text = text.trim();
    if text.is_empty() {
        return Err(EngineError::Edit { reason: "the text is empty".into() });
    }
    Ok(text.chars().take(MAX_TEXT_CHARS).collect())
}

#[uniffi::export]
impl PdfDocument {
    /// The text between the letters nearest to two points on `page`, widened to `unit`.
    /// `None` when the page has no text.
    pub fn select_text(&self, page: u32, from: PagePoint, to: PagePoint, unit: SelectUnit) -> Result<Option<TextSelection>, EngineError> {
        self.with_text(page, |text| {
            let (Some(a), Some(b)) = (text.nearest(from.x, from.y), text.nearest(to.x, to.y)) else { return None };
            let (mut first, mut last) = (a.min(b), a.max(b));
            let widen = |i: usize| match unit {
                SelectUnit::Exact => None,
                SelectUnit::Word => text.word_at(i),
                SelectUnit::Line => text.line_at(i),
            };
            if let Some((s, _)) = widen(first) {
                first = first.min(s);
            }
            if let Some((_, e)) = widen(last) {
                last = last.max(e);
            }
            let range = first..(last + 1).min(text.glyphs.len());
            Some(selection(text, range))
        })
    }

    /// Highlight, underline or strike the text `start..end` of `page` (from [`Self::select_text`]).
    pub fn add_markup(&self, page: u32, start: u32, end: u32, kind: MarkupKind, color: u32) -> Result<(), EngineError> {
        let info = self.info(page)?;
        let marked = self.with_text(page, |text| {
            let range = (start as usize).min(text.glyphs.len())..(end as usize).min(text.glyphs.len());
            (!range.is_empty()).then(|| (text.line_rects(range.clone()), text.text_of(range)))
        })?;
        let Some((rects, contents)) = marked else { return Err(EngineError::Edit { reason: "no text is selected".into() }) };
        let quads = rects
            .into_iter()
            .map(|[x0, y0, x1, y1]| {
                let corner = |x: f32, y: f32| info.view_to_user(x, y).map(f64::from);
                let (tl, tr, bl, br) = (corner(x0, y0), corner(x1, y0), corner(x0, y1), corner(x1, y1));
                [tl[0], tl[1], tr[0], tr[1], bl[0], bl[1], br[0], br[1]]
            })
            .collect();
        let kind = match kind {
            MarkupKind::Highlight => Markup::Highlight,
            MarkupKind::Underline => Markup::Underline,
            MarkupKind::Strike => Markup::StrikeOut,
        };
        self.add(page, Shape::TextMarkup { kind, quads }, color, None, contents)
    }

    /// A sticky note at a point of `page`.
    pub fn add_note(&self, page: u32, at: PagePoint, text: String, color: u32) -> Result<(), EngineError> {
        let info = self.info(page)?;
        let text = clean_text(&text)?;
        self.add(page, Shape::Note { at: info.view_to_user(at.x, at.y).map(f64::from), icon: NoteIcon::default() }, color, None, text)
    }

    /// Freehand strokes on `page`; `width` is the pen width in points.
    pub fn add_ink(&self, page: u32, strokes: Vec<Vec<PagePoint>>, color: u32, width: f32) -> Result<(), EngineError> {
        let strokes = self.user_strokes(page, strokes)?;
        self.add(page, Shape::Ink { strokes }, color, Some(f64::from(width.clamp(0.5, 12.0))), String::new())
    }

    /// Text typed onto `page`, its first line starting at `at`.
    pub fn add_text(&self, page: u32, at: PagePoint, text: String, color: u32) -> Result<(), EngineError> {
        let info = self.info(page)?;
        let text = clean_text(&text)?;
        let lines = text.lines().count().max(1) as f32;
        let longest = text.lines().map(|l| l.chars().count()).max().unwrap_or(1) as f32;
        let size = TYPED_FONT_SIZE as f32;
        let width = (longest * size * 0.62 + 8.0).min((info.width - at.x).max(size * 4.0));
        let wraps = (longest * size * 0.62 / width.max(1.0)).ceil().max(1.0);
        let height = lines * wraps * size * 1.35 + 6.0;
        let rect = info.view_rect_to_user([at.x, at.y, at.x + width, at.y + height]).map(f64::from);
        self.add(page, Shape::Typewriter { rect, font_size: TYPED_FONT_SIZE }, color, None, text)
    }

    /// A tick centred on a point of `page`.
    pub fn add_tick(&self, page: u32, at: PagePoint, color: u32) -> Result<(), EngineError> {
        let info = self.info(page)?;
        let rect = FillMark::Check.rect_at(info.view_to_user(at.x, at.y).map(f64::from), i64::from(info.rotation));
        self.add(page, Shape::Mark { rect, mark: FillMark::Check }, color, None, String::new())
    }

    /// A drawn signature; the strokes are already placed where it should sit on `page`.
    pub fn add_signature(&self, page: u32, strokes: Vec<Vec<PagePoint>>, color: u32) -> Result<(), EngineError> {
        let strokes = self.user_strokes(page, strokes)?;
        self.add(page, Shape::Signature { strokes }, color, None, String::new())
    }

    /// Notes and marks in the document, in page order. Replies and pop-ups are left out.
    pub fn comments(&self) -> Result<Vec<Comment>, EngineError> {
        let mut state = self.edit.lock().map_err(|_| poisoned())?;
        let doc = self.document(&mut state)?;
        let found: Vec<_> = pdfcraft_annot::summaries(doc)
            .into_iter()
            .filter(|s| pdfcraft_annot::is_comment_subtype(&s.subtype) && s.parent.is_none())
            .collect();
        drop(state);
        Ok(found
            .into_iter()
            .map(|s| {
                let rect = u32::try_from(s.page).ok().and_then(|page| self.info(page).ok()).and_then(|info| {
                    let [x0, y0, x1, y1] = s.rect;
                    let (a, b) = (info.user_to_view(x0, y0), info.user_to_view(x1, y1));
                    let rect = TextRect { x0: a[0].min(b[0]), y0: a[1].min(b[1]), x1: a[0].max(b[0]), y1: a[1].max(b[1]) };
                    [rect.x0, rect.y0, rect.x1, rect.y1].iter().all(|v| v.is_finite()).then_some(rect)
                });
                Comment {
                    page: s.page as u32,
                    index: s.index as u32,
                    kind: s.subtype,
                    text: s.contents.unwrap_or_default(),
                    author: s.author.unwrap_or_default().chars().take(200).collect(),
                    rect,
                }
            })
            .collect())
    }

    pub fn delete_comment(&self, page: u32, index: u32) -> Result<(), EngineError> {
        self.change(|doc, _| pdfcraft_annot::delete_annotation(doc, page as usize, index as usize).map_err(edit_error))
    }

    /// Replace the text of a note or mark.
    pub fn set_comment_text(&self, page: u32, index: u32, text: String) -> Result<(), EngineError> {
        let text: String = text.trim().chars().take(MAX_TEXT_CHARS).collect();
        self.change(|doc, meta| pdfcraft_annot::set_contents(doc, page as usize, index as usize, &text, &meta).map_err(edit_error))
    }

    pub fn can_undo(&self) -> bool {
        self.edit.lock().map(|s| !s.undo.is_empty()).unwrap_or(false)
    }

    pub fn can_redo(&self) -> bool {
        self.edit.lock().map(|s| !s.redo.is_empty()).unwrap_or(false)
    }

    /// Take back the last change. Returns whether there was one.
    pub fn undo(&self) -> Result<bool, EngineError> {
        self.step(|state| {
            let Some(previous) = state.undo.pop() else { return false };
            if let Some(now) = state.doc.replace(previous) {
                state.redo.push(now);
            }
            true
        })
    }

    pub fn redo(&self) -> Result<bool, EngineError> {
        self.step(|state| {
            let Some(next) = state.redo.pop() else { return false };
            if let Some(now) = state.doc.replace(next) {
                state.undo.push(now);
            }
            true
        })
    }

    /// Whether there are changes that [`Self::mark_saved`] has not been told about.
    pub fn has_unsaved_changes(&self) -> bool {
        self.edit.lock().map(|s| s.saved_depth != Some(s.undo.len())).unwrap_or(false)
    }

    /// The whole document with every change so far, ready to be written to a file.
    pub fn to_bytes(&self) -> Result<Vec<u8>, EngineError> {
        Ok(self.edit.lock().map_err(|_| poisoned())?.current.as_ref().clone())
    }

    /// The app wrote [`Self::to_bytes`] to a file.
    pub fn mark_saved(&self) {
        if let Ok(mut state) = self.edit.lock() {
            state.saved_depth = Some(state.undo.len());
        }
    }
}

fn selection(text: &PageText, range: std::ops::Range<usize>) -> TextSelection {
    TextSelection {
        start: range.start as u32,
        end: range.end as u32,
        text: text.text_of(range.clone()),
        rects: text.line_rects(range).into_iter().map(|[x0, y0, x1, y1]| TextRect { x0, y0, x1, y1 }).collect(),
    }
}

impl PdfDocument {
    pub(crate) fn info(&self, page: u32) -> Result<PageInfo, EngineError> {
        self.layout()?.geometry.get(page as usize).cloned().ok_or(EngineError::NoSuchPage { page })
    }

    /// Runs `f` on the text of `page`, extracting it once and remembering the last page asked for.
    fn with_text<T>(&self, page: u32, f: impl FnOnce(&PageText) -> Option<T>) -> Result<Option<T>, EngineError> {
        self.info(page)?;
        let mut state = self.edit.lock().map_err(|_| poisoned())?;
        if state.text.as_ref().map(|(p, _)| *p) != Some(page) {
            let request = RenderRequest { page: page as usize, kind: RequestKind::Text, scale: 1.0, ..RenderRequest::default() };
            let rendered = self.lock()?.render(request);
            if let Some(reason) = rendered.error {
                return Err(EngineError::Render { reason });
            }
            state.text = Some((page, rendered.text.map(|t| (*t).clone()).unwrap_or_default()));
        }
        Ok(state.text.as_ref().and_then(|(_, text)| if text.glyphs.is_empty() { None } else { f(text) }))
    }

    fn user_strokes(&self, page: u32, strokes: Vec<Vec<PagePoint>>) -> Result<Vec<Vec<[f64; 2]>>, EngineError> {
        let info = self.info(page)?;
        let total: usize = strokes.iter().map(Vec::len).sum();
        if total == 0 || total > MAX_INK_POINTS {
            return Err(EngineError::Edit { reason: "the drawing is empty or too long".into() });
        }
        Ok(strokes
            .into_iter()
            .filter(|s| !s.is_empty())
            .map(|s| s.into_iter().filter(|p| p.x.is_finite() && p.y.is_finite()).map(|p| info.view_to_user(p.x, p.y).map(f64::from)).collect())
            .collect())
    }

    fn add(&self, page: u32, shape: Shape, color: u32, width: Option<f64>, contents: String) -> Result<(), EngineError> {
        let mut style = Style::default_for(&shape);
        style.color = rgb(color);
        if let Some(width) = width {
            style.width = width;
        }
        let new = NewAnnotation { page: page as usize, shape, style, contents, author: AUTHOR.to_owned() };
        self.change(|doc, meta| pdfcraft_annot::add_annotation(doc, &new, &meta).map(|_| ()).map_err(edit_error))
    }

    pub(crate) fn document<'a>(&self, state: &'a mut EditState) -> Result<&'a mut Document, EngineError> {
        if state.doc.is_none() {
            state.doc = Some(Document::open_with_password(state.original.clone(), self.password.as_deref()).map_err(edit_error)?);
        }
        state.doc.as_mut().ok_or_else(poisoned)
    }

    /// Applies one change as one undo step and redraws from the result. A failed change leaves
    /// the document as it was.
    pub(crate) fn change(&self, f: impl FnOnce(&mut Document, Meta) -> Result<(), EngineError>) -> Result<(), EngineError> {
        let mut state = self.edit.lock().map_err(|_| poisoned())?;
        state.counter += 1;
        let meta = Meta { date: None, id: format!("pdfcraft-{}-{}", state.original.len(), state.counter) };
        let before = self.document(&mut state)?.clone();
        let mut after = before.clone();
        f(&mut after, meta)?;
        let bytes = write_incremental(&after, &SaveOptions::default()).map_err(edit_error)?;
        state.doc = Some(after);
        state.undo.push(before);
        if state.undo.len() > MAX_UNDO {
            state.undo.remove(0);
            state.saved_depth = state.saved_depth.and_then(|d| d.checked_sub(1));
        }
        state.redo.clear();
        self.show(&mut state, bytes)
    }

    fn step(&self, f: impl FnOnce(&mut EditState) -> bool) -> Result<bool, EngineError> {
        let mut state = self.edit.lock().map_err(|_| poisoned())?;
        if !f(&mut state) {
            return Ok(false);
        }
        let bytes = match &state.doc {
            Some(doc) => write_incremental(doc, &SaveOptions::default()).map_err(edit_error)?,
            None => state.original.as_ref().clone(),
        };
        self.show(&mut state, bytes)?;
        // The step may have been a page change: the page list is read again.
        self.refresh_layout(state.current.clone())?;
        Ok(true)
    }

    fn show(&self, state: &mut EditState, bytes: Vec<u8>) -> Result<(), EngineError> {
        state.current = Arc::new(bytes);
        state.text = None;
        let mode = *self.mode.lock().map_err(|_| poisoned())?;
        *self.lock()? = PageRenderer::new(state.current.clone(), render_config(self.password.clone(), mode));
        Ok(())
    }
}
