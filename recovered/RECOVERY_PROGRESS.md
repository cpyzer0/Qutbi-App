# Qutbi recovery progress — second pass

This directory contains a second, evidence-based recovery pass. It does not overwrite `main` or the original build outputs.

## Recovered in this pass

### Android manifest and merged resources
- `AndroidManifest.snapshot.xml`: the merged manifest captured from the debug build.
- Arabic and French merged string resources, plus default and night theme values.
- Seven app navigation vector icons and the adaptive launcher icon XML.

These are **merged build snapshots**, not guaranteed to be byte-for-byte identical to the original source resource files. Dependency-generated entries may be present.

### Quran text snapshots
- 23 verse-numbered text chunks recovered from CodeAssist Local History.
- Their embedded surah:ayah identifiers form a contiguous sequence from 1:1 through 114:6.
- The chunks contain 6,236 verse records in total.
- The files are preserved separately and named by their first and last verse identifiers. They are not yet merged into an app-ready database or JSON asset.
- 13 additional Arabic text snapshots were preserved separately because they do not carry the same explicit `surah|ayah|` record format and their exact role is not yet confirmed.

The verse coverage is established from the recovered identifiers. The text has not yet been independently checked against a trusted canonical Quran edition, so do not treat this as a completed integrity verification.

### Compiled application evidence
The existing debug build contains 342 Kotlin-compiled `.class` files under the package `com.qutbi.app`. The class inventory includes:
- `MainActivity`
- `NotesScreenKt`, `VaultScreenKt`, `BackupScreenKt`, `AccountScreensKt`
- `PrayerScreenKt`, `StudyScreenKt`, `TaskViewsKt`
- `ConverterScreenKt`, `MoreScreenKt`, `ScreensKt`
- `LibraryScreenKt`, `QuranScreenKt`, `MushafScreenKt`
- `RecordsViewModel`, `TasksViewModel`, `TaskStore`, `PrayerRepo`, `PrayerReceiver`

These are compiled bytecode artifacts, not editable Kotlin source. They can guide later decompilation and reconstruction, but do not replace the missing original source.

## Still missing / not verified
- The original `MainActivity.kt` and several other Kotlin source files were not found in Local History.
- The original source `AndroidManifest.xml` was not found; only the merged build manifest was recovered.
- The original complete resource source tree and binary assets are not fully restored.
- A complete Gradle Wrapper and a verified buildable project structure are still missing.
- No clean build has been run from this recovery branch.

## Safety and provenance
- Recovery is isolated in `recovery/latest-source-snapshots`.
- `main` and `Force` were not changed.
- Each recovered file is copied from an existing Local History or build-output path. No replacement implementation has been fabricated and presented as original source.
