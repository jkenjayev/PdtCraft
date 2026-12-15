//! Bridge between the Android app and the PdfCraft engine.
//!
//! The app never touches engine types: it sees the small surface declared here, exported to
//! Kotlin through UniFFI. Nothing in this crate performs I/O; the app hands over file bytes.

use std::sync::{Arc, Mutex};

use pdfcraft_render::{OpenError, OutlineItem, PageRenderer, ReadingColors, ReadingParams, RenderConfig, RenderRequest, RequestKind, inspect};

mod edit;
mod form;
mod organize;

pub use edit::{Comment, MarkupKind, PagePoint, SelectUnit, TextSelection};
pub use form::{FormField, FormFieldKind, FormOption};
pub use organize::{PagePlan, PdfMerger};

uniffi::setup_scaffolding!();

/// Largest raster side the bridge returns, in pixels. Keeps one page bitmap within phone memory.
pub const MAX_BITMAP_SIDE: u32 = 4096;

/// Why a document could not be opened or a page could not be produced.
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum EngineError {
    #[error("the document is protected by a password")]
    NeedsPassword,
    #[error("the password is incorrect")]
    WrongPassword,
    #[error("the file is not a readable PDF: {reason}")]
    Invalid { reason: String },
    #[error("unsupported document: {reason}")]
    Unsupported { reason: String },
    #[error("page {page} does not exist")]
    NoSuchPage { page: u32 },
    #[error("the page could not be rendered: {reason}")]
    Render { reason: String },
    #[error("the document could not be changed: {reason}")]
    Edit { reason: String },
}

impl From<OpenError> for EngineError {
    fn from(e: OpenError) -> Self {
        match e {
            OpenError::NeedsPassword => Self::NeedsPassword,
            OpenError::WrongPassword => Self::WrongPassword,
            OpenError::Invalid(reason) => Self::Invalid { reason },
            OpenError::Unsupported(reason) => Self::Unsupported { reason },
        }
    }
}

/// Displayed page size in PDF points, after rotation.
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct PageSize {
    pub width: f32,
    pub height: f32,
}

/// A rendered page: premultiplied RGBA8, row-major (Android's `ARGB_8888` buffer layout).
#[derive(Debug, uniffi::Record)]
pub struct PageBitmap {
    pub width: u32,
    pub height: u32,
    pub rgba: Vec<u8>,
}

/// How pages are coloured for reading. Display only; the document is never changed.
#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum ReadingMode {
    Original,
    /// White on black.
    Night,
    YellowOnBlack,
    GreenOnBlack,
    /// Colours as `0xRRGGBB`.
    Custom { text: u32, background: u32 },
}

impl ReadingMode {
    fn colors(self) -> ReadingColors {
        fn rgb(v: u32) -> [u8; 3] {
            [(v >> 16) as u8, (v >> 8) as u8, v as u8]
        }
        match self {
            Self::Original => ReadingColors::default(),
            Self::Night => ReadingColors::WHITE_ON_BLACK,
            Self::YellowOnBlack => ReadingColors::YELLOW_ON_BLACK,
            Self::GreenOnBlack => ReadingColors::GREEN_ON_BLACK,
            Self::Custom { text, background } => {
                ReadingColors { params: Some(ReadingParams { text: rgb(text), background: rgb(background), only_black: false, line_art: true }) }
            }
        }
    }
}

/// One line of the table of contents, flattened: `depth` 0 is the top level.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct OutlineEntry {
    pub title: String,
    /// 0-based target page, when the entry points at one.
    pub page: Option<u32>,
    pub depth: u32,
}

/// A rectangle on a page in points, origin top-left, y down (the space pages are displayed in).
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct TextRect {
    pub x0: f32,
    pub y0: f32,
    pub x1: f32,
    pub y1: f32,
}

/// One search hit: a rectangle per line it spans.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct TextMatch {
    pub rects: Vec<TextRect>,
}

/// Most outline entries handed to the app; deeper or longer outlines are cut off.
pub const MAX_OUTLINE_ENTRIES: usize = 5_000;
/// Most hits reported for one page.
pub const MAX_MATCHES_PER_PAGE: usize = 500;

