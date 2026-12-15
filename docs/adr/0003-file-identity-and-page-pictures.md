# ADR 0003 — One file reached through two uris; first-page pictures

Date: 2026-12-15. Status: accepted.

## Context

Files are keyed by their content uri since phase 1. Android's Downloads provider names the same
file `raw:/storage/…` when it is picked alone and `msf:NN` when it is picked with others, so
multi-select (phase 7) listed one file twice. Phase 7 also stores a picture of every file's first
page, which is a copy of document content.

## Decisions

1. **A newly opened file takes over a list entry when** both uris come from the same provider
   (authority), and name, type and byte size are equal. The entry keeps its star and reading
   position and moves its folder, tags and bookmarks to the new uri; the old picture is deleted.
   An entry that is open as a tab is left alone. Rejected: matching by name alone (different
   files called `scan.pdf` would merge); hashing content (reads every candidate file in full);
   resolving the provider's own ids (not public, differs per provider).
   Accepted risk: two different files of the same provider with the same name, type and exact
   size would be merged. Home-screen widgets that point at the old uri are not moved.
2. **Pictures are never drawn for a file opened with a password**, so a protected page is not
   readable on the home screen. Pictures stay in app-private storage under hashed names, are
   excluded from backup (`allowBackup="false"`), and are deleted when a file leaves the list.
3. **Pictures show the page in its own colours**, never the reading colours: after a save into
   the file the picture is redrawn from storage in a fresh engine session.

## Consequences

The same file picked alone and with others now keeps one entry. Merging is silent; if a wrong
merge is ever reported, the rule can be tightened (for example by also comparing the first bytes).
