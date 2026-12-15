# ADR 0001 — Architecture of the rebuild

Date: 2026-12-14. Status: accepted.

## Context

The source of PdfCraft for Android 1.0.0 was lost. The published build shows a Kotlin + Compose
app (`uz.bellissimo.pdfcraft`) over a Rust library (`libpdfcraft_android.so`) called through
UniFFI/JNA, built on the `pdfcraft-*` crates 0.14.0 of the open-source PdfCraft engine. The Play
build is wrapped in Play's anti-tamper protection, which was not circumvented; the code here is
written new from observed behaviour, the recovered resources and the public engine.

## Decisions

1. **Same stack and versions as the published build** (Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9,
   Compose 1.7.8 / Material 3 1.3.1, minSdk 26, targetSdk 36, UniFFI 0.31, engine v0.14.0), so the
   rebuilt app behaves like the original and can replace it.
2. **The app depends on interfaces, not on the engine.** `PdfEngine`/`PdfSession`, `DocumentSource`,
   `SettingsStore`, `RecentFilesStore`, `LocaleController`, `ReflowParser`, `WorkbookParser`.
   Implementations are chosen in one place (`AppContainer`). New file types are added by
   registering a parser with `DocumentLoader`.
3. **The engine is a git dependency pinned to tag `v0.14.0`**, with the engine's own patches of
   `hayro`, `lopdf` and `vello_common` repeated in `rust/Cargo.toml` (a git dependency does not
   inherit them). `Cargo.lock` is committed.
4. **Office and text formats are parsed in Kotlin** with the platform zip and XML parsers. The
   published library lists no zip or XML crates, so the original did the same. Archives are read
   with entry-count and size limits; XML is parsed with DOCTYPE and external entities disabled.
5. **No new runtime dependencies** beyond those found in the published build. Storage uses
   `SharedPreferences` + `org.json`. `org.json:json` is added for unit tests only.
6. **No permissions.** Files are reached through the system picker or a granted intent URI.

## Consequences

- PDF bytes are handed to the engine in memory (copied once across the FFI). Files are capped at
  300 MB and `largeHeap` is on; a file-descriptor based open would lower peak memory.
- Excel shows stored values: formulas without a cached result are empty and dates appear as stored.

## Addendum (2026-12-14) — editing

7. **Edits are engine annotations, applied in the bridge.** Each change clones the parsed document
   (copy-on-write), applies one `pdfcraft-annot` operation, serialises it as an incremental update and
   rebuilds the renderer from those bytes. Undo and redo keep up to 50 earlier documents. A failed
   change leaves the document untouched.
8. **Nothing is written until the user saves.** Saving writes the whole edited file over the opened
   document through the system file provider; that write is not atomic, so the bytes are produced in
   full first, and a provider that refuses the write leads to "Save copy" instead.
9. **The UI depends on `PdfEditor`**, a separate interface from page rendering, implemented by the
   same session.

## Addendum (2026-12-15) — folders, tags, size

10. **Folders and tags are a view over the recent list, not the file system.** They live in one
    immutable `Library` value with pure operations; the screen reaches them only through the
    `LibraryActions` interface. Moving a file never moves the file on storage.
11. **Drag and drop is in-app pointer handling** (`DragController`), not the platform drag-and-drop
    API: nothing leaves the app, and a hold without movement can still open the file menu.
12. **The store build has a size budget of 11 MB per processor type**, checked by a Gradle task.
    New dependencies and assets must fit inside it. Icons come from the Material set, which the
    shrinker reduces to the ones used.
