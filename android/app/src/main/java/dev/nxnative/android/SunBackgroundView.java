package dev.nxnative.android;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * SuryaPlay v2 background motif, drawn in code over the page gradient: one soft gold sun glow in the top-right
 * corner, a thin maroon horizon arc low on the screen, and a few faint concentric rings around the glow.
 * Static (no drift, no per-frame allocation), so it costs nothing while scrolling; a tap pulses a ring out
 * from the glow once ({@link #pulseAt}). The geometry constants live in SunGrid.
 */
public final class SunBackgroundView extends View {
    private static final long PULSE_MS = 420;
    private static final int GOLD = 0xFFE3B341;
    private static final int MAROON = 0xFF8B1E3F;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private long pulseAtMs;   // uptime of the last pulse, 0 = none

    public SunBackgroundView(Context c) {
        super(c);
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Kept for the activity's onResume/onPause calls; the v2 motif is static, so there is nothing to start. */
    public void setRunning(boolean on) {}

    /** A tap anywhere pulses one ring out of the sun glow. Always returns true (the tap is never consumed). */
    public boolean pulseAt(float x, float y) {
        pulseAtMs = SystemClock.uptimeMillis();
        invalidate();
        if (ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(PULSE_MS);
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float cx = w - SunGrid.GLOW_INSET_DP * density;
        float cy = SunGrid.GLOW_TOP_DP * density;
        float r = SunGrid.GLOW_RADIUS_DP * density;

        // The glow: gold fading to transparent.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, r,
                new int[] {0x2EE3B341, 0x14E3B341, 0x00E3B341},
                new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);

        // The sun disc itself, small and solid, with two faint rings.
        paint.setColor(GOLD);
        paint.setAlpha(46);
        canvas.drawCircle(cx, cy, SunGrid.DISC_DP * density, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density));
        for (int k = 1; k <= 2; k++) {
            paint.setAlpha(34 - k * 10);
            canvas.drawCircle(cx, cy, (SunGrid.DISC_DP + k * SunGrid.RING_STEP_DP) * density, paint);
        }

        // A pulse ring expanding from the disc, once.
        long age = pulseAtMs == 0 ? PULSE_MS : SystemClock.uptimeMillis() - pulseAtMs;
        if (age < PULSE_MS && ValueAnimator.areAnimatorsEnabled()) {
            float t = age / (float) PULSE_MS;
            paint.setColor(GOLD);
            paint.setAlpha(Math.round(70 * (1f - t)));
            canvas.drawCircle(cx, cy, (SunGrid.DISC_DP + t * SunGrid.PULSE_TRAVEL_DP) * density, paint);
            postInvalidateDelayed(16);
        }

        // The horizon: one wide maroon arc near the bottom, very faint.
        paint.setColor(MAROON);
        paint.setAlpha(40);
        float arcR = w * SunGrid.ARC_RADIUS_W;
        canvas.drawCircle(w / 2f, h + arcR - SunGrid.ARC_LIFT_DP * density, arcR, paint);
        paint.setAlpha(255);
    }
}
