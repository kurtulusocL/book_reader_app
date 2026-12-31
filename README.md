# Audiobook — PDF, EPUB, DOCX & TXT Reader for Android

A native Android app (Kotlin, Jetpack Compose) that reads your own PDF, EPUB, Word (DOCX) and text (TXT) books aloud with the phone's built-in text-to-speech engine. Reading continues with the screen off and in the background, and it can be controlled from the notification, the lock screen, a home-screen widget and headset buttons.

- App name: **Sesli Kitap** (Turkish) · **Audiobook** (English) · **Audiolibro** (Spanish)
- Package: `com.kurtulusocl.bookreader` · Version 1.0
- Status: working and tested on real devices; **not yet published on Google Play**

> **Built with vibe coding.** Every decision in this project was made by me, Kurtuluş Öcal: the architecture and package structure, features and their behaviour, UI/UX and screen flow, visual design, logo and colour palette, the dependency policy, privacy and permission choices, and the release plan. Claude (Anthropic) wrote the code under my direction, step by step. I built, ran and tested every version on an emulator and on real phones (Huawei with Android 8.1, Xiaomi) over USB debugging.

---

## What it does

You pick a book file on your phone; the app extracts its text and speaks it **sentence by sentence**, highlighting the sentence being read. The app ships with **no books** — you add your own files, and nothing leaves the device.

### Supported formats

| Format | How it is read |
|---|---|
| PDF | Page by page with Pdfium; text is rebuilt into paragraphs and cached per page. Optional removal of running headers/footers and footnotes. |
| EPUB | Platform ZIP and XML APIs only; chapters in reading order, ~3,000-character virtual pages, table of contents from EPUB 3 navigation or EPUB 2 NCX. |
| DOCX | Platform ZIP and XML APIs only; paragraphs and table cells in order, headings start new pages and form the chapter list. |
| TXT | UTF-8 (with or without BOM), UTF-16 (BOM) and Windows-1254 fallback; hard-wrapped lines are joined into paragraphs. Up to 30 MB. |

Pages with no text (scanned images) are skipped. There is no OCR by design.

### Interface languages
English, Turkish, Spanish (Spain) and Spanish (Latin America). The app follows the phone language and falls back to English.

---

## Features

**Library**
- Covers (EPUB cover image or the first PDF page), title, author, progress bar, page count and estimated time left.
- Search by title and author with letter folding (`ayse` finds `Ayşe`; ı/İ/i, ş/s, ç/c, ğ/g, ö/o, ü/u are treated as equal).
- Filters (All / Reading / Finished), sorting (last listened, date added, title, author; ascending/descending).
- Automatic and manual "Finished" mark.
- Add books from the file picker, from "Open with" / "Share" in other apps, or by sharing selected text from a browser.
- Duplicate-name handling with a date suffix (`Book_2026-10-18`).

**Reader**
- Sentence highlighting; tap any sentence to start reading from there.
- Controls: previous page · previous sentence · play/pause · next sentence · next page (sentence buttons sit in the middle on purpose).
- Speed 50%–250%, go to page, full-book search, bookmarks, chapter list, sleep timer (15–90 minutes or custom, up to 720).
- Book language is detected automatically from a sample of pages (tr, en, es, de, fr, it, pt) and can be corrected; voices are listed per language with offline voices first.

**Settings**
- Theme: System / Light / Dark with the app's own palette (no dynamic colours).
- Headset buttons on/off and press window (500 / 800 / 1100 ms).
- Text to skip: web addresses, PDF headers/footers, PDF footnotes.
- Pronunciation rules (e.g. `Dr.` → `Doctor`) applied only to the speech, not to the text on screen.
- Backup and restore of positions, bookmarks, finished marks, languages and settings to a single JSON file stored wherever the user picks (phone, SD card, Google Drive through the system picker). Restore also works before the books are re-added.
- Battery-optimization guidance with buttons to the standard Android settings screens.

**Playback**
- Foreground media service with a persistent notification, lock-screen and MediaSession controls, and a partial wake lock while playing.
- Headset buttons: single press play/pause, double press next sentence, triple press previous sentence.
- Pauses on calls, other audio and headset unplug; resumes after short interruptions.
- Home-screen widget (4×2): cover, title, page, previous/next sentence, play/pause, open library, and resume-where-you-left-off even when the app is closed.

