# Phase 7 — First-page pictures, swipe actions, stack-to-folder, open several files

## What
- **First-page pictures.** When a file is opened, its first page is drawn once (360 × 461 px JPEG)
  and shown on its home tile, its list icon and on the front sheet of its folder:
  - PDF: the real first page from the engine;
  - Word, PowerPoint, text, Markdown: the opening headings, paragraphs, lists, quotes, code,
    tables and pictures laid out like a page;
  - Excel, CSV: column letters, row numbers and the first cells of the first sheet.
  Files opened before this change get their picture in the background the next time the home
  screen shows (one file at a time, files up to 25 MB with a known size; larger files get theirs
  on their next opening). Until a picture exists the tile keeps its type badge.
- **Tile look (requested 2026-12-15):** no type label and no dark shadow over the page; the
  percentage is dark text on a light fade of the page's own paper.
- **Dragged file** shows the file's own first page under the finger, no type badge.
- **Folder picture** draws one sheet per file, up to three; a folder with one file shows one page.
- **Swipe left** on a file: Favourite (star), Tags (tag), Remove from list (bin, with the existing
  confirmation; the file on the device is not deleted). On a folder: Edit (pencil), Delete (bin,
  existing confirmation). Works in icons view (buttons stacked beside the page), list view (side by
  side) and inside an open folder. One item open at a time; a tap, a swipe right or starting a drag
  closes it. Swiped content is opaque so the buttons never show through it.
- **Stack to make a folder:** hold a file and drop it on another file (the target gets a blue
  outline); the New folder sheet opens and Create puts both files in the new folder. Cancel
  changes nothing. Dropping a file on a folder (phase 4) is unchanged.
- **Open several files:** the picker allows multiple selection (at most 8, the open-files limit).
  Files are read one after another; each opens as a tab and the first picked is shown. If some
  fail, the rest open and the first failure is shown; if all fail, the home screen shows it.

## QA fixes before installation (review of 2026-12-15)
1. Lint error in the picture loader (`ProduceStateDoesNotAssignValue`) fixed; `lintDebug` passes.
2. Play language splits turned off (`bundle { language { enableSplit = false } }`), so Russian or
   Uzbek chosen inside the app is on the phone even when the phone's language differs.
3. Right-to-left screens: the swipe follows the finger (swipe right shows the buttons there).
4. No picture for a file opened with a password.
5. Swipe buttons are offered to TalkBack as actions on the file or folder.
6. Background pictures wait while a file is being read.
7. Several files: the first opens at once, the others join the tabs as they are read; Back
   stops the rest.
