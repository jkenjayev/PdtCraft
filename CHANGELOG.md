# Changelog

## Unreleased — 1.0.1 (build 45)

### Added
- Hold on text while reading to select it; drag to stretch the selection.
- Colour themes (Classic, Aurora, Ocean, Forest, Sunset, Rose, Graphite) and Mode
  (System / Light / Dark, default Light) in a redesigned Settings sheet (ADR 0005).
- Notion & sync card: one Notion page holds the app's reading, goals and settings tables (made
  by the app); profile name; sync after every session; background sync on a schedule;
  theme, mode and language shared with other devices.
- Go to page: swipeable page strip, slider, chapter name, quick jumps (start, where you were,
  end, bookmarks), number and Go on one line.
- Notion goals and tracking (ADR 0004): paste your own Notion integration key (stored encrypted);
  choose a goals table, see its rows as a table and tick rows to make them goals; choose a
  tracking table that the app fills with pages and minutes per day. Sync now, and automatically
  on app start every 30 minutes. Only day totals leave the phone.
- Readers: a scroll bar on the right edge in PDF, text and sheet readers; drag it to move fast.
- PDF pages show a quick preview first, then the sharp page; the next two pages are drawn ahead.
  Pictures in documents and sheets are decoded while scrolling, off the main thread.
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

- Home tiles and list icons show each file's first page (PDF page, opening text of Word,
  PowerPoint, text and Markdown, first cells of a sheet); folders show their files' pages.
- Swipe a file left for Favourite, Tags and Remove; swipe a folder left for Edit and Delete
  (icons and list view, and inside an open folder).
- Hold a file and drop it on another file to put both into a new folder.
- "Open a file" takes several files at once; each opens as a tab.

### Changed
- Edit opens the Tools sheet. Page organiser actions are icons in one row.
- Changing the language no longer restarts the screen (no flash).
- Notion now asks for one page instead of two tables (ADR 0005 supersedes part of ADR 0004).
- Only English, Russian and Uzbek resources are packaged (release APK 10.82 MB).
- One look for sheets, dialogs, notes and the sign pad (style C, "tinted header"): white body,
  round top, a soft coloured header band with an icon; blue for most, red for deleting and
  discarding, yellow for notes and comments; outlined Cancel beside a solid main button.
- The app is always light (white pages, black text); it no longer follows the phone's dark mode.
  Dark pages remain as a setting. Android's forced dark mode is turned off.
- Home: the search field is removed and the tagline is back under the logo.
- Undid edits another tool made to this folder (home search, theme colours and fonts, sheet row
  restore, strings, a test, docs).
- Home tiles: no type label or dark shadow over the page; a folder with one file shows one page.
- Home tiles: page shown whole, progress as one bar under a one-line name; folder stacks show each file's first page.
- Holding a file no longer opens a menu; an open folder's name swipes for Edit and Delete.
- Tags are created only from the home screen, not while tagging a file.
- Tile progress as a ring badge in the page corner, tags after the name; reader bars (all file types) hide while scrolling on and return when scrolling back; no title-bar shadows.
- Russian and Uzbek chosen in the app now work for store installs (language splits off).
- Swipe works in right-to-left and with TalkBack; one-time swipe tip; darker star button.

### Fixed
- PDF edit mode: Save no longer loses strokes in progress and waits for pending changes;
  Undo removes the last stroke; Redo is off while strokes are pending; Edit keeps the last tool
  and no longer opens the Tools sheet; the last page scrolls clear of the tool card; hold then
  drag selects text; holds near a word still find it; scanned pages say they have no text.
- The same file picked alone and with others was listed twice.
- Password-protected PDFs no longer show their first page on the home screen.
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
