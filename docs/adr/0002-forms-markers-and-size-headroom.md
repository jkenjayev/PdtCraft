# ADR 0002 — Form filling in the bridge, app-drawn note markers, size headroom

Date: 2026-12-15. Status: accepted.

## Context

The original fills PDF forms, shows its own round marker on notes, and the store build must stay
within 11 MB.

## Decisions

1. **Form filling lives in the Rust bridge**, on the engine's own `pdfcraft-forms` crate at the same
   tag as the other crates (v0.14.0). The app is given fields already in page view space and never
   parses a PDF itself. Rejected: reading the form on the Kotlin side — a second PDF parser would
   cost size and could disagree with the engine.
2. **Note markers and form-field highlights are drawn by the app over the page image**, not baked
   into the rendered page. They stay sharp at any zoom, cost no extra render, and a tap can be
   matched against the same rectangles. The comment list therefore carries each comment's
   rectangle and author.
3. **Reading percent is `(position + 1) × 100 / length`** for every file type, because that is what
   the original shows (page 1 of 1 = 100%).
4. **Size**: the forms crate brought the arm64 store build to 10.99 MB. No new native dependency is
   added from here without first removing something or agreeing a new limit.

## Consequences

- A form change is one engine call and one undo step, like every other edit.
- Any new engine feature needs a size measurement in its change note.

## Addendum, 2026-12-15 — open files and the size limit

- Open documents are held in memory by the view model (`OpenFiles`, most recently viewed first),
  not re-read on every switch: switching must keep a PDF's unsaved edits, which live in its engine
  session. The cost is memory, bounded by `OpenFiles.MAX = 8`.
- The 11 MB limit was reached by code alone (11.01 MB). Rather than raise the limit, the two
  largest pictures were re-encoded as lossless WebP (minSdk 26 supports it). This bought 0.10 MB;
  the remaining PNG launcher icons can give roughly another 0.05 MB the same way when needed.
