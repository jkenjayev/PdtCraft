# Phase 9 — PDF edit mode fixes

Date: 2026-12-15 · Uncommitted

## Reproduced on the phone (SM-A235F, JavaScriptNotesForProfessionals.pdf and a scanned book)
- Tapping Edit always opened the Tools sheet, and always switched back to Markup.
- After drawing, Undo was greyed out while Redo stayed on; Redo would bring back an older change
  on top of the drawing. Save was hidden while strokes were not yet committed.
- The page pill and tool card covered the bottom of the page, and the last page could not be
  scrolled clear of them.
- Holding on a scanned page did nothing, with no message.

## Found in the code
- Save in edit mode did not commit strokes in progress, and a Save started right after a change
  could write the file before the change finished (changes ran in parallel).
- Text selections were looked up in parallel; an older answer could replace a newer one.
- Holding a point just between two words or lines found nothing.

## What changed (`ui/reader/PdfReader.kt`, `domain/TextPicking.kt`)
1. Edit opens with the tool used last; no Tools sheet. The Tools button on the card changes it.
2. Document changes run in order (`ChangeQueue`); saving waits for them (`editedBytes`).
3. Strokes not yet committed count as the newest change: Undo removes the last stroke, Redo is
   off until they are committed, Save shows and commits them first.
4. Markup: hold on a word to select it, then drag without lifting to stretch the selection.
   Only the newest selection request counts. A hold tries the point, then points up to 8 pt
   around it. Nothing found: "This page has no text to select. It may be a scanned picture." or
   "No text here. Hold on a word."
5. While editing the page pill sits just above the tool card, and the list gets bottom padding
   the height of the card, so the last page scrolls clear.
6. Markup hint now reads "Hold on text, then drag to select it" (en/ru/uz).

7. Hold-then-drag starts from the beginning of the held word (checked on the phone).
8. Edit bar: file name above the page progress, so the name stays readable when Save shows.
9. **Go to page** (`PdfPanels.kt`, `domain/PageJump.kt`): opens at full height on the current
   page; "Page N of M" and the chapter name from the contents; a strip of page pictures that
   snaps to the middle page (tap a side page to choose it, tap the chosen one to go); a slider
   for long books; quick chips for start, "Here · N" (where you were), end and bookmarks; the
   number field and Go on one line. Typing, sliding and swiping all keep each other in step.

## Checked on the phone after the fix
Edit opens with no sheet; hold-and-drag selects "cases the various operators…" and the
highlight sits exactly on the text; Undo removes strokes one at a time, then the highlight;
Save hides when nothing is left; the last page clears the tool card; a scanned page shows the
"no text" message; the Go to page strip swipes and the number follows. The final Go to page
layout (slider, chips, chapter) was not seen on the phone: it locked.

## Not changed, and why
- Highlight placement was correct in the tested book; no misplacement reproduced. Needs a file
  where it happens.
- Undoing every change already clears the unsaved mark (checked on the phone).
- Scanned pages cannot be highlighted: they are pictures with no text. Text recognition (OCR)
  would be a separate feature.
- One-finger drag to select without holding first was not done: in Markup mode it would stop
  one-finger scrolling.

## How to test
1. `./gradlew :app:testDebugUnitTest` — 193 tests (4 new: `TextPickingTest`, `PageJumpTest`).
2. On the phone: open a text PDF → Edit (no sheet, last tool) → hold on a word and drag across
   a line → Highlight → it lands on the text. Choose Draw, draw two strokes → Undo twice removes
   them one by one → draw again → Save in the top bar → close and reopen: the drawing is there.
   Scroll to the last page: its bottom clears the tool card. Open a scanned book, hold on text:
   the "no text" message shows.

## Rollback
Revert this change set; nothing stored changes.