fn flatten_outline(items: &[OutlineItem], depth: u32, out: &mut Vec<OutlineEntry>) {
    for item in items {
        if out.len() >= MAX_OUTLINE_ENTRIES {
            return;
        }
        out.push(OutlineEntry { title: item.title.trim().to_string(), page: item.page.map(|p| p as u32), depth });
        flatten_outline(&item.children, depth + 1, out);
    }
}

/// An opened PDF document.
#[derive(uniffi::Object)]
pub struct PdfDocument {
    password: Option<Arc<str>>,
    renderer: Mutex<PageRenderer>,
    edit: Mutex<edit::EditState>,
    mode: Mutex<ReadingMode>,
    /// What the pages look like now; replaced when pages are moved, removed or turned.
    layout: Mutex<Layout>,
    title: Option<String>,
}

/// The page list and table of contents of the document as it is now.
pub(crate) struct Layout {
    pub(crate) geometry: Vec<pdfcraft_render::PageInfo>,
    pages: Vec<PageSize>,
    outline: Vec<OutlineEntry>,
}

impl Layout {
    fn read(bytes: Arc<Vec<u8>>, password: Option<&str>) -> Result<(Self, Option<String>), EngineError> {
        let info = inspect(bytes, password)?;
        let pages: Vec<PageSize> = info.pages.iter().map(|p| PageSize { width: p.width, height: p.height }).collect();
        if pages.is_empty() {
            return Err(EngineError::Invalid { reason: "the document has no pages".into() });
        }
        let mut outline = Vec::new();
        flatten_outline(&info.outline, 0, &mut outline);
        Ok((Self { geometry: info.pages, pages, outline }, info.title.filter(|t| !t.trim().is_empty())))
    }
}

#[uniffi::export]
impl PdfDocument {
    /// Open a PDF from its bytes. `password` is only needed for protected documents.
    #[uniffi::constructor]
    pub fn open(bytes: Vec<u8>, password: Option<String>) -> Result<Arc<Self>, EngineError> {
        let bytes = Arc::new(bytes);
        let (layout, title) = Layout::read(bytes.clone(), password.as_deref())?;
        let password: Option<Arc<str>> = password.map(Arc::from);
        let renderer = PageRenderer::new(bytes.clone(), render_config(password.clone(), ReadingMode::Original));
        Ok(Arc::new(Self {
            password,
            renderer: Mutex::new(renderer),
            edit: Mutex::new(edit::EditState::new(bytes)),
            mode: Mutex::new(ReadingMode::Original),
            layout: Mutex::new(layout),
            title,
        }))
    }

    /// Choose the reading colours pages are drawn with from now on.
    pub fn set_reading_mode(&self, mode: ReadingMode) -> Result<(), EngineError> {
        *self.mode.lock().map_err(|_| edit::poisoned())? = mode;
        let bytes = self.edit.lock().map_err(|_| edit::poisoned())?.bytes();
        *self.lock()? = PageRenderer::new(bytes, render_config(self.password.clone(), mode));
        Ok(())
    }

    /// The document's table of contents, flattened in reading order. Empty when it has none.
    pub fn outline(&self) -> Vec<OutlineEntry> {
        self.layout().map(|l| l.outline.clone()).unwrap_or_default()
    }

    /// Find `needle` on `page` (0-based). An empty needle finds nothing.
    pub fn find_text(&self, page: u32, needle: String, case_sensitive: bool) -> Result<Vec<TextMatch>, EngineError> {
        self.page_size(page)?;
        if needle.trim().is_empty() {
            return Ok(Vec::new());
        }
        let request = RenderRequest { page: page as usize, kind: RequestKind::Text, scale: 1.0, ..RenderRequest::default() };
        let rendered = self.lock()?.render(request);
        if let Some(reason) = rendered.error {
            return Err(EngineError::Render { reason });
        }
        let Some(text) = rendered.text else { return Ok(Vec::new()) };
        let hits = text.find_opts_limited(&needle, case_sensitive, false, MAX_MATCHES_PER_PAGE);
        Ok(hits
            .into_iter()
            .map(|range| TextMatch { rects: text.line_rects(range).into_iter().map(|[x0, y0, x1, y1]| TextRect { x0, y0, x1, y1 }).collect() })
            .collect())
    }

