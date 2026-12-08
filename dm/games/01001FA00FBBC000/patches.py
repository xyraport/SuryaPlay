# MotoGP 20's own code, keyed by the NSO build ID.
# Fullscreen (render wider, 20:9 for phones): the init function at
# main+0x17ccd80 stores the display resolution into a global config
# struct at 0x73ec000 — width at +0x250, height at +0x258.
#   main+0x17cce00: mov w9, #0x500 (1280) -> str w9, [x10, #0x250]
#   main+0x17cce0c: mov w9, #0x2d0 (720)  -> str w9, [x10, #0x258]
# Change the width 1280 -> 1600 (height stays 720): 1600/720 = 2.22:1,
# the Redmi Turbo 3's aspect (2712x1220), so the game renders wider
# instead of letterboxing. Same idea as Grand Bazaar's fullscreen cut
# (1280 -> 1600). Found by probing main's movz immediates, 2026-12-05.
CUTS = {
    '85900efa9b9c21efd59bfd0dae8a6a1c': [
        (0x17cce00, '09a08052', '09c88052', 'Fullscreen: render width 1280 -> 1600 (height 720 kept, 20:9 aspect)'),
    ],
}
