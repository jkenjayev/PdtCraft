//! Form filling through the bridge, on a one-page form with a text field, a check box and a drop-down.

use pdfcraft_android::{FormField, FormFieldKind, PdfDocument};

const FORM: &[u8] = include_bytes!("data/form.pdf");

fn open() -> std::sync::Arc<PdfDocument> {
    PdfDocument::open(FORM.to_vec(), None).expect("form opens")
}

fn field(doc: &PdfDocument, name: &str) -> FormField {
    doc.form_fields().expect("fields").into_iter().find(|f| f.name == name).expect("field exists")
}

#[test]
fn lists_the_fillable_fields_where_they_are_on_the_page() {
    let doc = open();
    let fields = doc.form_fields().expect("fields");
    assert_eq!(fields.iter().map(|f| f.name.as_str()).collect::<Vec<_>>(), ["name", "agree", "city"]);
    assert_eq!(fields.iter().map(|f| f.kind).collect::<Vec<_>>(), [FormFieldKind::Text, FormFieldKind::Check, FormFieldKind::Choice]);
    let name = &fields[0];
    // The file says [150 700 400 724] from the bottom of an 842 pt page.
    assert!((name.rect.x0 - 150.0).abs() < 0.5 && (name.rect.x1 - 400.0).abs() < 0.5);
    assert!((name.rect.y0 - 118.0).abs() < 0.5 && (name.rect.y1 - 142.0).abs() < 0.5);
    assert_eq!(fields[2].options.iter().map(|o| o.label.as_str()).collect::<Vec<_>>(), ["Tashkent", "Samarkand", "Almaty"]);
    assert!(!fields[1].checked);
}

#[test]
fn a_document_without_a_form_has_no_fields() {
    let plain = include_bytes!("data/form.pdf").to_vec();
    // The same file with its form dictionary renamed away.
    let text = String::from_utf8_lossy(&plain).replace("/AcroForm", "/NotAForm").replace("/Subtype /Widget", "/Subtype /Nothin");
    let doc = PdfDocument::open(text.into_bytes(), None).expect("opens");
    assert!(doc.form_fields().expect("fields").is_empty());
}

#[test]
fn filling_is_kept_saved_and_undone() {
    let doc = open();
    doc.fill_text("name".into(), "Test User".into()).expect("text");
    doc.fill_check("agree".into(), true).expect("check");
    doc.fill_choice("city".into(), "Samarkand".into()).expect("choice");
    assert_eq!(field(&doc, "name").value, "Test User");
    assert!(field(&doc, "agree").checked);
    assert_eq!(field(&doc, "city").value, "Samarkand");
    assert!(doc.has_unsaved_changes());

    let saved = PdfDocument::open(doc.to_bytes().expect("bytes"), None).expect("saved file opens");
    assert_eq!(field(&saved, "name").value, "Test User");
    assert!(field(&saved, "agree").checked);
    assert_eq!(field(&saved, "city").value, "Samarkand");

    assert!(doc.undo().expect("undo"));
    assert_eq!(field(&doc, "city").value, "");
    doc.fill_check("agree".into(), false).expect("uncheck");
    assert!(!field(&doc, "agree").checked);
    doc.fill_text("name".into(), String::new()).expect("clear");
    assert_eq!(field(&doc, "name").value, "");
}

#[test]
fn bad_requests_are_refused_and_change_nothing() {
    let doc = open();
    assert!(doc.fill_text("missing".into(), "x".into()).is_err());
    assert!(doc.fill_text(String::new(), "x".into()).is_err());
    assert!(doc.fill_choice("city".into(), String::new()).is_err());
    assert!(doc.fill_text("n".repeat(5_000), "x".into()).is_err());
    assert!(!doc.has_unsaved_changes());
    assert!(!doc.can_undo());
}
