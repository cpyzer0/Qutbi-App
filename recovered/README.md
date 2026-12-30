# Qutbi — recovered source snapshots

This branch is an isolated recovery workspace. It does not replace the original `main` branch.

## Recovered editable Kotlin source

The following 25 Kotlin source files were copied from the newest available CodeAssist Local History snapshot for each identified file. Their paths were inferred from package declarations and source declarations.

- `com.qutbi.app`: AiViewModel
- `com.qutbi.app.data`: AiTools, BillModels, Book, Pomodoro, Quran
- `com.qutbi.app.prayer`: AdhanService
- `com.qutbi.app.reminders`: Focus, Reminders
- `com.qutbi.app.security`: Biometric
- `com.qutbi.app.ui`: AdhanScreen, AssistantsScreen, BillsScreen, FocusScreen, HifzTab, LibraryScreen, MushafReader, PdfReader, PhotoEditor, PrayerSoon, QuranScreen, StyledText, ThemeReveal
- `com.qutbi.app.ui.components`: QutbiComponents

The newest recovered Kotlin snapshot is `BillsScreen`, timestamp `1798626675531` (2026-12-30 UTC). Other files use the newest timestamp found within their own Local History group. This does not prove all recovered files came from one identical build.

## Additional recovery in this branch

- `AndroidManifest.snapshot.xml`: merged manifest from the retained debug build. It is not the original source manifest.
- `resources-merged/`: Arabic and French string resources, default/night values, navigation vector icons and adaptive launcher icon XML copied from merged build resources.
- `quran-data/hafs-uthmani/`: 23 numbered text chunks with contiguous surah:ayah coverage from 1:1 through 114:6, totaling 6,236 verse records. These are raw text chunks, not yet integrated into an app-ready database or JSON asset, and still require comparison against a trusted canonical edition.
- `quran-data/unclassified-arabic-text/`: 13 additional Arabic text snapshots preserved without assigning an unverified purpose.
- `COMPILED_CLASS_INDEX.md`: exact paths of 342 retained compiled Kotlin class files. This includes `MainActivity.class` and other missing-screen bytecode, but bytecode is not original editable Kotlin source.
- `RECOVERY_PROGRESS.md`: current inventory, evidence and remaining gaps.

## Gradle backups

`gradle-backup/` contains the four configuration files found under `.platform/gradle-backup/`. The captured app configuration uses Android Gradle Plugin 8.7.3, Kotlin 2.1.0, compileSdk 36, minSdk 26 and targetSdk 36. These are recovered settings, not a confirmed complete build configuration.

## Remaining gaps

- Original `MainActivity.kt` and several other Kotlin sources were not found in Local History.
- The original source manifest and complete original resource tree are not fully restored.
- The Gradle Wrapper and some project files/dependencies are missing.
- No clean build has been run from this recovery branch.

Do not treat this as a build-ready project yet. Continue recovery in this branch and preserve an independent backup before integrating anything into the original project.
