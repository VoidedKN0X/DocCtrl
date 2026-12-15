# DocCtrl

Private, offline viewer for PDFs, EPUB e-books, comic book archives (CBZ, CBT) and pictures in the VKNXWorks Ctrl series. The Android port of DocCtrl-Linux (Rust/GTK, `~/DocCtrl-Linux` on the dev PC): same features, strings and settings file format where Android allows. Kotlin, Jetpack Compose, Material 3, manual DI (`AppContainer`), DataStore for settings, a sealed JSON file for recents. Template: SumCtrl.

## Layout

- `data/doc/` is pure Kotlin (no Android imports except `Documents.kt`), tested on the JVM:
  - `Kinds.kt`: file kinds from name/MIME/first bytes, natural sort, picture sizes from headers.
  - `Archive.kt`: `RandomSource` (positional reads over a `FileChannel`), a zip reader (central directory, stored/deflate, zip64, CRC checked, `DamagedArchiveException` for cut-off files) and a tar reader.
  - `Epub.kt`: port of DocCtrl-Linux's `epub.rs` (forgiving XHTML tokenizer, blocks/spans, EPUB 3 nav and EPUB 2 NCX tables of contents).
  - `PdfObjects.kt`, `PdfFile.kt`, `PdfMeta.kt`: a small PDF object reader for what PdfRenderer doesn't expose: outline, page labels, document info, notes (annotations), what links really do (JavaScript/Launch/GoToR are refused), form field count, permissions. Handles xref tables and streams (PNG predictors), object streams, a scan fallback for broken xrefs, and the standard security handler (RC4/AES-128/AES-256) with the user's password.
  - `Documents.kt`: `PdfDoc` (Android 15 `PdfRenderer` on one thread: render regions, text, search, selection, links, form widgets, `write()` for filled forms) and `ImageDoc` (comics/pictures via `BitmapRegionDecoder`).
- `data/Recents.kt` (sealed with the data key like SumCtrl's history), `data/Library.kt` (SAF tree URIs only, no storage permission), `data/settings/`.
- `ui/reader/`: `ReaderScreen` (open, password), `PagedReader` (pages, zoom, search, selection, links, forms, presentation), `PageViews` (rendering, cache, page colour filters), `ReaderSheets` (menu, contents, all pages, properties, dialogs), `BookReader` (EPUB), `Open.kt` (Open with, Share, Save a copy, Print).
- `ui/home/`: Recent and Library tabs.

## Hard rules

- **No `INTERNET` permission, ever**, and no storage permission: documents come from the system picker, SAF folder grants and VIEW intents.
- **Never run a document's scripts or follow Launch/GoToR actions.** Web links ask first and open only http(s)/mailto.
- **Google-free**, telemetry-free, no WebView. arm64-v8a only (`-Pctrl.emulatorAbi=x86_64` exists for local emulator tests only).
- Every user-facing string in `strings.xml` in en/nl/fr/de. New strings: add them to `~/ctrl-android-tools/docctrl-strings.py` and run `android-strings.py` (it takes translations from DocCtrl-Linux's `data/i18n`).
- Settings open only from the profile picture. Settings file format `docctrl-settings` v1 stays compatible with DocCtrl-Linux.

## Tests

`./gradlew testDebugUnitTest`: JUnit 4 tests for `data/` with synthetic files in `app/src/test/resources/docs` (made by DocCtrl-Linux's `scripts/make-test-docs.py`). CI runs them in the build job.

## Build, signing, releasing, changelog

Exactly as SumCtrl (see its CLAUDE.md): AGP 9.5.1, Gradle 9.9.2, Kotlin 2.4.21, Compose BOM 2026.09.00, compileSdk 37, minSdk 35, targetSdk 36; dependency verification in `gradle/verification-metadata.xml`; `build.yml` with an unsigned build job and a separate sign job checking `EXPECTED_CERT_SHA256` (must match README.md and SECURITY.md); a release only when `versionName` is bumped, with a CHANGELOG section for it.
