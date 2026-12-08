package dev.nxnative.android;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.View;

/** HexaPlay backdrop: clean dark slate/cyan HUD accent lines & corner brackets without tiled icon grids. */
public final class HexaPlayBackgroundView extends View implements Choreographer.FrameCallback {
    private static final float SPEED_DP = 12f;
    private static final long MIN_FRAME_NS = 15_000_000L;

    private final Paint accentLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hudFrame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgWash = new Paint();
    private final Path path = new Path();
    private final float density;
    private boolean wanted, attached, posted;
    private long lastNs;
    private double phase;
    private int lastW, lastH;

    public HexaPlayBackgroundView(Context c) {
        super(c);
        density = getResources().getDisplayMetrics().density;
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        accentLine.setStyle(Paint.Style.STROKE);
        accentLine.setStrokeWidth(Math.max(1f, 1.2f * density));
        accentLine.setColor(night ? 0x2422D3EE : 0x202563EB);

        hudFrame.setStyle(Paint.Style.STROKE);
        hudFrame.setStrokeWidth(Math.max(1.5f, 1.5f * density));
        hudFrame.setColor(night ? 0x383B82F6 : 0x260284C7);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setRunning(boolean on) { wanted = on; update(); }

    private void update() {
        boolean go = wanted && attached && android.animation.ValueAnimator.getDurationScale() > 0f;
        if (go && !posted) { posted = true; lastNs = 0L; Choreographer.getInstance().postFrameCallback(this); }
        else if (!go && posted) { posted = false; Choreographer.getInstance().removeFrameCallback(this); }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); attached = true; update(); }
    @Override protected void onDetachedFromWindow() { attached = false; update(); super.onDetachedFromWindow(); }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && (w != lastW || h != lastH)) {
            lastW = w;
            lastH = h;
            boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            bgWash.setShader(new LinearGradient(
                0f, 0f, w * 0.85f, h,
                night ? new int[]{0xFF070B14, 0xFF0C1526, 0xFF070B14} : new int[]{0xFFF1F5F9, 0xFFE2E8F0, 0xFFF1F5F9},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
            ));
        }
    }

    @Override public void doFrame(long frameTimeNanos) {
        if (!posted) return;
        if (lastNs != 0L && frameTimeNanos > lastNs) {
            double dt = Math.min((frameTimeNanos - lastNs) * 1e-9, 0.1);
            if (frameTimeNanos - lastNs >= MIN_FRAME_NS) { phase += dt; invalidate(); lastNs = frameTimeNanos; }
        } else { lastNs = frameTimeNanos; }
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (bgWash.getShader() != null) canvas.drawRect(0f, 0f, w, h, bgWash);

        float gap = 56f * density;
        float shift = (float) ((phase * SPEED_DP * density) % gap);
        for (float y = -gap + shift; y < h + gap; y += gap) {
            canvas.drawLine(0f, y, w, y - (w * 0.08f), accentLine);
        }

        float pad = 16f * density;
        float arm = 26f * density;
        path.reset();
        path.moveTo(pad, pad + arm); path.lineTo(pad, pad); path.lineTo(pad + arm, pad);
        path.moveTo(w - pad - arm, pad); path.lineTo(w - pad, pad); path.lineTo(w - pad, pad + arm);
        path.moveTo(pad, h - pad - arm); path.lineTo(pad, h - pad); path.lineTo(pad + arm, h - pad);
        path.moveTo(w - pad - arm, h - pad); path.lineTo(w - pad, h - pad); path.lineTo(w - pad, h - pad - arm);
        canvas.drawPath(path, hudFrame);
    }
}