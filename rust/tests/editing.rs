//! Editing through the bridge: selection, comments, undo/redo and saving.

use pdfcraft_android::{EngineError, MarkupKind, PagePoint, PdfDocument, SelectUnit};

/// A one-page 300×200 pt PDF with two lines of Helvetica text.
fn text_pdf() -> Vec<u8> {
    let content = "BT /F1 18 Tf 30 150 Td (Hello brave world) Tj 0 -40 Td (Second line) Tj ET";
    let objects = [
        "<< /Type /Catalog /Pages 2 0 R >>".to_string(),
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>".to_string(),
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 200] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>".to_string(),
        format!("<< /Length {} >>\nstream\n{}\nendstream", content.len(), content),
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>".to_string(),
    ];
    let mut out = b"%PDF-1.4\n".to_vec();
    let mut offsets = Vec::new();
    for (i, body) in objects.iter().enumerate() {
        offsets.push(out.len());
        out.extend_from_slice(format!("{} 0 obj\n{}\nendobj\n", i + 1, body).as_bytes());
    }
    let xref = out.len();
    out.extend_from_slice(format!("xref\n0 {}\n0000000000 65535 f \n", objects.len() + 1).as_bytes());
    for off in offsets {
        out.extend_from_slice(format!("{off:010} 00000 n \n").as_bytes());
    }
    out.extend_from_slice(format!("trailer\n<< /Size {} /Root 1 0 R >>\nstartxref\n{}\n%%EOF\n", objects.len() + 1, xref).as_bytes());
    out
}

fn open() -> std::sync::Arc<PdfDocument> {
    PdfDocument::open(text_pdf(), None).expect("sample opens")
}

/// A point inside the word "brave" (baseline at y = 200 - 150 = 50 in view space).
const ON_BRAVE: PagePoint = PagePoint { x: 95.0, y: 44.0 };

#[test]
fn a_long_press_selects_the_word_and_a_line() {
    let doc = open();
    let word = doc.select_text(0, ON_BRAVE, ON_BRAVE, SelectUnit::Word).expect("selects").expect("has text");
    assert_eq!(word.text, "brave");
    assert_eq!(word.rects.len(), 1);
    let line = doc.select_text(0, ON_BRAVE, ON_BRAVE, SelectUnit::Line).expect("selects").expect("has text");
    assert_eq!(line.text, "Hello brave world");
    let both = doc.select_text(0, ON_BRAVE, PagePoint { x: 60.0, y: 85.0 }, SelectUnit::Word).expect("selects").expect("has text");
    assert!(both.text.starts_with("brave world"), "{}", both.text);
    assert!(both.text.ends_with("Second"), "{}", both.text);
    assert_eq!(both.rects.len(), 2);
}

#[test]
fn a_highlight_is_listed_drawn_and_undone() {
    let doc = open();
    assert!(doc.comments().expect("lists").is_empty());
    assert!(!doc.has_unsaved_changes());
    let before = doc.render_page(0, 300).expect("renders").rgba;

    let word = doc.select_text(0, ON_BRAVE, ON_BRAVE, SelectUnit::Word).expect("selects").expect("has text");
    doc.add_markup(0, word.start, word.end, MarkupKind::Highlight, 0xFFEB3B).expect("highlights");

    let comments = doc.comments().expect("lists");
    assert_eq!(comments.len(), 1);
    assert_eq!((comments[0].kind.as_str(), comments[0].text.as_str(), comments[0].page), ("Highlight", "brave", 0));
    assert!(doc.has_unsaved_changes() && doc.can_undo() && !doc.can_redo());
    let marked = doc.render_page(0, 300).expect("renders").rgba;
    assert_ne!(before, marked, "the highlight is drawn");

    assert!(doc.undo().expect("undoes"));
    assert!(doc.comments().expect("lists").is_empty());
    assert_eq!(before, doc.render_page(0, 300).expect("renders").rgba);
    assert!(!doc.has_unsaved_changes() && doc.can_redo());

    assert!(doc.redo().expect("redoes"));
    assert_eq!(doc.comments().expect("lists").len(), 1);
    assert!(doc.undo().expect("undoes"));
    assert!(!doc.undo().expect("nothing left"));
}

