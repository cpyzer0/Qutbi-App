# Qutbi — recovered source snapshots

This branch is an isolated recovery workspace. It does not replace the original `main` branch.

## Recovered editable Kotlin source

There are now 29 recovered Kotlin source files, copied from the newest available CodeAssist Local History snapshot for each identified file. Paths were inferred from package declarations and declarations in the source.

- `com.qutbi.app`: AiViewModel
- `com.qutbi.app.data`: AiTools, BillCalculations, BillModels, Book, LibraryDb, Pomodoro, Quran
- `com.qutbi.app.prayer`: AdhanService
- `com.qutbi.app.reminders`: Focus, Reminders
- `com.qutbi.app.security`: Biometric
- `com.qutbi.app.ui`: AdhanScreen, AssistantsScreen, BearStage, BillsScreen, FocusScreen, HifzTab, LibraryScreen, MushafReader, PdfReader, PhotoEditor, PrayerSoon, QutbiArt, QuranScreen, StudyScreen, StyledText, ThemeReveal
- `com.qutbi.app.ui.components`: QutbiComponents

The newest recovered Kotlin snapshot is `BillsScreen`, timestamp `1798626675531` (2026-12-30 UTC). Other files use the newest timestamp found within their own Local History group. This does not prove all recovered files came from one identical build.

## Quran assets restored to the expected layout

The recovered `Quran.kt` loader reads from `assets/quran/`. This branch now contains:
- `meta.txt`: 1,438 metadata records — 114 surahs, 240 quarter divisions, 480 eighth divisions and 604 page starts.
- `text01.txt` through `text23.txt`: 23 verse-numbered chunks covering 1:1 through 114:6, with 6,236 verse records.
- `search01.txt` through `search12.txt`: 12 plain-Arabic search chunks, with 6,236 lines in total, ordered by their verse boundaries.

These assets were restored from Local History and placed under `recovered/assets/quran/`, matching the path and file naming convention used by `Quran.load`. They have not yet been run through an Android build or independently checksum-verified against a trusted canonical edition. The 13 original unclassified Arabic text snapshots (including one earlier duplicate snapshot) are also preserved under `quran-data/unclassified-arabic-text/`.

## Additional recovered evidence

- `AndroidManifest.snapshot.xml`: merged manifest from the retained debug build; not the original source manifest.
- `resources-merged/`: Arabic and French string resources, default/night values, navigation vector icons and adaptive launcher icon XML copied from merged build resources.
- `COMPILED_CLASS_INDEX.md`: exact paths of 342 retained compiled Kotlin class files. This includes `MainActivity.class` and missing-screen bytecode, but bytecode is not original editable Kotlin source.
- `RECOVERY_PROGRESS.md`: current inventory, evidence and remaining gaps.

## Gradle backups

`gradle-backup/` contains the four configuration files found under `.platform/gradle-backup/`. The captured app configuration uses Android Gradle Plugin 8.7.3, Kotlin 2.1.0, compileSdk 36, minSdk 26 and targetSdk 36. These are recovered settings, not a confirmed complete build configuration.

## Remaining gaps

- Original `MainActivity.kt` and several other Kotlin sources were not found in Local History.
- The original source manifest and complete original resource tree are not fully restored.
- The Gradle Wrapper and some project files/dependencies are missing.
- No clean build has been run from this recovery branch.

Do not treat this as a build-ready project yet. Continue recovery in this branch and preserve an independent backup before integrating anything into the original project.
