# Phase 10: colour themes, light/dark mode, Notion & sync card

## What
- **Settings** (home ⚙): cards in the desktop style, stacked for a phone.
  - Appearance: Mode (System / Light / Dark), Language (System / English / Русский / Oʻzbekcha),
    Colour theme grid (Classic, Aurora, Ocean, Forest, Sunset, Rose, Graphite) with "Active".
  - Reading: keep screen on, dark pages (now switches).
  - More: Notion & sync (with a "Connected" chip), About.
- **Notion & sync** sheet: setup (key + page link) until connected; then Profile name, Notion page
  (Open), Last synced (+ Sync now), Sync after every session, Background sync (Off / hourly /
  6 hours / daily), Change page or key, Disconnect; then the goals table.
- Home greets the profile name ("Hi, …").
- Full-height sheets stop under the status bar.

- Follow-ups from phone testing:
  - Edit opens the Tools sheet again (user request; reverses the phase 9 change).
  - Page organiser: all seven actions as icons in one row (long-press shows the name).
  - Hold on text while reading selects it (switches to Highlight), drag to stretch.
  - Edit mode: compact selection card (colours + close, then five icon actions) and a slim
    tool bar (tool, one-line hint, colour, Tools icon); long-press an icon to see its name.
  - Language switches in place (MainActivity handles `locale|layoutDirection`), no screen
    restart, so open sheets no longer flash. Russian "System" label shortened.

## Why
User request: adapt the desktop Appearance and Notion & sync cards to mobile. Choices: ADR 0005.

## How to test
1. ⚙ → pick Dark, then Graphite: home, sheets and buttons change; pick Light + Classic to return.
2. Language segment changes the app language (screen restarts).
3. Notion: make an internal integration, share a page with it, paste key + page link → three
   `PdfCraft …` tables appear in the page; Last synced shows "just now".
4. Change the theme in Notion's settings row (Theme = Rose, Updated = now) → Sync now → app turns Rose.
5. Close a file with "Sync after every session" on → a new reading row for today in Notion.
6. Unit tests: `./gradlew :app:testDebugUnitTest` (201 tests; new: `NotionSyncTest` rewritten,
   `SharedSettingsTest`).

## Checked
Emulator (Pixel 7 Pro): Settings light and dark, Graphite theme, home in dark, Notion setup form.
Not seen: the connected Notion card (needs a real key, which I did not ask for); the phone (locked).

## Rollback
Revert this phase's files. Settings keys `app_mode`, `app_theme`, `profile_name`,
`shared_changed_at` are ignored by older builds; the background job (id 4201) is removed with the app or by setting Background sync to Off.
