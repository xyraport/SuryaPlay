<div align="center">

# SuryaPlay

Your own games, running natively on your Android phone.

![release](https://img.shields.io/badge/release-1.0.0-brightgreen)
![license](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)
![platform](https://img.shields.io/badge/platform-Android%2010%2B-green)

[![Facebook](https://img.shields.io/badge/FACEBOOK-blue?style=for-the-badge)](https://www.facebook.com/profile.php?id=61596821867735)
[![Support me on Saweria](https://img.shields.io/badge/SUPPORT%20ME-SAWERIA-orange?style=for-the-badge)](https://saweria.co/komarnadi)

</div>

> [!NOTE]
> SuryaPlay is in active development. The current build is on the
> [releases page](https://github.com/xyraport/SuryaPlay/releases). It is
> not affiliated with Nintendo or any game owner. Android 10 (API 29)
> installs are allowed from this build, but have not been tested on a
> real Android 10 phone yet.

## Contents

[What it is](#what-it-is) | [Supported games](#supported-games) |
[Features](#features) | [What you need](#what-you-need) |
[Getting started](#getting-started) | [Settings worth knowing](#settings-worth-knowing) |
[FAQ](#faq) | [Building](#building) | [Contributing](#contributing) |
[Credits and license](#credits-and-license)

## What it is

SuryaPlay is not an emulator. A game you own runs with its own ARM64 code
directly on your phone's CPU, while SuryaPlay answers the console OS
services it calls and replays its graphics on Vulkan. Shaders are
translated ahead of time into a pack you import, so the phone spends its
time playing, not compiling.

The launcher is built for phones: a dark library with cover art, grouped
settings, per-game profiles, a performance overlay with a frame-time
graph, and a virtual gamepad you can move, resize, and fade.

<!-- Screenshot placeholder: add docs/screenshot-library.png and
     docs/screenshot-overlay.png, then uncomment:
![Library](docs/screenshot-library.png)
![In game](docs/screenshot-overlay.png)
-->

## Supported games

Honest status on the tested device. Anything not listed is untested.

| Game | Title ID | Status |
| --- | --- | --- |
| MotoGP 19 | `01004B800D0E8000` | Playable, about 60 fps. Career livery fixed and verified. |
| MotoGP 20 | `01001FA00FBBC000` | Playable with known issues, see below. |

### Known issues

- MotoGP 20: the Career rider suit renders black (bike livery is fine).
- MotoGP 20: faces look pale in the pre-race scene; normal in race.
- MotoGP 20: heavy performance, roughly 20-27 fps in race, down to
  about 7 fps in the pit, severe drops when the rider falls.
- MotoGP 20: renders at 1280x720; wider fullscreen is not available.
- MotoGP 20: the game name may show corrupted characters in the library.
- Preparing a pack on the phone is not reliable yet. Prepare on PC and
  use **Import pack**; that is the supported path.

## Features

- Dark, phone-first launcher with a game library, search, and per-game
  settings and profiles.
- Performance overlay: FPS, frame-time graph, frame/GPU/CPU times,
  battery, temperature, and RAM, in one small panel.
- Virtual gamepad with editable layout, size, and opacity, plus
  physical controller support.
- Per-game graphics profiles (render scale, shadows, anti-aliasing,
  ambient occlusion, frame-rate cap) baked into the pack, so a shared
  pack plays the same on every phone.
- Mods: per-game mod folders with import, enable/disable, and ordering.
- Custom GPU driver selection (for example Turnip) per game.
- Share-log button for bug reports.

## What you need

- A 64-bit Android phone, Android 10 (API 29) or newer. Android 10 support is new and untested on a real Android 10 phone yet; reports welcome. 12 GB RAM is
  recommended for the heavier titles.
- A dump of a game you own, prepared into a pack on a PC, or a dump
  folder / `.nup` file to add directly.
- Free storage for the game and its pack (several GB per title).

Tested device:

| Device | SoC / GPU | Driver |
| --- | --- | --- |
| Redmi Turbo 3 / Poco F6 | Snapdragon 8s Gen 3, Adreno 735 | Turnip and system Adreno driver |

Other arm64 phones may work but are untested.

## Your games

SuryaPlay ships no games. You bring a dump of a game you own; this
project provides no game files, updates, DLC, keys, or firmware, and
does not link to any. Saves live in the app's own storage, per title.

## Getting started

1. Install the SuryaPlay APK from the releases page.
2. Open SuryaPlay and tap **Add game**.
3. Pick **Import pack** and select the pack prepared on your PC, or add
   a dump folder / `.nup` of a game you own.
4. Wait for the game to show **Ready**, then tap it to play.

## Settings worth knowing

- **Graphics profile**: per game, under the game's settings. Lower
  render scale first if a title is heavy; it costs the least detail.
- **Frame-rate cap**: per game. A stable 30 often feels better than a
  swinging 40.
- **GPU driver**: per game. Try Turnip if the system driver glitches,
  and the system driver if Turnip does.
- **Overlay**: toggle and reset under Settings; the panel can be moved
  out of the way of the gamepad.
- **Share log**: in Settings, for attaching to a bug report.

## FAQ

**Is this an emulator?**
No. The game's own code runs natively on the phone; SuryaPlay provides
the OS services and the Vulkan graphics layer around it.

**Where do I get games or keys?**
Nowhere here. Use dumps of games you own. Requests for game files or
keys are closed without discussion.

**Why is MotoGP 20 slower than MotoGP 19?**
It is heavier on the host right now; see Known issues. The light
profile in its pack is the current best trade-off.

**The Career suit is black in MotoGP 20. Fix?**
Known issue, under investigation. MotoGP 19's equivalent bug is fixed.

**Can I prepare a pack on the phone?**
Not reliably yet. Prepare on PC, then Import pack.

**My game is not listed.**
Then it is untested. Profiles are added per title; see Contributing.

## Building

Requirements: JDK 21, Android SDK/NDK, and the packer stage
(`-PnxPackStage`). Gradle runs from `android/app`, not the repo root.

```powershell
cd android\app
.\gradlew.bat assembleDebug -PnxPackStage=<path-to-stage> -PnxGames="040074A01BF12000,01001FA00FBBC000,01004B800D0E8000" "-PnxVersion=1.0.0" "-PnxVersionCode=100"
```

- `-PnxGames` lists the title IDs compiled into the APK, one host
  library per game. Quote the value in PowerShell, and quote
  `-PnxVersion=1.0.0` too, or PowerShell splits it.
- Version 1.0.0, versionCode 100.
- Sign release builds with your own keystore kept outside the
  repository. Never commit a keystore or its passwords.

## Contributing

Bug reports with a shared log and the exact title/version help most.
New game profiles, host fixes, and launcher work are welcome; keep
per-game values in the game profile, not in code. See
`CONTRIBUTING.md`.

## Credits and license

SuryaPlay is a modified fork of the nxnative / Banana Native codebase:
nxnative by seedds; Banana Native by moceure and contributors. Upstream
copyright notices are kept intact.

The Android APK as a whole is GPL-3.0-or-later, because it contains
GPL-3.0-or-later components (the LSFG frame-generation port and the
shader translator library). The original nxnative files keep their MIT
license. See `LICENSE` and `android/NOTICE.md` for the exact split.
The bundled Orbitron font is under the SIL Open Font License 1.1.

## Disclaimer

SuryaPlay is an unofficial, independent project. It is not affiliated
with, endorsed by, or connected to Nintendo, Milestone, or the owners
of MotoGP or any other game. Game names appear only to describe
compatibility. No game logos or artwork are included.
