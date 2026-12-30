# Qutbi — recovered source snapshots

This branch is an isolated recovery workspace. It does not replace the original `main` branch or the `Force` branch.

## Recovered editable Kotlin source

There are 29 Kotlin source snapshots copied verbatim from CodeAssist Local History. The source paths below have been aligned, where possible, with the package declarations and Kotlin file-facade names retained in the debug build:

- `com.qutbi.app`: AiViewModel
- `com.qutbi.app.data`: AiTools, BillCalculations, BillModels, Catalog, Library, Pomodoro, Quran
- `com.qutbi.app.prayer`: Adhan
- `com.qutbi.app.reminders`: Focus, Reminders
- `com.qutbi.app.security`: Biometric
- `com.qutbi.app.ui`: AdhanScreen, AssistantsScreen, BearStage, BillsScreen, DirectionalText, HifzTab, LibraryScreen, MushafScreen, PdfReader, PhotoEditor, PrayerSoon, QutbiArt, QuranScreen, StudyScreen, TaskViews, ThemeReveal
- `com.qutbi.app.ui.components`: QutbiComponents

Six recovered source paths were corrected without changing their blob contents: `Book.kt` to `Catalog.kt`, `LibraryDb.kt` to `Library.kt`, `AdhanService.kt` to `Adhan.kt`, `MushafReader.kt` to `MushafScreen.kt`, `FocusScreen.kt` to `TaskViews.kt`, and `StyledText.kt` to `DirectionalText.kt`. These names match the retained Kotlin compiler facade evidence.

The newest recovered Kotlin snapshot is `BillsScreen`, timestamp `1798626675531` (2026-12-30 UTC). Other files use the newest available timestamp found within their respective Local History groups. This does not prove all 29 files came from one identical build.

## Quran assets restored to the expected layout

The recovered `Quran.kt` loader reads from `assets/quran/`. This branch contains:
- `meta.txt`: 1,438 metadata records — 114 surahs, 240 quarter divisions, 480 eighth divisions and 604 page starts.
- `text01.txt` through `text23.txt`: 23 verse-numbered chunks covering 1:1 through 114:6, with 6,236 verse records.
- `search01.txt` through `search12.txt`: 12 plain-Arabic search chunks, with 6,236 lines in total.

These assets were restored from Local History under `recovered/assets/quran/`, matching the recovered loader's expected directory and names. They have not yet been tested through a clean Android build or independently checksum-verified against a trusted canonical edition. Thirteen additional raw Arabic text snapshots are preserved under `recovered/quran-data/unclassified-arabic-text/`.

## Additional recovered evidence

- `AndroidManifest.snapshot.xml`: merged manifest from the retained debug build; not the original source manifest.
- `resources-merged/`: 38 merged Android resource files copied unchanged from the retained debug build. These include app resources, localized values, fonts and vector/adaptive icon resources. They are merged build outputs, not proof of the complete original source resource tree.
- `COMPILED_CLASS_INDEX.md`: exact paths of 342 retained compiled Kotlin class files. These include compiled evidence for missing screens and app entry code; bytecode is not original editable Kotlin source.
- The retained project DEX archive contains 344 project class DEX files.
- Two APK build artifacts are retained in the original build-output paths.

## Gradle backups

`gradle-backup/` contains the configuration files found under `.platform/gradle-backup/`. The captured app configuration uses Android Gradle Plugin 8.7.3, Kotlin 2.1.0, compileSdk 36, minSdk 26 and targetSdk 36. These are recovered settings, not a confirmed complete build configuration.

## Remaining gaps

- The original `MainActivity.kt` and several other Kotlin source files are not present in the 107 retained Local History snapshots.
- Compiled class and DEX artifacts remain available for evidence, but have not been converted into source files; no decompiled or reconstructed code is being presented as original.
- The original source manifest and complete original resource tree are not fully restored.
- The Gradle Wrapper and some project files/dependencies are missing.
- No clean build has been run from this recovery branch.

Do not treat this as a build-ready project yet. Continue recovery only from exact original snapshots where available, and preserve an independent backup before integrating anything into the original project.
