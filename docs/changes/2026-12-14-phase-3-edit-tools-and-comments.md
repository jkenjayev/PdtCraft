# Phase 3 — Edit tools and Comments

## What
- Edit mode as in the original: top bar with Undo / Redo / Done, tool card, Tools sheet (Markup, Note,
  Draw, Text, Tick, Sign) with five colours.
- Markup: long-press selects a word, handles extend it, card offers Highlight / Underline / Strike /
  Copy / Select line.
- Note and Text sheets, tick on tap, finger drawing, signature dialog with the signature kept in app
  preferences on the device.
- Comments sheet: every note and mark with its page, delete, tap to jump.
- Unsaved-changes prompt on leaving; Save writes into the open file and falls back to "Save copy"
  where the file cannot be written.
- Engine bridge (`rust/src/edit.rs`): `select_text`, `add_markup`, `add_note`, `add_ink`, `add_text`,
  `add_tick`, `add_signature`, `comments`, `delete_comment`, `set_comment_text`, `undo`, `redo`,
  `to_bytes`, `mark_saved`. New engine crates: `pdfcraft-annot`, `pdfcraft-cos` (same tag v0.14.0).

## Why
Parity with the published app's Edit tools and Comments.

## How to test
1. `cargo test --manifest-path rust/Cargo.toml` — 15 tests (5 for editing).
2. `./gradlew :app:testDebugUnitTest :app:assembleDebug` — 63 unit tests.
3. Open a **copy** of a PDF. Edit ▸ long-press a word ▸ Highlight; Tools ▸ Note / Text / Tick / Draw /
   Sign, one of each. Done. More ▸ Comments lists them.
4. Edit ▸ Undo removes the last one; Redo brings it back.
5. Back: the prompt appears. Save, reopen the file: the marks are still there. Repeat with Discard:
   they are gone.
6. Failure paths: empty note (button disabled); a file opened read-only from another app: Save says a
   copy is saved instead and asks where.

## Rollback
Revert this change set and rebuild the native libraries. Files already saved with marks keep them;
the marks are standard PDF annotations any reader can show or remove.