#[test]
fn every_tool_adds_one_comment_and_the_saved_file_keeps_them() {
    let doc = open();
    let word = doc.select_text(0, ON_BRAVE, ON_BRAVE, SelectUnit::Word).expect("selects").expect("has text");
    doc.add_markup(0, word.start, word.end, MarkupKind::Underline, 0x1E88E5).expect("underline");
    doc.add_markup(0, word.start, word.end, MarkupKind::Strike, 0xE53935).expect("strike");
    doc.add_note(0, PagePoint { x: 200.0, y: 20.0 }, "  remember this  ".into(), 0xFFEB3B).expect("note");
    let stroke = vec![PagePoint { x: 20.0, y: 120.0 }, PagePoint { x: 60.0, y: 140.0 }, PagePoint { x: 90.0, y: 125.0 }];
    doc.add_ink(0, vec![stroke.clone()], 0x1E88E5, 2.0).expect("ink");
    doc.add_text(0, PagePoint { x: 150.0, y: 120.0 }, "typed".into(), 0x000000).expect("text");
    doc.add_tick(0, PagePoint { x: 250.0, y: 150.0 }, 0x000000).expect("tick");
    doc.add_signature(0, vec![stroke], 0x000000).expect("signature");

    let kinds: Vec<String> = doc.comments().expect("lists").into_iter().map(|c| c.kind).collect();
    assert_eq!(kinds.len(), 7, "{kinds:?}");
    for wanted in ["Underline", "StrikeOut", "Text", "Ink", "FreeText", "Stamp"] {
        assert!(kinds.iter().any(|k| k == wanted), "missing {wanted} in {kinds:?}");
    }
    let note = doc.comments().expect("lists").into_iter().find(|c| c.kind == "Text").expect("note");
    assert_eq!(note.text, "remember this");

    let saved = doc.to_bytes().expect("bytes");
    doc.mark_saved();
    assert!(!doc.has_unsaved_changes());
    let reopened = PdfDocument::open(saved, None).expect("saved file opens");
    assert_eq!(reopened.comments().expect("lists").len(), 7);
}

#[test]
fn notes_can_be_edited_and_deleted() {
    let doc = open();
    doc.add_note(0, PagePoint { x: 200.0, y: 20.0 }, "first".into(), 0xFFEB3B).expect("note");
    let note = doc.comments().expect("lists").remove(0);
    // The note says where it is, so a tap on its marker can find it.
    let spot = note.rect.expect("a note has a place");
    assert!(spot.x0 <= 205.0 && spot.x1 >= 195.0 && spot.y0 <= 25.0 && spot.y1 >= 15.0, "{spot:?}");
    assert_eq!(note.author, "PdfCraft");
    doc.set_comment_text(note.page, note.index, "second".into()).expect("edits");
    assert_eq!(doc.comments().expect("lists")[0].text, "second");
    let note = doc.comments().expect("lists").remove(0);
    doc.delete_comment(note.page, note.index).expect("deletes");
    assert!(doc.comments().expect("lists").is_empty());
    assert!(doc.undo().expect("undoes"));
    assert_eq!(doc.comments().expect("lists").len(), 1);
}

#[test]
fn bad_input_is_refused_and_changes_nothing() {
    let doc = open();
    assert!(matches!(doc.add_note(0, PagePoint { x: 1.0, y: 1.0 }, "   ".into(), 0), Err(EngineError::Edit { .. })));
    assert!(matches!(doc.add_ink(0, vec![], 0, 2.0), Err(EngineError::Edit { .. })));
    assert!(matches!(doc.add_markup(0, 5, 5, MarkupKind::Highlight, 0), Err(EngineError::Edit { .. })));
    assert!(matches!(doc.add_tick(7, PagePoint { x: 1.0, y: 1.0 }, 0), Err(EngineError::NoSuchPage { page: 7 })));
    assert!(matches!(doc.delete_comment(0, 3), Err(EngineError::Edit { .. })));
    assert!(doc.comments().expect("lists").is_empty());
    assert!(!doc.can_undo() && !doc.has_unsaved_changes());
}
