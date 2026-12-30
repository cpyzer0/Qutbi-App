# Qutbi recovery progress — third pass

This is an isolated recovery branch. The original `main` and `Force` branches remain untouched.

## Editable Kotlin source recovered

There are now 29 Kotlin source snapshots copied from CodeAssist Local History:
- `com.qutbi.app`: AiViewModel
- `com.qutbi.app.data`: AiTools, BillCalculations, BillModels, Book, LibraryDb, Pomodoro, Quran
- `com.qutbi.app.prayer`: AdhanService
- `com.qutbi.app.reminders`: Focus, Reminders
- `com.qutbi.app.security`: Biometric
- `com.qutbi.app.ui`: AdhanScreen, AssistantsScreen, BearStage, BillsScreen, FocusScreen, HifzTab, LibraryScreen, MushafReader, PdfReader, PhotoEditor, PrayerSoon, QutbiArt, QuranScreen, StudyScreen, StyledText, ThemeReveal
- `com.qutbi.app.ui.components`: QutbiComponents

The newest recovered Kotlin snapshot is `BillsScreen`, timestamp `1798626675531` (2026-12-30 UTC). Other files use the newest timestamp found within their own Local History group. This does not prove all recovered files came from one identical build.

## Quran asset recovery

The recovered `Quran.kt` source explicitly reads files from `assets/quran/`. The branch now contains this expected structure under `recovered/assets/quran/`:
- `meta.txt`: 1,438 records (114 surahs, 240 quarters, 480 eighths, 604 pages).
- `text01.txt`–`text23.txt`: 23 verse-numbered chunks; contiguous verse identifiers from 1:1 through 114:6; 6,236 verse records.
- `search01.txt`–`search12.txt`: 12 plain-Arabic search chunks; 6,236 lines total, ordered by their first/last verse boundaries.

The data has been restored to the file names and directory expected by the recovered loader. It has not yet been tested by a clean Android build or independently checksum-verified against a canonical Quran edition. Thirteen raw Arabic text snapshots (one is an earlier duplicate from the same Local History group) are additionally preserved under `recovered/quran-data/unclassified-arabic-text/`.

## Manifest and resources

- `AndroidManifest.snapshot.xml`: merged debug manifest, not the original source manifest.
- `resources-merged/`: Arabic/French values, default/night values, seven app navigation vector icons and adaptive launcher icon XML.
- These are merged build snapshots; dependency-generated values may be present and original source resource files may differ.

## Compiled evidence

The existing debug build retains 342 Kotlin-compiled `.class` files under `com.qutbi.app`. `COMPILED_CLASS_INDEX.md` lists their exact paths. They include `MainActivity.class`, `NotesScreenKt`, `VaultScreenKt`, `BackupScreenKt`, `AccountScreensKt`, `PrayerScreenKt`, `StudyScreenKt`, `TaskViewsKt`, `RecordsViewModel`, `TasksViewModel`, `TaskStore`, and `PrayerRepo`.

Compiled bytecode is not original editable Kotlin source. It may be used as evidence for later decompilation/reconstruction but must not be mistaken for restored source.

## Build configuration backups

`gradle-backup/` contains the four files found under `.platform/gradle-backup/`. The captured app configuration uses Android Gradle Plugin 8.7.3, Kotlin 2.1.0, compileSdk 36, minSdk 26 and targetSdk 36. These are recovered settings, not a confirmed complete build configuration.

## Remaining gaps

- Original `MainActivity.kt` and several other Kotlin source files were not found in Local History.
- The original source manifest and complete original resource tree are not fully restored.
- The Gradle Wrapper and some project files/dependencies are missing.
- No clean build has been run from this recovery branch.

## Safety

Recovery remains isolated in `recovery/latest-source-snapshots`. `main` and `Force` were not modified. No fabricated replacement source has been passed off as original project code.
