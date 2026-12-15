# Phase 8 — Notion goals and tracking, reader scroll bar, quick page previews, always light

Date: 2026-12-15 · Uncommitted

## What
1. **Home**: search field removed; the tagline is back under the logo. Edits another tool made to
   this folder at 12:15–12:23 were undone (home search and layout, theme colours and fonts, sheet
   row restore, strings, a library test, `docs/feature-inventory.md`; its `docs/product-review.md`
   was moved out of the repo to the session scratchpad).
2. **Always light**: `Settings.darkPages` defaults to `NEVER`; a stored "Follow phone" reads as
   `NEVER`; the "Follow phone" choice is gone; `values-v29/themes.xml` sets
   `android:forceDarkAllowed=false`; readers ask for page colours with `phoneIsDark = false`.
3. **Scroll bar** (`ReaderScrollbar` in `ReaderChrome.kt`): shown while scrolling, hides after
   1.2 s; drag the thumb (28 dp touch width) to jump. PDF, text/Word/Markdown and sheet readers.
4. **Lazy loading**:
   - PDF: a small draw (¼ width, 120–320 px) shows first, then the sharp page; while a page redraws
     after an edit or zoom, the old picture stays; empty pages show a white sheet with the page
     number, not a spinner; the next 2 pages below the screen are drawn ahead into the cache.
   - Text and sheets: pictures are decoded off the main thread when they scroll into view, with
     their space kept from the start (from the picture header), so text does not jump.
5. **Notion** (ADR 0004): `domain/Notion.kt` (rules), `data/notion/NotionApi.kt` (HTTP + JSON),
   `data/notion/NotionSync.kt` (encrypted key store, state, sync), `ui/home/NotionSheet.kt`.
   Opened from Reading goals → "Notion goals and tracking". Goals from Notion show their row title
   and "· Notion". `Goal` gained `title` and `notionId` (saved; old diaries read fine).
6. **Custom sheets, dialogs, notes, sign** (style C, chosen from three drawings):
   `ui/components/Tinted.kt` — `Tone` (PRIMARY blue, DANGER red, NOTE yellow), `TintedHeader`,
   `TintedSheet`, `TintedDialog`, `TintedButtons`, `TintedCard`. `ToolSheet` and the settings
   `Sheet` now draw through `TintedSheet`, so all 21 of their sheets changed; Goals, New goal,
   Notion, Text size and the folder sheet were moved too. The four `AlertDialog`s (remove file,
   delete folder, discard changes, password) are `TintedDialog`s. Notes and Comments use the
   yellow tone (each comment is a small card with its own header); the signature pad has the
   header, a signing line, Clear on the pad, then Cancel / Use.

## Why
User requests 1–5 of 2026-12-15. Notion: "Personal token in app" and two tables — the app writes
tracking into one and reads goals from the other.

## How to test
1. `./gradlew :app:testDebugUnitTest` — 189 tests (20 new: row-to-goal rules, hours to minutes,
   weekly, limits, tracking days, ids from links, saving goal names; JSON rows skipping people /
   email / phone, paging, error mapping, adding missing columns, update vs add a day; key kept only
   when accepted, import once then update, seven days written, 30-minute auto sync, disconnect;
   always light by default).
2. `./gradlew :app:lintDebug` — 0 errors.
3. On the phone (installed `builds/pdfcraft-1.0.1-phase7-debug-arm64.apk`):
   - Phone in dark mode: app and pages stay white with black text.
   - Open a long PDF and fling: pages appear blurry then sharp; the scroll bar shows on the
     right; drag it to jump. Same bar in a .docx and a .xlsx.
   - Notion (needs a test workspace): make an internal integration at notion.so/my-integrations;
     make a goals table with Name + Pages (or Minutes) columns, and an empty tracking table; share
     both with the integration (••• → Connections). In the app: Goals → Notion goals and tracking
     → paste the key → Connect. Choose the tracking table: rows for the last 7 days appear in
     Notion with Date, Pages, Reading minutes, App minutes. Choose the goals table: rows show as a
     table; tick two, "Set 2 as goals": they appear under Your goals with "· Notion". Change a
     target in Notion, Sync now: the goal updates.
   - Failure paths: wrong key → "Notion did not accept the key"; table not shared → "not shared
     with the integration"; flight mode → "No connection".

## Risks
- Network access is new. The key is the user's; if their phone is compromised the key reaches
  whatever they shared with the integration. Mitigation: Keystore encryption, revocable in Notion.
- Goal-guessing from columns can pick the wrong number in unusual tables.
- The PDF preview step costs one small extra render per page the first time it is seen.

## Needs human review
- Privacy wording (About, store listing): the app now uses the internet for the optional Notion link.
- The tracking columns names (`Date`, `Pages`, `Reading minutes`, `App minutes`) are English in
  every language, so tables stay the same across phones. Confirm.
- Russian and Uzbek texts for the Notion sheet.

- Style C on a device: open Settings, Language, About, Reading goals, New goal, a folder, the
  PDF Tools, Go to page, Info, Comments, a note, Add text, Draw signature; long-press remove a
  file; delete a folder; open a password PDF (wrong password turns the header red).

## Rollback
Revert this change set. Saved goals keep working (unknown `title` / `notion` fields are ignored by
older builds). Remove the key: Notion sheet → Disconnect, or revoke the integration in Notion.
