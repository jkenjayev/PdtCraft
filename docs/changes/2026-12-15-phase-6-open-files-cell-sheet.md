# Phase 6 — several open files, cell sheet, document typography

Date: 2026-12-15

## What

- **Several files open at once.** Opening a file while another is open keeps both. With two or
  more open, the top bar of every reader shows a square with the count; it opens the "Open files"
  panel: the file on screen first ("Viewing now"), the rest in the order they were last viewed, a
  cross to close each, and "Open another file". Back and More ▸ Close close only the file on
  screen and show the one viewed before it; with one file left they return to the home screen.
- **Cell sheet.** Tapping a spreadsheet cell that has content opens "Cell A2" with the whole text
  and a Copy button. Copy puts the text on the clipboard and closes the sheet. Empty cells do
  nothing.
- **Search in Word / text / Markdown documents** was already built; it is now checked against the
  original (same match count on the sample, table cells included) and the inventory is corrected.
- **Typography.** The document view uses the sizes measured on the original (text 16sp on 24sp
  lines, headings 28sp / 23sp, 8dp between blocks). Home title, tagline and the gap above the two
  buttons were matched the same way.
- **Size.** `app_logo` and the xxxhdpi launcher foreground are now lossless WebP. Release APK for
  arm64: 10.91 MB (limit 11 MB; it was 11.01 MB with the new code and the PNG files).

## Why

These were the last three rows marked "no" in `docs/feature-inventory.md`. The original keeps
several files open; the rebuild closed the first file when a second was opened.

## Behaviour decided here (not observed in the original)

- At most 8 files stay open (`OpenFiles.MAX`). A ninth closes the one viewed longest ago, skipping
  PDFs with unsaved changes.
- Closing a background PDF that has unsaved changes from the panel shows that file instead, so its
  own "unsaved changes" question is asked. Closing the PDF on screen from the panel asks the same
  question as Back.
- A file that fails to open while another is open leaves that one on screen and shows the reason
  as a toast (there is no home screen to show the red card on).
- Level 3+ heading sizes (20sp, 18sp) are estimates: the sample has only two heading levels.
- "Close file" in Russian and Uzbek is my wording; the original's was not captured.

## How to test

1. `./gradlew :app:testDebugUnitTest :app:lintDebug` — 150 tests, lint 0 errors.
2. `./gradlew :app:checkApkSize -Pabi=arm64-v8a` — prints the size and fails above 11 MB.
3. On a device: open a Word file, More ▸ Open file, pick a spreadsheet. A "2" chip appears. Tap
   it: the spreadsheet is first with "Viewing now". Tap the Word file: it comes back where it was
   left. Tap the chip, close the file on screen: the other one shows and the chip is gone.
4. In the spreadsheet tap a filled cell: "Cell A2", the text, Copy. Tap an empty cell: nothing.
5. With a PDF open, add a mark, open a second file, close the PDF from the panel: the PDF is
   shown again; Back then asks about unsaved changes. (Covered by a unit test, not yet done on a
   device.)

## Rollback

Revert this change set. The WebP files replace `app_logo.png` and
`mipmap-xxxhdpi/ic_launcher_foreground.png`; reverting restores the PNG files. No stored data
format changed, so nothing on the device needs migrating back.
