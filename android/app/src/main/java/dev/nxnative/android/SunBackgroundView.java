package dev.nxnative.android;

import android.content.Context;

import android.graphics.Canvas;

import android.graphics.Paint;

import android.graphics.RadialGradient;

import android.graphics.Shader;

import android.view.View;

/**
 * Latar SuryaPlay gaya gaming hitam-merah (brief UI): warna dasar gelap, garis diagonal tipis (hatch)
 * dan glow merah elips di pojok kanan atas. Menggantikan motif matahari emas lama.
 * Statis, tanpa alokasi per frame selain shader glow saat ukuran berubah.
 */

public final class SunBackgroundView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float density;

    public SunBackgroundView(Context c) {

        super(c);

        density = getResources().getDisplayMetrics().density;

        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

    }

    /** API lama untuk onResume/onPause: motif statis, tidak ada yang dijalankan */

    public void setRunning(boolean on) {}

    /** API lama untuk ketukan: tidak mengonsumsi sentuhan */

    public boolean pulseAt(float x, float y) { return true; }

    @Override protected void onDraw(Canvas canvas) {

        int w = getWidth(), h = getHeight();

        if (w == 0 || h == 0) return;

        // Glow merah elips di pojok kanan atas: jari-jari horizontal 90% lebar, vertikal 40% tinggi
        canvas.save();

        canvas.translate(w, 0);

        canvas.scale(1f, (h * 0.40f) / Math.max(1f, w * 0.90f));

        paint.setStyle(Paint.Style.FILL);

        paint.setShader(new RadialGradient(0, 0, w * 0.90f,
                new int[] {0x47FF1F3D, 0x00FF1F3D}, new float[] {0f, 1f}, Shader.TileMode.CLAMP));

        canvas.drawCircle(0, 0, w * 0.90f, paint);

        canvas.restore();

        paint.setShader(null);

        // Garis diagonal 135 derajat, 1px tiap 9dp, putih 3%
        paint.setStyle(Paint.Style.STROKE);

        paint.setStrokeWidth(1f);

        paint.setColor(0x07FFFFFF);

        float step = 9f * density;

        for (float x = -h; x < w; x += step) canvas.drawLine(x, h, x + h, 0, paint);

    }

}
