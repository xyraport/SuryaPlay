package dev.nxnative.android;

/**
 * The geometry of the v2 sun-glow background (SunBackgroundView), with no Android classes: where the glow sits
 * and how big its parts are, in dp (ARC_RADIUS_W is a multiple of the view width). Replaces the v1 drifting
 * sun tile grid; the class name stays so the install step copies the same file set.
 */
final class SunGrid {
    private SunGrid() {}

    static final float GLOW_INSET_DP = 56;     // the glow centre's distance from the right edge
    static final float GLOW_TOP_DP = 72;       // ... and from the top
    static final float GLOW_RADIUS_DP = 220;   // the radial fade's reach
    static final float DISC_DP = 26;           // the solid sun disc's radius
    static final float RING_STEP_DP = 30;      // each faint ring sits this much further out
    static final float PULSE_TRAVEL_DP = 90;   // a tap's ring expands this far as it fades
    static final float ARC_RADIUS_W = 0.9f;    // the horizon arc's radius, as a multiple of the width
    static final float ARC_LIFT_DP = 64;       // how far the arc's top rises above the bottom edge
}
