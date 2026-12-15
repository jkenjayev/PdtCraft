//! Organize, Extract and Merge through the bridge.

use pdfcraft_android::{EngineError, PagePlan, PdfDocument, PdfMerger};

/// A PDF whose pages are `widths[i]` × 200 pt and say "Page <i + 1>".
fn pages_pdf(widths: &[u32]) -> Vec<u8> {
    let n = widths.len();
    let kids: Vec<String> = (0..n).map(|i| format!("{} 0 R", 4 + 2 * i)).collect();
    let mut objects = vec![
        "<< /Type /Catalog /Pages 2 0 R >>".to_string(),
        format!("<< /Type /Pages /Kids [{}] /Count {} >>", kids.join(" "), n),
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>".to_string(),
    ];
    for (i, width) in widths.iter().enumerate() {
        let content = format!("BT /F1 18 Tf 30 150 Td (Page {}) Tj ET", i + 1);
        objects.push(format!("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {} 200] /Contents {} 0 R /Resources << /Font << /F1 3 0 R >> >> >>", width, 5 + 2 * i));
        objects.push(format!("<< /Length {} >>\nstream\n{}\nendstream", content.len(), content));
    }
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

fn open(widths: &[u32]) -> std::sync::Arc<PdfDocument> {
    PdfDocument::open(pages_pdf(widths), None).expect("sample opens")
}

fn keep(source: u32) -> PagePlan {
    PagePlan { source, turn: 0 }
}

fn texts(doc: &PdfDocument) -> Vec<String> {
    (0..doc.page_count()).map(|p| doc.page_text(p).expect("text").trim().to_string()).collect()
}

#[test]
fn a_plan_reorders_duplicates_deletes_and_turns() {
    let doc = open(&[300, 310, 320, 330]);
    // Page 3 first, page 1 twice (the second turned), page 2 gone, page 4 last.
    doc.organize(vec![keep(2), keep(0), PagePlan { source: 0, turn: 90 }, keep(3)]).expect("organizes");
    assert_eq!(texts(&doc), ["Page 3", "Page 1", "Page 1", "Page 4"]);
    assert_eq!(doc.page_size(0).expect("size").width, 320.0);
    let turned = doc.page_size(2).expect("size");
    assert_eq!((turned.width, turned.height), (200.0, 300.0));
    assert!(doc.has_unsaved_changes());

    let saved = PdfDocument::open(doc.to_bytes().expect("bytes"), None).expect("the result reopens");
    assert_eq!(texts(&saved), ["Page 3", "Page 1", "Page 1", "Page 4"]);
}

#[test]
fn organize_is_one_undo_step() {
    let doc = open(&[300, 310, 320]);
    doc.organize(vec![keep(2)]).expect("organizes");
    assert_eq!(doc.page_count(), 1);
    assert!(doc.undo().expect("undoes"));
    assert_eq!(texts(&doc), ["Page 1", "Page 2", "Page 3"]);
    assert!(!doc.has_unsaved_changes());
    assert!(doc.redo().expect("redoes"));
    assert_eq!(texts(&doc), ["Page 3"]);
}

#[test]
fn turning_back_and_negative_turns_work() {
    let doc = open(&[300]);
    doc.organize(vec![PagePlan { source: 0, turn: -90 }]).expect("turns left");
    assert_eq!(doc.page_size(0).expect("size").width, 200.0);
    doc.organize(vec![PagePlan { source: 0, turn: 450 }]).expect("turns right");
    assert_eq!(doc.page_size(0).expect("size").width, 300.0);
}

#[test]
fn bad_plans_are_refused_and_change_nothing() {
    let doc = open(&[300, 310]);
    assert!(matches!(doc.organize(vec![]), Err(EngineError::Edit { .. })));
    assert!(matches!(doc.organize(vec![keep(2)]), Err(EngineError::NoSuchPage { page: 2 })));
    assert!(matches!(doc.organize(vec![PagePlan { source: 0, turn: 45 }]), Err(EngineError::Edit { .. })));
    assert!(matches!(doc.extract(vec![keep(9)]), Err(EngineError::NoSuchPage { page: 9 })));
    assert_eq!(texts(&doc), ["Page 1", "Page 2"]);
    assert!(!doc.has_unsaved_changes());
}

#[test]
fn extract_makes_a_new_file_and_leaves_the_document_alone() {
    let doc = open(&[300, 310, 320]);
    let part = doc.extract(vec![keep(1), keep(2)]).expect("extracts");
    assert_eq!(texts(&PdfDocument::open(part, None).expect("part opens")), ["Page 2", "Page 3"]);
    assert_eq!(doc.page_count(), 3);
    assert!(!doc.has_unsaved_changes());
}

#[test]
fn merge_joins_files_in_order() {
    let merger = PdfMerger::new();
    merger.add("a.pdf".into(), pages_pdf(&[300, 310]), None).expect("adds");
    merger.add("b.pdf".into(), pages_pdf(&[400]), None).expect("adds");
    let merged = PdfDocument::open(merger.finish().expect("finishes"), None).expect("merged opens");
    assert_eq!(texts(&merged), ["Page 1", "Page 2", "Page 1"]);
    assert_eq!(merged.page_size(2).expect("size").width, 400.0);
}

#[test]
fn merge_refuses_what_is_not_a_pdf_and_empty_or_finished_merges() {
    let merger = PdfMerger::new();
    assert!(merger.add("x.pdf".into(), b"not a pdf".to_vec(), None).is_err());
    assert!(matches!(merger.finish(), Err(EngineError::Edit { .. })));
    assert!(matches!(merger.add("a.pdf".into(), pages_pdf(&[300]), None), Err(EngineError::Edit { .. })));
}
