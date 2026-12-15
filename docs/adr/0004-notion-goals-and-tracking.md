# ADR 0004 — Notion goals and tracking with the user's own integration key

Date: 2026-12-15 · Status: accepted

## Context
Users keep reading goals in Notion and want them in the app, and want the app's daily reading
written back into Notion. Until now the app had **no network access at all**: the manifest asked
for no permissions and the About text promises that files stay on the phone.

The user chose: one personal Notion integration key per user, pasted into the app; no PdfCraft
server. In Notion, a key only reaches pages the user shares with that integration (••• →
Connections), so the user decides which tables the app can see.

## Decision
- Add `android.permission.INTERNET`. Only `data/notion/` opens connections, and only to
  `https://api.notion.com/v1/` (`Notion-Version: 2022-06-28`), with 20 s timeouts and an 8 MB cap
  on answers.
- Two tables, chosen in the app from the ones shared with the integration:
  - **Goals table** (read): rows are shown as a table; rows the user ticks become goals. The
    goal's name is the row's title; its target is the first number in a "target / goal / pages /
    minutes / hours" column (hours become minutes); "week" anywhere in the row makes it weekly.
    A goal remembers its row (`notionId`), so a later sync updates it instead of adding another.
  - **Tracking table** (written): one row per day, keyed by its `Date` column, with `Pages`,
    `Reading minutes` and `App minutes`. Missing columns are added to the table. The last 7 days
    are written on each sync, so a missed day catches up.
- What leaves the phone: per-day totals only. No file names, file uris, document text or notes.
- What is read: title, text, number, select, status, multi-select, date, checkbox, url, formula,
  number rollup, id and times. Columns of type people, email, phone, created/edited by, files and
  relations are **skipped** and never stored: the app has no use for personal data.
- The key is encrypted with AES-256-GCM using a key held in the Android Keystore
  (`pdfcraft_notion`), and only the encrypted text is stored, in app-private preferences.
  `allowBackup="false"` already keeps it out of backups. The key is never logged, never shown
  after it is entered (masked field with an explicit "Show"), and kept only after Notion accepts it.
- Sync runs when the user taps "Sync now", when a table is chosen, and on app start when the last
  sync is older than 30 minutes. Failures are quiet on start and explained in the Notion sheet.
- "Disconnect" deletes the key and the chosen tables. Goals already taken stay as normal goals.

## Consequences
- The "no permissions" promise changes to "documents never leave the phone; the optional Notion
  link sends daily reading totals to the user's own Notion". Store listing and About text need
  that wording (human review).
- No server to run or secure; each user's key reaches only what they shared.
- Notion rate limits (about 3 requests/second): a sync makes about 2 calls per day written
  (find + write), so about 15 calls; well within limits, run one at a time.
- Unofficial guesses (which number is the target) can be wrong for odd tables; the table view
  greys out rows with no number, and the user picks rows explicitly.

## Alternatives rejected
- **OAuth public integration**: needs a client secret, so a server; the user chose no server.
- **Storing the key in plain SharedPreferences**: readable on rooted phones and in some backups.
- **A WorkManager job for background sync**: a new dependency for a nice-to-have; sync on start
  is enough for daily totals.
