# ADR 0005: Colour themes, light/dark mode, and one Notion page

Date: 2026-12-15
Status: accepted (supersedes the "two tables" part of ADR 0004)

## Context
The desktop PdfCraft has an Appearance card (Mode, Language, seven colour themes) and a
"Notion & sync" card that works from one Notion page. The phone app was light-only and asked for
two separate Notion tables. The user asked for the desktop design on the phone and chose:
Mode with Light as the default; one Notion page in which the app makes its own tables;
a background schedule; theme, mode, language and profile name shared through Notion.

## Decisions
1. **Themes**: `AppTheme` holds four swatches; the first drives `primary`. Light and dark Material
   colour schemes are built from it (`schemeFor`). Classic keeps the old blue and is the default.
   Tinted sheet tones (`Tone.band/ink/solid`) now read the scheme, so sheets follow the theme.
2. **Mode**: `AppMode` System / Light / Dark, default **Light**, so nothing changes for existing
   users until they choose. Document pages keep their own colours (Dark pages is separate).
3. **One Notion page**: the user gives a key and a page link. Inside the page the app finds, or
   makes, three tables by title: `PdfCraft reading`, `PdfCraft goals`, `PdfCraft settings`.
   Missing columns are added. The desktop app's own table layout was not available to check, so
   the phone's layout may differ from the desktop's (see "Needs review").
4. **Shared settings**: one row per profile in `PdfCraft settings` (title = profile name, or
   "PdfCraft"), columns Theme, Mode, Language and Updated. Each local change to these (and the
   name) records a time; on sync the newer side wins. A value taken from Notion keeps Notion's time.
5. **Background sync**: Android **JobScheduler** (platform API), periodic, network required,
   persisted across restarts (`RECEIVE_BOOT_COMPLETED`). WorkManager was the first choice but
   pushed the release APK to 11.18 MB, over the 11 MB limit; JobScheduler adds nothing.
6. **Size**: `resourceConfigurations = en, ru, uz` drops library translations the app never shows.
   Release APK (arm64): 10.82 MB.

## Consequences
- Old two-table setups keep their key but must pick a page once ("Connect a Notion page").
- A hand-made table titled like the app's tables with a title column not called "Name" makes the
  settings write fail with a Notion error message; rename it or let the app make a new one.
- Only day totals and the four shared settings go to Notion. No file names or document text.
