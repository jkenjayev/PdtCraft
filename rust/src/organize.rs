//! Page tools: Organize (reorder, turn, duplicate, delete), Extract, Split and Merge.
//!
//! The app describes the pages it wants as a plan: one entry per page of the result, naming the
//! page of the open document it comes from and how far to turn it.

use std::sync::{Arc, Mutex};

use pdfcraft_cos::{Document, SaveOptions, write_full};
use pdfcraft_organize::{Combiner, delete_pages, duplicate_pages, extract_pages, move_pages, page_count, rotate_pages};

use crate::edit::{edit_error, poisoned};
use crate::{EngineError, PdfDocument};

/// Most pages one plan or one merged document may have.
const MAX_PAGES: usize = 20_000;
/// Most files one merge accepts.
const MAX_SOURCES: usize = 200;

/// One page of the wanted result.
#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Record)]
pub struct PagePlan {
    /// 0-based page of the open document this page is a copy of.
    pub source: u32,
    /// Degrees to turn it clockwise on top of how it is turned now; a multiple of 90.
    pub turn: i32,
}

fn invalid(reason: &str) -> EngineError {
    EngineError::Edit { reason: reason.into() }
}

/// Makes the pages of `doc` those of `plan`, in that order.
fn apply_plan(doc: &mut Document, plan: &[PagePlan]) -> Result<(), EngineError> {
    let count = page_count(doc).map_err(edit_error)?;
    if plan.is_empty() {
        return Err(invalid("a document must keep at least one page"));
    }
    if plan.len() > MAX_PAGES {
        return Err(invalid("too many pages"));
    }
    if let Some(bad) = plan.iter().find(|p| p.source as usize >= count) {
        return Err(EngineError::NoSuchPage { page: bad.source });
    }
    if plan.iter().any(|p| p.turn % 90 != 0) {
        return Err(invalid("pages turn in steps of 90 degrees"));
    }

    // `order[position]` names the page standing there: below `count` a page of the document as
    // it was, above it a copy made here.
    let mut order: Vec<usize> = (0..count).collect();
    let mut wanted: Vec<usize> = Vec::with_capacity(plan.len());
    let mut used = vec![false; count];
    for item in plan {
        let source = item.source as usize;
        if !used[source] {
            used[source] = true;
            wanted.push(source);
            continue;
        }
        let at = order.iter().position(|name| *name == source).ok_or_else(poisoned)?;
        let name = order.len();
        duplicate_pages(doc, &[at], Some(name)).map_err(edit_error)?;
        order.push(name);
        wanted.push(name);
    }

    let gone: Vec<usize> = order.iter().enumerate().filter(|(_, name)| **name < count && !used[**name]).map(|(at, _)| at).collect();
    if !gone.is_empty() {
        delete_pages(doc, &gone).map_err(edit_error)?;
        order.retain(|name| *name >= count || used[*name]);
    }

    for (to, name) in wanted.iter().enumerate() {
        if order.get(to) == Some(name) {
            continue;
        }
        let from = order.iter().position(|n| n == name).ok_or_else(poisoned)?;
        move_pages(doc, &[from], to).map_err(edit_error)?;
        order.remove(from);
        order.insert(to, *name);
    }

    for degrees in [90, 180, 270] {
        let turned: Vec<usize> = plan.iter().enumerate().filter(|(_, p)| p.turn.rem_euclid(360) == degrees).map(|(at, _)| at).collect();
        if !turned.is_empty() {
            rotate_pages(doc, &turned, i64::from(degrees)).map_err(edit_error)?;
        }
    }
    Ok(())
}

fn new_file(doc: &Document) -> Result<Vec<u8>, EngineError> {
    write_full(doc, &SaveOptions::default()).map_err(edit_error)
}

#[uniffi::export]
impl PdfDocument {
    /// Organize pages: the document becomes the pages of `plan`. One undo step.
    pub fn organize(&self, plan: Vec<PagePlan>) -> Result<(), EngineError> {
        self.change(|doc, _| apply_plan(doc, &plan))?;
        let bytes = self.edit.lock().map_err(|_| poisoned())?.bytes();
        self.refresh_layout(bytes)
    }

    /// A new PDF holding the pages of `plan`. The open document is not changed.
    pub fn extract(&self, plan: Vec<PagePlan>) -> Result<Vec<u8>, EngineError> {
        let mut copy = {
            let mut state = self.edit.lock().map_err(|_| poisoned())?;
            self.document(&mut state)?.clone()
        };
        apply_plan(&mut copy, &plan)?;
        let all: Vec<usize> = (0..plan.len()).collect();
        new_file(&extract_pages(&copy, &all).map_err(edit_error)?)
    }
}

/// Joins PDFs into one, in the order they are added.
#[derive(uniffi::Object)]
pub struct PdfMerger {
    state: Mutex<Option<(Combiner, usize, usize)>>,
}

#[uniffi::export]
impl PdfMerger {
    #[uniffi::constructor]
    pub fn new() -> Arc<Self> {
        Arc::new(Self { state: Mutex::new(Some((Combiner::new(), 0, 0))) })
    }

    /// Add every page of a PDF after the pages added so far. `name` titles its bookmark.
    pub fn add(&self, name: String, bytes: Vec<u8>, password: Option<String>) -> Result<(), EngineError> {
        let mut state = self.state.lock().map_err(|_| poisoned())?;
        let (combiner, sources, pages) = state.as_mut().ok_or_else(|| invalid("the merge is already finished"))?;
        if *sources >= MAX_SOURCES {
            return Err(invalid("too many files"));
        }
        let source = Document::open_with_password(Arc::new(bytes), password.as_deref()).map_err(|e| EngineError::Invalid { reason: e.to_string() })?;
        let count = page_count(&source).map_err(edit_error)?;
        if count == 0 || *pages + count > MAX_PAGES {
            return Err(invalid(if count == 0 { "the file has no pages" } else { "too many pages" }));
        }
        let title: String = name.chars().filter(|c| !c.is_control()).take(200).collect();
        combiner.add(&title, &source, None).map_err(edit_error)?;
        *sources += 1;
        *pages += count;
        Ok(())
    }

    /// The joined PDF. The merger cannot be used afterwards.
    pub fn finish(&self) -> Result<Vec<u8>, EngineError> {
        let (combiner, sources, _) = self.state.lock().map_err(|_| poisoned())?.take().ok_or_else(|| invalid("the merge is already finished"))?;
        if sources == 0 {
            return Err(invalid("nothing was added"));
        }
        new_file(&combiner.finish().map_err(edit_error)?)
    }
}
