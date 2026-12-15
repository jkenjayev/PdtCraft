# PdfCraft for Android

Read documents on your phone. Files stay on this device. Free, no ads, no account, no tracking,
no network permission.

This repository is a rebuild of the app published as `pdfcraft.android.free` 1.0.0 (build 44),
whose original source was lost. Resources (strings in English, Russian and Uzbek, icons, license
list) were recovered from the published build; the code is new. See `docs/feature-inventory.md`
for what is rebuilt and what is not yet.

## Layout

| Path | What |
|------|------|
| `app/` | Android app: Kotlin, Jetpack Compose, Material 3 |
| `app/src/main/java/uz/bellissimo/pdfcraft/domain` | Pure rules: file types, recent list, settings |
| `app/src/main/java/uz/bellissimo/pdfcraft/formats` | Word, Excel, PowerPoint, Markdown, CSV, text parsers (pure JVM) |
| `app/src/main/java/uz/bellissimo/pdfcraft/engine` | `PdfEngine` interface and its Rust-backed implementation |
| `app/src/main/java/uz/bellissimo/pdfcraft/data` | Storage, file access, document loader |
| `app/src/main/java/uz/bellissimo/pdfcraft/ui` | Screens |
| `app/src/main/java/uniffi` | Generated Kotlin bindings. Do not edit |
| `rust/` | UniFFI bridge to the open-source PdfCraft engine (`storytold/pdfcraft`, tag `v0.14.0`) |

## Build

Needs JDK 17, the Android SDK (platform 36), an Android NDK, and Rust with the
`aarch64-linux-android` and `x86_64-linux-android` targets.

```bash
rust/build-android.sh
```

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

```bash
cargo test --manifest-path rust/Cargo.toml
```

The debug build installs as `pdfcraft.android.free.rebuild`, so it can sit next to the Play build.

## Release signing

Updating the existing Play listing needs the original upload key. Keys and passwords are never
stored in this repository; supply them through environment variables or a local, git-ignored
`keystore.properties` when a release build is set up.