    pub fn page_count(&self) -> u32 {
        self.layout().map(|l| l.pages.len() as u32).unwrap_or(0)
    }

    /// The document title from its metadata, when it has one.
    pub fn title(&self) -> Option<String> {
        self.title.clone()
    }

    pub fn page_size(&self, page: u32) -> Result<PageSize, EngineError> {
        self.layout()?.pages.get(page as usize).copied().ok_or(EngineError::NoSuchPage { page })
    }

    /// Render `page` (0-based) so that it is `width_px` wide, capped at [`MAX_BITMAP_SIDE`].
    pub fn render_page(&self, page: u32, width_px: u32) -> Result<PageBitmap, EngineError> {
        let size = self.page_size(page)?;
        let scale = fit_scale(size, width_px);
        let request = RenderRequest { page: page as usize, kind: RequestKind::Pixels, scale, ..RenderRequest::default() };
        let rendered = self.lock()?.render(request);
        if let Some(reason) = rendered.error {
            return Err(EngineError::Render { reason });
        }
        let rgba: &[u8] = rendered.rgba.as_ref();
        Ok(PageBitmap { width: rendered.width, height: rendered.height, rgba: rgba.to_vec() })
    }

    /// The plain text of `page` (0-based), empty when the page has none.
    pub fn page_text(&self, page: u32) -> Result<String, EngineError> {
        self.page_size(page)?;
        let request = RenderRequest { page: page as usize, kind: RequestKind::Text, scale: 1.0, ..RenderRequest::default() };
        let rendered = self.lock()?.render(request);
        if let Some(reason) = rendered.error {
            return Err(EngineError::Render { reason });
        }
        Ok(rendered.text.map(|t| t.plain_text()).unwrap_or_default())
    }
}

impl PdfDocument {
    pub(crate) fn layout(&self) -> Result<std::sync::MutexGuard<'_, Layout>, EngineError> {
        self.layout.lock().map_err(|_| edit::poisoned())
    }

    /// Reads the page list again after the pages themselves changed.
    pub(crate) fn refresh_layout(&self, bytes: Arc<Vec<u8>>) -> Result<(), EngineError> {
        let (layout, _) = Layout::read(bytes, self.password.as_deref())?;
        *self.layout()? = layout;
        Ok(())
    }

    fn lock(&self) -> Result<std::sync::MutexGuard<'_, PageRenderer>, EngineError> {
        self.renderer.lock().map_err(|_| EngineError::Render { reason: "the renderer stopped after an earlier failure".into() })
    }
}

fn render_config(password: Option<Arc<str>>, mode: ReadingMode) -> RenderConfig {
    RenderConfig { password, reading_colors: mode.colors(), ..RenderConfig::default() }
}

/// Device pixels per point that make a page `width_px` wide without exceeding the side cap.
pub fn fit_scale(size: PageSize, width_px: u32) -> f32 {
    let width = size.width.max(1.0);
    let height = size.height.max(1.0);
    let wanted = width_px.clamp(1, MAX_BITMAP_SIDE) as f32 / width;
    let cap = MAX_BITMAP_SIDE as f32 / height;
    wanted.min(cap)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fit_scale_matches_requested_width() {
        let scale = fit_scale(PageSize { width: 600.0, height: 800.0 }, 1200);
        assert!((scale - 2.0).abs() < 1e-6);
    }

    #[test]
    fn fit_scale_caps_tall_pages() {
        let scale = fit_scale(PageSize { width: 100.0, height: 10_000.0 }, 1000);
        assert!(scale * 10_000.0 <= MAX_BITMAP_SIDE as f32 + 0.5);
    }

    #[test]
    fn fit_scale_survives_degenerate_sizes() {
        let scale = fit_scale(PageSize { width: 0.0, height: 0.0 }, 0);
        assert!(scale.is_finite() && scale > 0.0);
    }
}
