# Feature inventory — original 1.0.0 (build 44) versus the rebuild

Reviewed on 2026-12-14 on an Android 15 emulator. **Evidence**: *screen* = seen and operated in the
original app; *strings* = known only from the recovered string table or manifest (the screen was
not opened, so layout and exact behaviour still have to be checked before building).
**Rebuilt**: yes / partly / no.

## Home and library

| Feature | Evidence | Rebuilt | Notes |
|---|---|---|---|
| Logo, name, tagline, "Open a file" | screen | yes | |
| "Create PDF" (merge PDFs, pictures, documents into one PDF, reorder by drag) | screen | yes | Also where shared files land |
| Recent list with type badge, name, percent read, progress bar | screen | yes | |
| Globe + language code and Goals flag in the header | screen | yes |  |
| Recent / Starred filter | screen | yes | |
| Add to / remove from favourites, remove from recent (confirm) | strings | yes | Long-press menu |
| Folders: create (name + colour), edit, delete, drag a file in/out, "Move to folder", "Take out of folder" | screen | yes | Edit and delete built but not exercised on a device. How the original looks while a file is being dragged was not captured; the carried page and the highlighted folder are my design |
| Tags: create (name + 12 colours), edit/delete by swipe, put on files, filter by tag, combine with Starred | screen | yes | Editing a tag not exercised on a device |
| List / icons view switch; file tiles with type, percent, progress; folder tiles | screen | changed on request | Tiles are now a page with a folded top-right corner and no card behind it; the list is a file-manager style list (small icon, whole name, striped rows) instead of the original progress-bar rows |
| Settings: language, keep screen on, dark pages, About and licenses | screen | yes | |
| Language chooser: System default, English, Русский, Oʻzbekcha | screen | yes | |
| About: version, tagline, "free, no ads…", open-source licenses | screen | yes | |
| Reading goals: day streak, pages, minutes, all-time, 7-day chart, daily/weekly goals per pages / time / one file / app use | screen (dashboard), strings (goal editor) | yes | Goal editor rebuilt from strings; compare with the original before release |
| Home-screen widgets: Continue reading, Favourites, Folder or tag (+ configuration screen) | strings, manifest | yes | Continue reading compared on the launcher; Favourites and Folder-or-tag widgets not yet seen on a device |
| Open from other apps (`VIEW`) | manifest | yes | |
| Receive shared files and pictures (`SEND`, `SEND_MULTIPLE`) | manifest, strings | yes | Every share, even one document, opens Create PDF with the files added, as in the original |

## PDF reader

