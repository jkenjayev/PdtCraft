# Phase 1 — library and readers for all file types

## What
First buildable version of the rebuilt app: home/library, PDF reader on the Rust engine, readers
for Word, PowerPoint, Excel, CSV, text and Markdown (with embedded pictures), settings, language,
About, document info. Resources recovered from the published 1.0.0 build.

## Why
The original source was lost; the published build is the only reference.

## How to test
1. `cargo test --manifest-path rust/Cargo.toml` — 8 tests (bridge: open, render, dark pages, errors).
2. `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` — 43 unit tests, lint with 0 errors.
3. Install `app/build/outputs/apk/debug/app-debug.apk` and open one file of each type:
   PDF (scroll, More ▸ Go to page / Copy text / Info), .docx, .pptx, .xlsx (switch sheets), .csv, .md, .txt.
4. Reopen a file from the recent list: it resumes at the last position and shows its percent read.
5. Settings: switch language (EN/RU/UZ), Dark pages = Always (PDF pages turn white-on-black), Keep screen on.
6. Failure paths: a .doc file (legacy message), a renamed non-PDF as .pdf (damaged), a protected PDF (password dialog).

## Rollback
Nothing is deployed. The published Play build (44) is untouched; uninstall
`pdfcraft.android.free.rebuild` from a test device to remove the rebuilt app.
