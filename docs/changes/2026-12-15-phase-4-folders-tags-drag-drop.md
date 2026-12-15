# Phase 4 — Folders, tags, drag and drop, new tile look, size limit

## What
- **Folders**: New folder (name + colour), folder tile and row with a count, folder sheet, Edit / Delete
  behind the three dots, "Move to folder" (Main list, each folder, New folder), "Take out of folder".
- **Drag and drop**: hold a file and drag it onto a folder to move it in; inside an open folder, hold a
  file and drag it to "Drop here to take out of the folder". Holding without moving opens the file menu.
- **Tags**: New tag (name + 12 colours), Tags sheet per file, swipe a tag left for Edit / Delete, tag
  chips under the filter row, filtering by tag alone or together with Starred, empty states with
  "Show all files".
- **File menu** is now the bottom sheet of the original: Add to favourites, Move to folder, Tags,
  Remove from recent.
- **Requested design changes** (these differ from the published app on purpose):
  - a file tile is a page with a folded top-right corner and no card behind it;
  - the list view is a file-manager list: small page icon, the whole file name, striped rows.
- **Size limit**: `./gradlew :app:checkApkSize -Pabi=arm64-v8a` builds the shrunk release for one
  processor type and fails above 11 MB. Today: 9.96 MB.

## Why
Parity with the published app's home screen, plus the look asked for on 2026-12-15, without growing
the app.

## How it is stored
`Library` (folders, tags, file-to-folder, file-to-tags) is kept as JSON in app preferences
(`folders_tags`). Names are trimmed, limited to 40 characters and made unique; at most 100 folders
and 50 tags; colours outside the palette fall back to the default blue. Removing a file from the
list also removes its folder and tags. Nothing here touches the files themselves.

## How to test
1. `./gradlew :app:testDebugUnitTest` — 79 tests (16 new for folders, tags and their storage).
2. `./gradlew :app:checkApkSize -Pabi=arm64-v8a` — prints the size, fails above 11 MB.
3. On a device, with a few files opened:
   - New folder "Work"; hold a file, drag it onto Work: the count goes up.
   - Open Work; hold a file, drag it to the strip at the top: it returns to the main list.
   - Hold a file (do not move): menu. Tags, New tag: the tag is on the file and a chip appears.
   - Tap the chip: only tagged files, also those inside folders. Tap again: everything.
   - Tags sheet: swipe a tag left, Edit, Delete.
   - Folder sheet: three dots, Edit, Delete: its files return to the main list.
   - Failure paths: an empty name keeps the button disabled; the same folder name twice gives
     "Work 2".
   - Switch between list and icons.

## Rollback
Revert this change set. The `folders_tags` preference is then ignored; files, the recent list, stars
and bookmarks are unaffected.
