# Contributing to SuryaPlay

SuryaPlay is a modified fork of Banana Native (nxnative). Please read
`LICENSE` and `android/NOTICE.md` first: the Android APK as a whole is
GPL-3.0-or-later; the original nxnative files keep their MIT license.

## Rules

- Do not upload or link game files, dumps, updates/DLC, keys, firmware,
  prepared packs, shader libraries, or any copyrighted game asset.
  Issues or pull requests asking for them will be closed.
- Do not use Nintendo or MotoGP logos, artwork, or trademarks in code,
  docs, or screenshots. UI screenshots only.
- Keep upstream copyright notices and credits intact. Mark modified files
  as modified where practical.
- No copied code from GPL projects other than what this repository already
  carries under its stated licenses. Design references must be reimplemented,
  not copied.

## Building

Build on a PC with JDK 21, Android SDK/NDK, and Gradle from `android/app`.
See the README for the exact command. A clean clone must build before a
release is tagged.

## Reporting bugs

Use the issue template. Include device, GPU driver, game title ID, and a
log with personal paths removed. Never attach game files or keys.
