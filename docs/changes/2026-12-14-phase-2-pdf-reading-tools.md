# Phase 2 — PDF reading tools and home icons view

## What
- PDF reader laid out as in the original: rounded top bar, page pill, floating Search / Pages / Edit / More
  toolbar, More grid of 14 tiles in the original order.
- Built: search (count, previous / next, case, highlight all), page thumbnails, contents, bookmarks,
  reading colours (night, yellow, green, custom) with dim and warm tint, go to page, document info,
  save copy, share.
- Engine bridge: `set_reading_mode`, `outline`, `find_text` (replaces `set_dark_pages`).
- Home: icons view with a list / icons switch, globe + language code, Goals, New tag, New folder buttons.
- Tools not rebuilt yet (Edit, Comments, Organize, Split, Merge, Goals, tags, folders) keep their place
  and answer "Not rebuilt yet" (`rebuild_pending`, the only string not from the original).
- `material-icons-extended` added for the original's icon shapes. The unminified debug APK grows to
  about 47 MB; the release build is shrunk by R8.

## Why
The rebuild has to match the published app tool by tool.

## How to test
1. `cargo test --manifest-path rust/Cargo.toml` — 10 tests.
2. `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` — 56 unit tests, lint with 0 errors.
3. Open a long PDF. Search a common word: the count appears, arrows step through matches, the current
   match is orange and the rest yellow; "Aa" narrows to exact case.
4. Pages: tap a thumbnail to jump. More ▸ Contents: tap a chapter. More ▸ Bookmark, then
   Contents ▸ Bookmarks shows the page; the bin removes it.
5. More ▸ Colors: each mode recolours the pages; Dim and Warm shade them; the file is unchanged.
6. More ▸ Save copy writes a second file; More ▸ Share opens the system share sheet.
7. Home: switch between list and icons.

## Rollback
Revert this change set; bookmarks and the new settings live in app preferences and are ignored by
the previous build.
