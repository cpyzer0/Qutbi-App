# Qutbi — recovered source snapshots

This recovery branch was created from the existing `main` commit without changing `main`.

## What this is
This is a **partial source recovery**, not a verified, buildable Android project. The recovered Kotlin files were copied from the newest available CodeAssist Local History snapshot for each identified source file. They are placed under `recovered/src/main/java/` using package declarations and class/function names to infer filenames.

## Important limitations
- The original `app/src/main/java` source tree was absent from the uploaded `main` commit.
- The original `AndroidManifest.xml`, complete resource tree, Gradle wrapper, and several core screens/classes (including the original app entry point) were not found in the repository snapshot.
- The APK and compiled Kotlin class files are present in `app/build/`, but they are build outputs, not the original editable source.
- Therefore this branch must **not** be treated as a ready-to-build replacement for the original project.

## Recovered Kotlin source files
- `com.qutbi.app`: AiViewModel
- `com.qutbi.app.data`: AiTools, BillModels, Book, Pomodoro, Quran
- `com.qutbi.app.prayer`: AdhanService
- `com.qutbi.app.reminders`: Focus, Reminders
- `com.qutbi.app.security`: Biometric
- `com.qutbi.app.ui`: AdhanScreen, AssistantsScreen, BillsScreen, FocusScreen, HifzTab, LibraryScreen, MushafReader, PdfReader, PhotoEditor, PrayerSoon, QuranScreen, StyledText, ThemeReveal
- `com.qutbi.app.ui.components`: QutbiComponents

## Build configuration backups
The files in `recovered/gradle-backup/` are copies of the Gradle configuration that was found under `.platform/gradle-backup/`. They are preserved as evidence, not asserted to be a complete build setup.

## Source freshness
The latest recovered source snapshot in this set is BillsScreen, saved at Unix-millisecond timestamp `1798626675531` (2026-12-30 UTC). Other files use the newest timestamp available in their own Local History group. This does not prove these files were all part of one coherent final build.

## Safety
The original `main` and `Force` branches were not overwritten. Continue recovery in a separate branch and keep an independent backup before attempting integration.
