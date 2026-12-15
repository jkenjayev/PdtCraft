//! End-to-end checks of the bridge against a small PDF built in the test.

use pdfcraft_android::{EngineError, PdfDocument, ReadingMode};

/// A one-page 200×100 pt PDF with a filled rectangle, with a correct cross-reference table.
fn sample_pdf() -> Vec<u8> {
    let content = "0 0 1 rg 20 20 160 60 re f";
    let objects = [
        "<< /Type /Catalog /Pages 2 0 R >>".to_string(),
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>".to_string(),
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 100] /Contents 4 0 R >>".to_string(),
        format!("<< /Length {} >>\nstream\n{}\nendstream", content.len(), content),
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

#[test]
fn opens_and_reports_pages() {
    let doc = PdfDocument::open(sample_pdf(), None).expect("sample opens");
    assert_eq!(doc.page_count(), 1);
    let size = doc.page_size(0).expect("page 0");
    assert_eq!((size.width, size.height), (200.0, 100.0));
}

#[test]
fn renders_at_requested_width() {
    let doc = PdfDocument::open(sample_pdf(), None).expect("sample opens");
    let bitmap = doc.render_page(0, 400).expect("renders");
    assert_eq!((bitmap.width, bitmap.height), (400, 200));
    assert_eq!(bitmap.rgba.len(), 400 * 200 * 4);
    // Centre of the blue rectangle.
    let i = (100 * 400 + 200) * 4;
    assert_eq!(&bitmap.rgba[i..i + 4], &[0, 0, 255, 255]);
    // Top-left corner is blank page.
    assert_eq!(&bitmap.rgba[0..4], &[255, 255, 255, 255]);
}

#[test]
fn rejects_missing_page() {
    let doc = PdfDocument::open(sample_pdf(), None).expect("sample opens");
    assert!(matches!(doc.render_page(5, 100), Err(EngineError::NoSuchPage { page: 5 })));
    assert!(matches!(doc.page_text(5), Err(EngineError::NoSuchPage { page: 5 })));
}

#[test]
fn rejects_non_pdf_bytes() {
    assert!(matches!(PdfDocument::open(b"not a pdf at all".to_vec(), None), Err(EngineError::Invalid { .. })));
}

#[test]
fn reading_modes_recolour_the_page_and_back() {
    let doc = PdfDocument::open(sample_pdf(), None).expect("sample opens");
    doc.set_reading_mode(ReadingMode::Night).expect("night");
    assert_eq!(&doc.render_page(0, 200).expect("renders").rgba[0..4], &[0, 0, 0, 255]);
    doc.set_reading_mode(ReadingMode::Custom { text: 0x102030, background: 0xAABBCC }).expect("custom");
    assert_eq!(&doc.render_page(0, 200).expect("renders").rgba[0..4], &[0xAA, 0xBB, 0xCC, 255]);
    doc.set_reading_mode(ReadingMode::Original).expect("original");
    assert_eq!(&doc.render_page(0, 200).expect("renders").rgba[0..4], &[255, 255, 255, 255]);
}

#[test]
fn a_document_without_bookmarks_has_an_empty_outline() {
    let doc = PdfDocument::open(sample_pdf(), None).expect("sample opens");
    assert!(doc.outline().is_empty());
}

#[test]
fn searching_a_page_without_text_finds_nothing() {
    let doc = PdfDocument::open(sample_pdf(), None).expect("sample opens");
    assert!(doc.find_text(0, "anything".into(), false).expect("search runs").is_empty());
    assert!(doc.find_text(0, "   ".into(), false).expect("blank needle").is_empty());
    assert!(matches!(doc.find_text(9, "x".into(), false), Err(EngineError::NoSuchPage { page: 9 })));
}
