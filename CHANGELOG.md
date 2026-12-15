# Changelog

## Unreleased — 1.0.1 (build 45)

### Added
- Project rebuilt from scratch after the loss of the original source.
- Home screen with recent files, favourites filter, reading progress, remove-from-recent.
- PDF reader on the open-source PdfCraft engine v0.14.0 (Rust, through UniFFI): continuous
  scroll, go to page, copy page text, password-protected files, dark pages.
- Readers for Word (.docx), PowerPoint (.pptx), plain text and Markdown, with embedded pictures,
  tables, text size and copy all.
- Readers for Excel (.xlsx) and CSV: sheet tabs, grid, pictures placed on a sheet.
- Settings (language, keep screen on, dark pages), language chooser (English, Russian, Uzbek),
  About with open-source licenses, document info.
- Opening files handed over by other apps (`VIEW` intents).
- Several files open at once: a number chip in the top bar, the "Open files" panel (switch, close,
  "Open another file"); Back closes the file on screen and shows the one viewed before it.
- Spreadsheets: tapping a cell shows its whole content ("Cell A2") with Copy.

- PDF reader tools: floating toolbar and More grid as in the original, search, page thumbnails,
  contents, bookmarks, reading colours with dim and warm tint, go to page, save copy, share.
- Home: icons view and list / icons switch.

- Edit tools: Markup (highlight, underline, strike), Note, Draw, Text, Tick, Sign, with undo / redo.
- Comments list with delete; unsaved-changes prompt; saving edits into the file or as a copy.

- Folders and tags on the home screen, with drag and drop into and out of folders.
- A build check that keeps the store build within 11 MB.

- Create PDF (join PDFs, pictures and documents), Organize pages, Split and Merge.
- Reading goals.
- Files shared from other apps open in Create PDF; a share that cannot be read shows a card on the
  home screen.
- Home-screen widgets: Continue reading, Favourites, Folder or tag.
- Zoom: double tap, pinch, side pan; tap the page to hide the bars.
- Form filling for PDFs with a form (text, drop-down, check box, radio button).
- Draw tool pen sizes (1 / 2 / 4 pt).
- Note sheet with Copy, Edit and Delete, opened from a note's marker or from Comments.
- Text size sheet for documents.

### Changed
- Word, text and Markdown view: text sizes and spacing measured on the original (16sp text, 28sp and
  23sp headings). Home screen title and tagline sizes likewise.
- The app logo and the largest launcher picture are stored as lossless WebP (same pixels, 105 KB
  smaller) to stay inside the 11 MB limit.
- Opening a file no longer closes the one that was open.
- Reading percent counts the page being looked at (page 1 of 1 is 100%), as in the original.
- Edit opens the Tools sheet at once; the edit bar shows unsaved changes and a Save icon.
- New comments carry the author "PdfCraft".
- File tiles are a page with a folded corner; the list view is a file-manager style list.
- Engine bridge: `set_dark_pages` replaced by `set_reading_mode`; added `outline` and `find_text`.

### Not rebuilt yet
- See `docs/feature-inventory.md`.