8. A message says how many opened when more than 8 were picked, and how many could not be opened.
9. The same file reached through two uris keeps one list entry (ADR 0003).
10. Only PDFs are drawn before the reader shows (fast); other types are drawn after it.
11. Star button darker (#B26A00) for 3:1 contrast with its white icon.
12. One-time tip "swipe a file or folder sideways for quick actions", closed by ✕ or by using
    the swipe. Wording has no direction, so it is right in right-to-left too.
13. Stacking works only for files outside folders, so it never quietly takes a file out of one.
14. Saving changes into a PDF redraws its picture from storage, in the page's own colours.

New text (en, ru, uz): `swipe_hint`, `open_limit`, `open_failed_n`, written as "Label: N" like the
rest of the app, so no plural forms are needed.

## Tile look, device review (2026-12-15)
- Folder stack: every sheet (up to three) shows its file's first page; back sheets fan out left
  and right so their edges show.
- No white fade over the page: the page is shown whole. Percent and progress moved under the name.
- Progress is one continuous rounded bar (custom `ReadProgress`), no split or end dot; it grows
  from the right in right-to-left.
- File and folder names are one line with "…" in both views.

## Second device review (2026-12-15)
- The file menu shown on hold is removed: hold is only for dragging; star, tags and remove are
  on the swipe. "Move to folder" is now by dragging onto a folder; "Take out" by dragging to the
  strip in an open folder. Decided with the user: drag is enough, no "Move" swipe button; the
  hold menu (`FileMenuSheet`) and "Move to folder" sheet (`MoveSheet`) were deleted.
- An open folder's name row swipes for Edit and Delete (replaces the ⋮ button); also offered to
  TalkBack as actions.
- Folder stack back sheets are turned only slightly (−3°, 2.5°) so just their edges show.

## Third device review (2026-12-15)
- Tile: progress bar and percent sit on a small chip (reader page-pill colour) at the foot of the
  page; tag dots moved to the end of the name row.
- Files and folders share one name row (`TileTitle`, fixed height), so tiles line up row by row.
- Reader: no shadow under any title bar (PDF, edit, search, other readers).
- PDF reader: title bar and toolbar slide away (220 ms) after the pages move 24 dp onward and come
  back after 24 dp backward; a tap still toggles them. The bars float over the pages and the list
  keeps a fixed top padding, so pages do not jump. The page pill stays in place.
- Text and spreadsheet readers: the title bar folds away (`CollapsingTopBar`) on scrolling on and
  returns on scrolling back; search keeps it. Shared rule in `rememberHideOnScroll` (ReaderChrome.kt).

## Fourth device review (2026-12-15)
- Tags: the file's "Tags" sheet only puts tags on or takes them off (and swipe edit/delete); the
  "New tag" row is gone. Tags are created only with the home screen's "New tag" button. Empty-state
  text points there (en, ru, uz).
- Tile progress: no dark chip; bar and percent drawn straight on the page in the app's primary
  colour, with a light primary track.

## Progress ring (2026-12-15)
Chosen from five drawn options (edge line, ring, white pill, under the page, chip + line): a 32 dp
white disc in the page's bottom-end corner with a ring in the app's colour filling clockwise from
the top and the percent number inside (`ProgressRing`). Reads on light and dark pages; TalkBack
says "N% read". The star moved to the name row, before the tag dots. The bar (`ReadProgress`) was
removed.

## Why
Requested on 2026-12-15: page previews instead of type badges, quicker file and folder actions,
folder creation by stacking, and opening several files at once.

## How
- `data/Thumbnails.kt`: `Thumbnails` interface; `FileThumbnails` keeps pictures in
  `filesDir/thumbnails/`, named by a SHA-256 of the uri (no file name on disk), written to a
  `.part` file and renamed. The index is rebuilt at start from the recent list, so pictures of
  removed files are never shown; removing a file deletes its picture.
- `data/AndroidThumbnailRenderer.kt`: draws pictures with `Canvas`/`StaticLayout`; failures and
  out-of-memory return no picture.
- `MainViewModel`: draws on open (before the reader takes the session), `fillMissingThumbnails()`,
  `openAll()`, `createFolder(..., moveUris)` (only files of the list are moved).
- `ui/home/SwipeReveal.kt`: reusable swipe-to-reveal; `ui/home/Thumbnail.kt`: decoding with a
  24 MB in-memory cache; drop targets for files in `HomeScreen`.

## How to test
1. `./gradlew :app:testDebugUnitTest` — 169 tests (19 new: picture store, background fill and pause,
   password files, redraw on save, open several files and the limit message, duplicate uris,
   stacking two files, tabs added behind).
2. On a device:
   - Open a PDF, a .docx, a .xlsx and a .md: each tile shows its first page; list view too.
   - Swipe a tile left: star / tag / bin. Star toggles, Tags opens the tags sheet, bin asks to
     remove. Swipe right or tap to close. Same for a folder: Edit opens Edit folder, Delete asks.
   - Hold a file, drop it on another file: New folder; name it, Create: both are inside.
   - Hold a file, drop it on a folder: it moves in.
   - Open a file, long-press two files in the picker, Select: both open, tab chip shows 2.
   - Failure paths: a file whose access was withdrawn keeps its badge; picking one good and one
     unreadable file opens the good one and shows the error.

## Known limits
- Duplicate merging rule and its accepted risk: see ADR 0003. Widgets pointing at an old uri are
  not moved.
- Saving as a copy does not draw a picture for the copy until it is opened.
- Not yet checked on a device: right-to-left swipe, TalkBack actions, the tip, the batch message,
  font scale above 150 %.

## Rollback
Revert this change set and delete `filesDir/thumbnails/` (or leave it: nothing reads it).
Recent list, folders, tags, stars and bookmarks are unaffected.
