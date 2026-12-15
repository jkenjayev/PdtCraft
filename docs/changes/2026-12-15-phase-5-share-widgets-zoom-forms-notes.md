# Phase 5 — Sharing in, widgets, zoom, form filling, pen sizes, note sheet

## What
- **Files shared from other apps** (`SEND`, `SEND_MULTIPLE`: pictures, PDF, Word, Excel, PowerPoint,
  text, Markdown, CSV). Every share, even a single document, opens Create PDF with the files already
  added, as the original does. A share the app cannot read shows the original's red card on the home
  screen ("The app can no longer reach this file…") instead of a dialog.
- **Home-screen widgets**: Continue reading (2×1), Favourites (4×2), Folder or tag (4×2, with its
  "What should this widget show?" chooser). They refresh when the app goes to the background.
- **Zoom**: double tap toggles 100% ↔ 250% around the tapped point; two-finger pinch from 100% to
  500%; one-finger side pan while zoomed; the page pill shows "· 250%" while zoomed.
- **Tap the page to hide the bars** while reading; tap again to bring them back. The page pill stays
  where it is.
- **Form tool** (shown only for PDFs that have a form): fields are highlighted pale blue; a text field
  opens a sheet named after the field with "Type here" and Fill; a drop-down opens its choices and
  applies the one tapped; check boxes and radio buttons toggle on tap. Undo, redo and Save work as
  for the other tools.
- **Draw tool**: "Pen" row in the Tools sheet with three sizes (1 / 2 / 4 pt). Like the original,
  the size goes back to the middle one each time a file is opened.
- **Note sheet**: tapping a note's round marker on the page, or its row in Comments, opens "Note ·
  Page N · author" with Copy, Edit ("Edit note" → Save) and Delete. Notes get the app's own teal
  round marker, and new comments carry the author "PdfCraft", as in the original.
- **Edit mode matches the original more closely**: Edit opens the Tools sheet at once and starts on
  Markup; the edit bar shows "•" and a Save icon when there are unsaved changes; Tools sheet sizes,
  icon colours, Sign and Form icons; the page pill sits clear of the tool card.
- **Reading percent** now counts the page being looked at, as the original does: page 1 of 1 is
  100%, page 1 of 2 is 50%, page 1 of 514 is 0%.
- **Text size** sheet for documents: 0.8× to 2.2×, with Reset.

## Why
Parity with the published app. The original was driven on the emulator with throw-away sample files
and each screen compared side by side; nothing was saved into the user's files.

## Engine bridge (Rust)
- New `form.rs` on the engine's `pdfcraft-forms` crate (same tag, v0.14.0): `form_fields`, `fill_text`,
  `fill_check`, `fill_radio`, `fill_choice`. Read-only, password, file-select, push-button and
  signature fields are left out; names are limited to 1,000 characters, values to 4,000,
  2,000 fields at most.
- `Comment` now carries `author` and `rect` (view space).

## How to test
1. `cargo test --manifest-path rust/Cargo.toml` — 26 tests (4 new for forms: list, fill + save + undo,
   no form, refused input).
2. `./gradlew :app:testDebugUnitTest :app:lintDebug` — 141 unit tests, lint 0 errors.
3. `./gradlew :app:checkApkSize -Pabi=arm64-v8a` — **10.99 MB of the 11.00 MB limit.**
4. On a device, with a PDF that has a form: Edit ▸ Form, fill a text field, pick from a drop-down,
   tick a box, Undo, Save, reopen. Edit ▸ Draw ▸ Tools ▸ Pen: draw with each size. Add a note, tap its
   marker, Edit, Delete. Double-tap and pinch a page. Share two files from the Files app to PdfCraft.
   Add each of the three widgets to the home screen.

## Checked on the emulator
Form fill (text, drop-down), Tools sheet side by side with the original, pen thick stroke, note
open / edit / delete, tap to hide bars, double-tap zoom, sharing two files, the Continue reading
widget, the refused-share card.

## Not checked
Pinch and side pan (cannot be driven with the test tools); Favourites and Folder-or-tag widgets on a
launcher; check boxes and radio buttons on a real form (the sample's check box shows no change in the
original either); Russian and Uzbek screens; the release build on a phone.

## Risks
- **Size**: 0.01 MB of headroom. The next feature will fail the size check unless something is
  trimmed first.
- The thin pen (1 pt) is an estimate; 2 pt and 4 pt were measured.
- The percent formula changed for every file type; home tiles of files opened before will show the
  new number after the next open.

## Rollback
Nothing is committed yet; drop the working-tree changes of this phase. No stored data changed shape
(widget choices live in their own `widgets` preferences file and can simply be left behind).
