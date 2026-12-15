//! Form filling: the fields the user can fill in and the calls that fill them. Rectangles are in
//! page view space (points, origin top-left, y down), like everything else the app is given.

use pdfcraft_forms::{Field, FieldKind, FieldValue, flags};

use crate::edit::{edit_error, poisoned};
use crate::{EngineError, PdfDocument, TextRect};

/// Most fields reported for one document.
const MAX_FIELDS: usize = 2_000;
/// Longest text accepted for a text field, in characters.
const MAX_VALUE_CHARS: usize = 4_000;
/// Longest field name or option value accepted from the app.
const MAX_NAME_CHARS: usize = 1_000;

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FormFieldKind {
    Text,
    Check,
    Radio,
    Choice,
}

/// One choice of a drop-down or list: what is stored and what is shown.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct FormOption {
    pub value: String,
    pub label: String,
}

/// One place on a page where a field can be filled in. A radio group has one of these per button.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct FormField {
    pub name: String,
    pub kind: FormFieldKind,
    pub page: u32,
    pub rect: TextRect,
    /// Text: the text. Choice: the chosen value. Empty otherwise.
    pub value: String,
    /// Check box or radio button: whether this one is on.
    pub checked: bool,
    /// Radio button: the state choosing this button selects.
    pub state: String,
    pub options: Vec<FormOption>,
    pub multiline: bool,
}

fn kind_of(field: &Field) -> Option<FormFieldKind> {
    if field.read_only() || field.has(flags::PASSWORD) || field.has(flags::FILE_SELECT) {
        return None;
    }
    match field.kind {
        FieldKind::Text => Some(FormFieldKind::Text),
        FieldKind::CheckBox => Some(FormFieldKind::Check),
        FieldKind::Radio => Some(FormFieldKind::Radio),
        FieldKind::Combo | FieldKind::List => Some(FormFieldKind::Choice),
        FieldKind::PushButton | FieldKind::Signature => None,
    }
}

fn clean_name(name: &str) -> Result<&str, EngineError> {
    if name.is_empty() || name.chars().count() > MAX_NAME_CHARS {
        return Err(EngineError::Edit { reason: "no such field".into() });
    }
    Ok(name)
}

#[uniffi::export]
impl PdfDocument {
    /// The fields a person can fill in, in the document's own order. Read-only fields, buttons,
    /// signature and password fields are left out.
    pub fn form_fields(&self) -> Result<Vec<FormField>, EngineError> {
        let fields = {
            let mut state = self.edit.lock().map_err(|_| poisoned())?;
            pdfcraft_forms::fields(self.document(&mut state)?)
        };
        let mut out = Vec::new();
        for field in &fields {
            let Some(kind) = kind_of(field) else { continue };
            for widget in &field.widgets {
                let Some(page) = widget.page.and_then(|p| u32::try_from(p).ok()) else { continue };
                let Ok(info) = self.info(page) else { continue };
                let [x0, y0, x1, y1] = widget.rect.map(|v| v as f32);
                let (a, b) = (info.user_to_view(x0, y0), info.user_to_view(x1, y1));
                let rect = TextRect { x0: a[0].min(b[0]), y0: a[1].min(b[1]), x1: a[0].max(b[0]), y1: a[1].max(b[1]) };
                if !(rect.x1 - rect.x0).is_finite() || !(rect.y1 - rect.y0).is_finite() || rect.x1 - rect.x0 < 1.0 || rect.y1 - rect.y0 < 1.0 {
                    continue;
                }
                let on = widget.on_state.clone().unwrap_or_default();
                let checked = match kind {
                    FormFieldKind::Check | FormFieldKind::Radio => !on.is_empty() && field.value.first().is_some_and(|v| *v == on),
                    _ => false,
                };
                out.push(FormField {
                    name: field.name.clone(),
                    kind,
                    page,
                    rect,
                    value: match kind {
                        FormFieldKind::Text | FormFieldKind::Choice => field.value.first().cloned().unwrap_or_default(),
                        _ => String::new(),
                    },
                    checked,
                    state: on,
                    options: field.options.iter().map(|(value, label)| FormOption { value: value.clone(), label: label.clone() }).collect(),
                    multiline: field.has(flags::MULTILINE),
                });
                if out.len() >= MAX_FIELDS {
                    return Ok(out);
                }
            }
        }
        Ok(out)
    }

    /// Types `text` into the text field `name`. Empty text clears it.
    pub fn fill_text(&self, name: String, text: String) -> Result<(), EngineError> {
        let text: String = text.chars().take(MAX_VALUE_CHARS).collect();
        self.fill(&name, FieldValue::Text(text))
    }

    /// Ticks or clears the check box `name`.
    pub fn fill_check(&self, name: String, checked: bool) -> Result<(), EngineError> {
        self.fill(&name, FieldValue::Check(checked))
    }

    /// Selects the button with `state` in the radio group `name`.
    pub fn fill_radio(&self, name: String, state: String) -> Result<(), EngineError> {
        let state = clean_name(&state)?.to_owned();
        self.fill(&name, FieldValue::Radio(Some(state)))
    }

    /// Chooses `value` in the drop-down or list `name`.
    pub fn fill_choice(&self, name: String, value: String) -> Result<(), EngineError> {
        let value = clean_name(&value)?.to_owned();
        self.fill(&name, FieldValue::Choice(vec![value]))
    }
}

impl PdfDocument {
    fn fill(&self, name: &str, value: FieldValue) -> Result<(), EngineError> {
        let name = clean_name(name)?;
        self.change(|doc, _| pdfcraft_forms::set_value(doc, name, &value).map_err(edit_error))
    }
}
