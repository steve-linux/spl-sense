# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

SPL Sense is an Android sound level meter with calibration (Kotlin, Jetpack Compose, minSdk 26). It works without
Internet access, and the audio is analysed in memory and never recorded.

## Commands

Needs JDK 17+ and Android SDK 36 (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

```sh
./gradlew :app:assembleDebug                                                 # debug APK
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug  # everything CI runs

./gradlew :core:test --tests '*LevelMeterTest'                               # one class
./gradlew :core:test --tests '*LevelMeterTest.low tones*'                    # one test (backtick names, * allowed)
./gradlew :app:testDebugUnitTest --tests '*ScreenTest.calibration'

python3 docs/manuale/pdf.py   # rebuild docs/SPL-Sense-manuale.pdf after editing docs/manuale.md
python3 docs/icona/icona.py   # rebuild the icon resources (ic_launcher_*.xml are generated)
```

- Test class names do not match file names in `core`: `CoreTest.kt`, `ReferenceTest.kt` and `ToolsTest.kt` each hold
  several classes.
- `app` tests run on the JVM with Robolectric, which downloads an Android image while the tests run. A `classMethod`
  failure in `MavenArtifactFetcher` is a download problem, not a broken test.
- `ScreenTest` renders each screen with realistic data, in Italian and the dark theme by default, and writes PNGs to
  `app/build/screenshots`. Look at them after a UI change.
- `pdf.py` needs `markdown-it-py`, `pypdf` and `playwright`; `CHROMIUM` can point to an installed browser.

## Architecture

`core` is pure Kotlin with no Android dependency: all signal processing, acoustics, display recognition and file formats.
`app` holds the microphone, camera, foreground service, storage and Compose UI. New calculations belong in `core`.

There is no dependency injection, ViewModel or navigation library. `SplSenseApp` creates the long-lived objects, and
`ui/SplSenseScreen.kt` holds the tabs, the full-screen modes and the UI copies of the settings.

### Measurement flow

`MeasureService` (foreground, so it survives the screen turning off) starts `MeterEngine`, whose single "meter" thread
reads 48 kHz float audio in blocks of 100 ms. Each block goes through the optional `CorrectionFilter`, then to
`LevelMeter` and `SpectrumAnalyzer`; the result is published as one immutable `MeterState` in a `StateFlow`.

- The measuring state belongs to that thread. The UI changes it only by queueing a `Command` through the engine's public
  methods, and the thread applies it between blocks.
- `LevelMeter` computes all weightings (A, C, Z) and speeds in parallel, so changing what is displayed loses no data.
  Clipping and a muted microphone are detected on the raw block, before the correction filter.
- `LevelMeter` also returns one `SecondRecord` per second. Everything long-term (CSV rows, threshold alert, event Leq,
  hourly levels, doses) is built on those, not on the blocks.
- A `Session` in the engine has one fixed calibration. Switching to another microphone ends it and starts a new one;
  changing the calibration discards it and starts again.

### Calibration

The dB offset is a default sensitivity from the Android CDD (`Calibration`, different for `UNPROCESSED` and
`VOICE_RECOGNITION`) plus the user's correction. Corrections and frequency profiles are stored per microphone, under a key
made of audio source and device (`MeterEngine.describe`). Level and frequency response are separate: a microphone file is
used relative to 1 kHz only, so loading one never changes the level calibration.

Automatic calibration joins `ReferenceCamera` (camera frames), `DisplayReader` (digit recognition) and
`ReferenceComparison` (finds the display delay and the offset, or rejects the result).

### Saved sessions

Each session is a CSV in private storage, written row by row so that an interrupted one stays readable. `# key=value`
lines carry the metadata, notes, position and photos, and can appear between the rows or after them. `SessionCsv` both
writes and parses the format; history, comparison, PDF and KML all start from its `SessionSummary`. Files written by older
versions must remain readable, so treat new keys as optional.

## Constraints

- The phone must stay silent while measuring, or the microphone picks it up: alerts only vibrate or appear on screen,
  and videos have no audio track. The signal generator is the deliberate exception.
- Do not add the `INTERNET` permission or anything that needs the network.
- Do not use `ContextCompat.registerReceiver`. The manifest removes the permission it relies on, because declaring it
  stops Android from updating the first test versions, which were signed with another key.
- Minification stays off in release builds, and dependency versions are pinned on purpose.
- Published APKs are signed with a private key that is not in the repository.

## Conventions

- Code, comments and KDoc are in English. Commits, `README.md`, the manual and the site are in Italian.
- Every UI string goes in both `res/values` (English) and `res/values-it` (Italian).
- Features are also described in `README.md`, `docs/manuale.md` (then rebuild the PDF) and, where relevant,
  `docs/confronto-app.md`. The manual states the app version, so update it together with `versionName` and `versionCode`.
- `site/` is static HTML with no build step. The Content-Security-Policy in `netlify.toml` blocks inline scripts and
  styles and all external resources. Never publish to Netlify without Stefano's consent; when a change to the app makes the
  site outdated, say so.
