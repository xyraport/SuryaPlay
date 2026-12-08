# SuryaPlay

SuryaPlay is a modified fork of Banana Native (nxnative) for Android. It runs
games you own, from your own dumps, natively on the phone: the game's own code
runs on a host that answers the console OS services and implements its
graphics API on Vulkan.

Changes in this fork: a redesigned dark launcher UI, a performance overlay
(FPS, frame-time graph, GPU/CPU/battery/RAM), a redesigned virtual gamepad,
the bundled Orbitron font, per-game profiles and fixes for the titles in the
compatibility table below, and release packaging for Android phones.

Credits: nxnative by seedds; Banana Native by moceure and contributors.
Upstream copyright notices are kept intact; this fork is marked as modified.

## License

The Android APK as a whole is GPL-3.0-or-later, because it contains
GPL-3.0-or-later components (the LSFG frame-generation port and the shader
translator library). The original nxnative files keep their MIT license.
See `LICENSE` and `android/NOTICE.md` for the exact split and credits.
The bundled Orbitron font is under the SIL Open Font License 1.1
(`assets/fonts/OFL.txt` in the app sources).

## Tested devices and drivers

| Device | SoC / GPU | Driver |
| --- | --- | --- |
| Redmi Turbo 3 / Poco F6 | Snapdragon 8s Gen 3, Adreno 735 | Turnip (PurpleVK) and system Adreno driver |

Other arm64 Android phones may work but are untested. Minimum Android is
API 30 (Android 11), 64-bit only.

## Install

1. Install the SuryaPlay APK from the release page.
2. Add a game from a dump of a game you own (dump folder or `.nup`), or
   import a pack prepared on a PC.
3. Launch it from the library.

This project does not provide games, dumps, updates, DLC, keys, firmware, or
prepared packs, and does not link to any. Use only dumps of games you own.

## Build

Requirements: JDK 21, Android SDK/NDK, and the on-device packer stage
(`-PnxPackStage`, see `android/ONDEVICE.md` upstream). Gradle runs from
`android/app`, not from the repository root.

```powershell
cd android\app
.\gradlew.bat assembleDebug -PnxPackStage=C:\BananaNative\stage -PnxGames="040074A01BF12000,01001FA00FBBC000,01004B800D0E8000" "-PnxVersion=1.0.0" "-PnxVersionCode=100"
```

Notes:

- `-PnxGames` lists the title IDs compiled into the APK, one host library
  per game. Quote the value in PowerShell; quote `-PnxVersion=1.0.0` too,
  or PowerShell splits it.
- Version 1.0.0, versionCode 100. The applicationId is
  `dev.nxnative.android`, kept so existing saves and settings carry over;
  it may still change before the first public release.
- A release APK must be signed with your own keystore kept outside the
  repository (see `android/NOTICE.md` and the `nxLive` signing variables in
  `android/app/build.gradle`). Never commit a keystore or its passwords.

## Compatibility

Honest status on the tested device. Anything not listed is untested.

| Game | Status |
| --- | --- |
| MotoGP 19 | Playable, about 60 fps. Career livery rendering fixed and verified 2026-12-08 (suit and bike colored). |
| MotoGP 20 | Playable with known issues below. Career rider suit renders black; performance is heavy. |
| Donkey Kong Bananza | Profile included from upstream; not the focus of this fork's testing. |

## Known issues

- MotoGP 20: Career rider suit is black (bike livery is fine).
- MotoGP 20: faces look pale white in the pre-race scene; normal in race.
- MotoGP 20: heavy performance, roughly 20-27 fps in race, down to about
  7 fps in the pit, severe drops when the rider falls.
- MotoGP 20: renders at 1280x720; wider fullscreen is not available.
- MotoGP 20: the game name may show corrupted characters in the library.
- On-device Prepare is not reliable yet; preparing a pack on PC and using
  Import pack is the supported path.

## Disclaimer

SuryaPlay is an unofficial, independent project. It is not affiliated with,
endorsed by, or connected to Nintendo, Milestone, or the owners of MotoGP
or any other game. All game names are used only to describe compatibility.
No Nintendo or MotoGP logos or artwork are included. You must use dumps of
games you own; this project provides no game files, keys, or firmware.