---

## Architecture

Single-module Android app with manual dependency injection (`AppContainer`) and no DI framework.

```
com.kurtulusocl.bookreader
  data/        BookRepository (interface), Room implementation, importer, storage, book identity
  data/db/     Room database, entities, DAOs
  backup/      backup manager, JSON codec, matcher, pending restore
  text/        BookSession / BookTextSource abstractions, paginator, URL filter, covers
  pdf/         Pdfium text source, page cleaner, header/footer and footnote removers
  epub/        EPUB parser and HTML text extractor
  docx/        DOCX parser
  plaintext/   TXT parser and encoding detection
  language/    stop-word based language detection
  search/      book search and letter folding
  speech/      BookReaderEngine (state machine), sentence splitter, TTS speaker, audio focus,
               reading-time estimator
  playback/    PlaybackService (foreground service, notification, MediaSession),
               headset button detector, silent audio player
  widget/      home-screen widget (RemoteViews)
  settings/    app settings and pronunciation list
  ui/          Compose screens: library, reader, settings, theme
```

Key boundaries:
- **`BookTextSource` / `BookSession`** — adding a new format means writing a new text source; the engine and UI only see pages and chapters.
- **`BookRepository`** — the UI never touches Room directly.
- **`PlaybackController`** — the only surface the UI and the service talk to; the real work is in `BookReaderEngine` (`IDLE → LOADING → READY ⇄ PLAYING`, `FAILED`), exposed as a single `StateFlow`.
- **`Speaker`** — abstracts TTS so another speech engine can be plugged in later.

**No hard-coded values:** strings live in `strings.xml` (4 locales), numbers, durations and limits in `config.xml`, colours in `colors.xml`, language word lists in `language_detection.xml`, sizes in `Dimensions.kt`.

---

## Tech stack

| | |
|---|---|
| Language / build | Kotlin 2.4.10, AGP 9.4.1, KSP 2.3.11, Java 11 target |
| SDK | minSdk 26 (Android 8.0), target/compile SDK 37 |
| UI | Jetpack Compose (BOM 2026.02.01), Material 3 |
| Database | Room 2.8.5 (schema export enabled, migrations without data loss) |
| PDF | `io.legere:pdfiumandroid` 2.0.3 |
| EPUB / DOCX / TXT | No external library — platform APIs only (`java.util.zip`, `android.util.Xml`, `android.text.Html`) |
| Speech | Android `TextToSpeech`, `MediaSession`, `AudioFocusRequest` |

EPUB, DOCX and TXT are parsed without third-party libraries on purpose: no license, toolchain-compatibility or size risk.

### Permissions and privacy
`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `WAKE_LOCK`. **No storage permission and no internet permission.** Book files are copied into the app's private folder and are never sent anywhere. (The phone's own TTS engine may use online voices, depending on the voice the user picks.)

---

## Building

1. Open the project in Android Studio.
2. Build → Clean Project → Assemble Project → Run ▶.
3. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

`local.properties` is not in the repository; Android Studio creates it with your SDK path.

---

## Known limitations

- Scanned (image-only) PDFs and DRM-protected EPUBs cannot be read.
- EPUB and TXT files are loaded fully into memory; very large EPUBs may open slowly.
- Header/footer and footnote removal in PDFs is heuristic.
- Voice quality depends on the TTS engine installed on the phone.
- Some Bluetooth headsets do not send double/triple presses to apps.

## Roadmap
Before publishing on Google Play: AdMob with the UMP consent form, a privacy policy, Play Console forms, a signed release build with R8 testing, closed testing, store listings in three languages, native-speaker review of the Spanish texts and wider device testing. Later candidates: pitch control, Android Auto and in-app translation. See `ROADMAP.md` (Turkish).

---

## License

Released under the [MIT License](LICENSE). Pdfium Android is used under its own license.

**Author:** Kurtuluş Öcal — [GitHub](https://github.com/kurtulusocL) · [LinkedIn](https://www.linkedin.com/in/ocalkurtulus)
