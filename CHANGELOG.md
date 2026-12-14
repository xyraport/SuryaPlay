# Changelog

## 1.0.3 - 2026-12-14

- Fixed a v1.0.2 regression that blocked phones whose system Vulkan is 1.1
  even when a Vulkan 1.3 or newer Turnip driver was selected.
- The launch check now uses the GPU driver that will actually run the game,
  including the selected custom driver, instead of the system Vulkan version
  alone.
- Corrected the in-app changelog and FAQ. Version 1.0.1 no longer duplicates
  1.0.2, Vulkan 1.1 with Turnip is explained, and known issues name the
  affected game.
- No game, pack, save, or settings changes.

## 1.0.2 - 2026-12-13

- Added Story of Seasons: Grand Bazaar 1.5.0 support, playable at about
  30 fps with a Turnip driver. DLC is not included yet.
- Added Indonesian language mod support for Grand Bazaar through the game's
  Mods menu; keep the game language on English.
- New light Library and Settings design with settings tabs and a wider
  in-game side panel.
- Added Auto / Handheld / Docked console modes, separate docked and handheld
  resolutions, resolution scale, and per-game display settings. Fullscreen
  remains a known issue.
- Added a per-game Cheats menu. Codes are stored, but the host does not apply
  cheats in-game yet.
- Save restore fixes, and fixes for garbled icons and text, unreadable hero
  text, and white-on-white side panel text.
- Known regression, fixed in 1.0.3: phones with system Vulkan 1.1 were
  blocked even when a compatible Turnip driver was selected.

## 1.0.1 - 2026-12-10

- Added MotoGP 24 support, including update 1.0.5, boot and races.
- Fixed MotoGP 24 official livery colours, the name keyboard, and an FPS
  drop caused by file-open logging.
- Added MotoGP 24 season mod support.
- MotoGP 19 Career rider suit and bike colours remained fixed and verified.
- Restored MotoGP 20 original graphics settings with a stable 30 fps target.
- Updated the FAQ with fixed bugs and remaining MotoGP 19, 20 and 24 issues.

## 1.0.0 - 2026-12-08

- First public SuryaPlay release for 64-bit Android 10 or newer.
- MotoGP 19 and MotoGP 20 support through imported packs.
- Phone-first library, grouped settings, custom GPU driver selection,
  performance overlay, virtual gamepad, save backup, changelog, FAQ and
  share-log support.
- Fixed and verified MotoGP 19 Career rider suit and bike colours.

Known issues are listed in the README and the in-app FAQ.