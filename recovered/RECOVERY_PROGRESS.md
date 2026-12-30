# Qutbi recovery progress — fourth audit

This is an isolated recovery branch. The original `main` and `Force` branches remain untouched.

## Local History audit

- Inspected all 107 files under `.platform/local-history/`.
- Identified 29 Kotlin source snapshots and retained the latest available snapshot for each identified source group.
- Preserved the original Local History snapshots in place; no source code was authored, rewritten, or synthesized during this pass.
- Compared source package declarations with retained compiled Kotlin file-facade names.
- Corrected six recovered source paths using the existing blob objects, without changing file contents:
  - `data/Book.kt` → `data/Catalog.kt`
  - `data/LibraryDb.kt` → `data/Library.kt`
  - `prayer/AdhanService.kt` → `prayer/Adhan.kt`
  - `ui/MushafReader.kt` → `ui/MushafScreen.kt`
  - `ui/FocusScreen.kt` → `ui/TaskViews.kt`
  - `ui/StyledText.kt` → `ui/DirectionalText.kt`

## Editable Kotlin source recovered

There are 29 exact Kotlin source snapshots in the recovery workspace:
- `com.qutbi.app`: AiViewModel
- `com.qutbi.app.data`: AiTools, BillCalculations, BillModels, Catalog, Library, Pomodoro, Quran
- `com.qutbi.app.prayer`: Adhan
- `com.qutbi.app.reminders`: Focus, Reminders
- `com.qutbi.app.security`: Biometric
- `com.qutbi.app.ui`: AdhanScreen, AssistantsScreen, BearStage, BillsScreen, DirectionalText, HifzTab, LibraryScreen, MushafScreen, PdfReader, PhotoEditor, PrayerSoon, QutbiArt, QuranScreen, StudyScreen, TaskViews, ThemeReveal
- `com.qutbi.app.ui.components`: QutbiComponents

The newest recovered Kotlin snapshot is `BillsScreen`, timestamp `1798626675531` (2026-12-30 UTC). Other files use the newest available timestamp found within their Local History groups. This does not prove all 29 files came from one identical build.

## Quran asset recovery

The recovered `Quran.kt` source explicitly reads files from `assets/quran/`. The branch contains this layout under `recovered/assets/quran/`:
- `meta.txt`: 1,438 records (114 surahs, 240 quarters, 480 eighths, 604 pages).
- `text01.txt`–`text23.txt`: 23 verse-numbered chunks; 6,236 verse records.
- `search01.txt`–`search12.txt`: 12 plain-Arabic search chunks; 6,236 lines total.

These assets match the recovered loader's directory and naming convention. They have not been tested by a clean Android build or independently checksum-verified against a trusted canonical edition. Thirteen additional raw Arabic text snapshots are preserved under `recovered/quran-data/unclassified-arabic-text/`.

## Manifest and resources

- `AndroidManifest.snapshot.xml`: merged debug manifest, not the original source manifest.
- `resources-merged/`: 38 files copied unchanged from merged Android build resources, including localized values, fonts and icon resources. These are merged build outputs; the complete original source resource tree is not yet recovered.

## Compiled evidence

- 342 Kotlin-compiled `.class` files are retained under the debug build's `kotlin-classes` directory.
- 344 project DEX archive files are retained under the debug build's `dex-archives/project` directory.
- `COMPILED_CLASS_INDEX.md` lists the exact paths of the retained compiled classes.
- Two APK build artifacts remain in the original build-output paths.

Compiled bytecode and DEX are evidence, not original editable Kotlin source. They have not been decompiled into replacement files.

## Build configuration backups

`gradle-backup/` contains the configuration files found under `.platform/gradle-backup/`. The captured app configuration uses Android Gradle Plugin 8.7.3, Kotlin 2.1.0, compileSdk 36, minSdk 26 and targetSdk 36. These are recovered settings, not a confirmed complete build configuration.

## Remaining gaps

- The original `MainActivity.kt` and several other Kotlin source files were not found in the 107 Local History snapshots.
- Missing compiled file facades include original screens and app modules such as `AccountScreens`, `BackupScreen`, `NotesScreen`, `VaultScreen`, `PrayerScreen`, `ConverterScreen`, `MoreScreen`, `Screens`, `TaskStore`, `PrayerRepo`, `Location`, `Alarms`, `Extras`, `Theme`, `Color`, and `Surahs`. Their compiled artifacts are retained, but their original source text was not found in Local History.
- The original source manifest and complete original resource tree are not fully restored.
- The Gradle Wrapper and some project files/dependencies are missing.
- No clean build has been run from this recovery branch.

## Safety

Recovery remains isolated in `recovery/latest-source-snapshots`. `main` and `Force` were not modified. This pass only preserved original snapshots and moved exact existing Git blobs to verified source filenames; no substitute application code was written.