| Feature | Evidence | Rebuilt | Notes |
|---|---|---|---|
| Continuous vertical pages, page pill "1 / 514", chip "1/514 · 0%" | screen | yes | |
| Resume at last page, percent read | screen | yes | |
| Pinch zoom, fit width / fit page | strings | partly | Double-tap 100% ↔ 250% and the "· 250%" pill checked on a device; pinch and side pan are built but could not be driven from the test tools. No "Fit width / Fit page" control was found anywhere in the original, so none was built |
| Several files open at once ("Open files" panel, close, "Open another file") | screen | yes | Checked on a device with three document files: number chip, panel order, switch, close, Back closes one file at a time. Not checked with a PDF. Up to 8 files stay open; the original's own limit, if any, was not observed |
| Floating toolbar Search / Pages / Edit / More; More grid of 14 tiles in the original order | screen | yes | Tiles of tools not rebuilt answer "Not rebuilt yet" |
| **Search** in document: match count "1 of 2", previous / next, case toggle "Aa", highlight all | screen | yes | Checked: 848 hits in the 514-page sample |
| **Pages** panel: thumbnail grid, jump to page | screen | yes | |
| **Edit** mode chrome: Undo, Redo, Done in the top bar; tool card with colour dot and Tools button; Tools sheet with six tools and five colours | screen | yes | |
| **Edit ▸ Markup**: long-press selects a word with two drag handles; card with colours, Highlight, Underline, Strike, Copy, Select line | screen | yes | Handle dragging is built but was not exercised on a device |
| **Edit ▸ Note**: tap page, "New note" sheet, Save note | screen | yes | Editing an existing note is in the engine bridge but has no screen yet (original screen not captured) |
| **Edit ▸ Draw**: finger drawing, colour, Done | screen (tool card), strings | yes | Pen: three sizes, 1 / 2 / 4 pt (2 and 4 measured in the original, 1 estimated from a dot) |
| **Edit ▸ Text**: tap page, "Add text" sheet, Add | screen | yes | |
| **Edit ▸ Tick**: tap page to add a tick | screen (tool card) | yes | |
| **Edit ▸ Sign**: "Draw your signature" dialog (Clear, Cancel, Use), kept on the device, placed by tap, Redraw signature | screen | yes | Where the original offers "Redraw signature" was not captured; here it is in the Tools sheet |
| Form filling ("Tap a highlighted field to fill it in") | strings | yes | Text fields, drop-downs, check boxes and radio buttons. In the original a tap on the sample check box showed no change; the rebuild behaves the same on that sample, real forms need a check |
| Undo / redo, unsaved-changes prompt (Save / Discard / Keep editing), save into the file, Save copy with the changes | strings | yes | The original prompt was not captured; wording is from its strings |
| More ▸ Go to page (sheet with First / Last / Go) | screen | yes | "Last" lands on 513 of 514 when the last page is shorter than the screen; original not compared |
| More ▸ Contents (outline) and own bookmarks | screen | yes | |
| More ▸ Bookmark this page | screen (menu) | yes | |
| More ▸ Colors: original, night, yellow/green on black, custom text and page colours, warm tint, dim | screen | yes | Custom-colour picker layout is not from the original (not captured); warm/dim strength is an estimate |
| More ▸ Copy text (current page) | screen (menu) | yes | |
| More ▸ Comments: count, kind · page, text, delete; a tap on a row or on a note's round marker opens the Note sheet (Copy / Edit / Delete) | screen | yes | |
| More ▸ Settings | screen (menu) | yes | |
| More ▸ Organize pages: select, All / None, reorder by drag, Rotate, Earlier / Later, Duplicate, Apply | screen | yes |  |
| More ▸ Split: every N pages, at chosen pages, choose folder | screen | yes |  |
| More ▸ Merge | screen (menu) | yes |  |
| More ▸ Save copy, Share | screen (menu) | partly | Save copy writes the edited document; Share refuses while there are unsaved changes. Neither exercised on a device |
| More ▸ Info: name, pages, size, size of the current page in points | screen | yes | |
| More ▸ Open file | screen | yes | |
| Password-protected PDFs | strings | yes | |

## Word, PowerPoint, text, Markdown (reflowed reader)

| Feature | Evidence | Rebuilt | Notes |
|---|---|---|---|
| Headings, paragraphs, bold / italic | screen (docx) | yes | |
| Embedded pictures, full width, rounded | screen (docx, pptx) | yes | |
| Tables with borders | screen (docx) | yes | |
| PowerPoint: "n / total" label, title, text, pictures, rule between slides | screen | yes | |
| Markdown: headings, lists, quote, code, table; linked pictures as "[image]" | strings | yes | Original screen not captured |
| Percent-read chip, resume position | screen | yes | |
| Text size (slider, Reset) | screen | yes | |
| Search in document | screen | yes | Same count as the original on the sample ("l" → 12, table cells included) |
| More ▸ Copy all | screen | yes | |
| More ▸ Save as PDF | screen | partly | Built; not yet exercised on a device |
| More ▸ Info (words) | screen (menu) | yes | |
| More ▸ Share | screen | partly | Built; not yet exercised on a device |
| More ▸ Open file, Close | screen | yes | Back closes |
| Old .doc / .xls message, damaged and unsupported file messages | strings | yes | |

## Excel and CSV (sheet reader)

| Feature | Evidence | Rebuilt | Notes |
|---|---|---|---|
| Sheet tabs, column letters, row numbers, cell grid | screen | yes | |
| "This sheet is empty", "Showing the first N rows" | strings | yes | Limit 2 000 rows × 100 columns (original limit unknown) |
| Pictures placed on a sheet | user requirement | yes | Shown under the grid; original placement not captured |
| Text size | screen | partly | Follows the shared text-size setting; no button on this screen yet |
| Tap a cell for its full content ("Cell A2", Copy) | screen | yes | An empty cell does nothing, Copy closes the sheet, as in the original |
| More menu (Copy, Save as PDF, Info, Share…) | screen (button only) | partly | Info, Settings, Open file |

## Known differences to settle

- The original listed the same PDF twice in "Recent" when it was opened twice; the rebuild keeps
  one entry per file. Confirm which is intended.
- Version is set to 1.0.1 (build 45) so a release can update build 44.
