package dev.nxnative.android;

import android.graphics.Canvas;

import android.graphics.ColorFilter;

import android.graphics.LinearGradient;

import android.graphics.Paint;

import android.graphics.Path;

import android.graphics.PixelFormat;

import android.graphics.Rect;

import android.graphics.Shader;

import android.graphics.drawable.Drawable;

/**
 * Bentuk identitas SuryaPlay gaya gaming hitam-merah (brief UI): panel sudut potong diagonal
 * (kanan atas dan kiri bawah), jajar genjang untuk tombol profil/chip, dan logo hexagon.
 * Tepi 1dp digambar sebagai path luar warna tepi + path dalam warna isi, bukan stroke biasa.
 */

final class ChamferDrawable extends Drawable {

    private final int fill, edge;

    private final int[] gradient;

    private final float cutPx, edgePx;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    ChamferDrawable(int fill, int edge, float cutPx, float edgePx) {

        this.fill = fill; this.edge = edge; this.gradient = null; this.cutPx = cutPx; this.edgePx = edgePx;

    }

    private ChamferDrawable(int[] gradient, int edge, float cutPx, float edgePx) {

        this.fill = gradient[0]; this.edge = edge; this.gradient = gradient; this.cutPx = cutPx; this.edgePx = edgePx;

    }

    static ChamferDrawable gradient(int[] colors, int edge, float cutPx, float edgePx) {

        return new ChamferDrawable(colors, edge, cutPx, edgePx);

    }

    static Path chamferPath(float x, float y, float w, float h, float c) {

        c = Math.max(0, Math.min(c, Math.min(w, h) / 2f));

        Path p = new Path();

        p.moveTo(x, y);

        p.lineTo(x + w - c, y);

        p.lineTo(x + w, y + c);

        p.lineTo(x + w, y + h);

        p.lineTo(x + c, y + h);

        p.lineTo(x, y + h - c);

        p.close();

        return p;

    }

    @Override public void draw(Canvas canvas) {

        Rect b = getBounds();

        if (b.width() <= 0 || b.height() <= 0) return;

        paint.setStyle(Paint.Style.FILL);

        paint.setShader(null);

        if (edgePx > 0 && edge != 0) {

            paint.setColor(edge);

            canvas.drawPath(chamferPath(b.left, b.top, b.width(), b.height(), cutPx), paint);

        }

        float in = edgePx > 0 && edge != 0 ? edgePx : 0;

        if (gradient != null) {

            paint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, gradient, null, Shader.TileMode.CLAMP));

            paint.setColor(0xFFFFFFFF);

        } else paint.setColor(fill);

        canvas.drawPath(chamferPath(b.left + in, b.top + in, b.width() - 2 * in, b.height() - 2 * in, cutPx - in), paint);

        paint.setShader(null);

    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }

    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

}

/** Latar hero mockup: gradient gelap, irisan merah jajar genjang di kanan, garis diagonal tipis, tepi chamfer */

final class HeroDrawable extends Drawable {

    private final float cutPx, edgePx;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    HeroDrawable(float cutPx, float edgePx) { this.cutPx = cutPx; this.edgePx = edgePx; }

    @Override public void draw(Canvas canvas) {

        Rect b = getBounds();

        if (b.width() <= 0 || b.height() <= 0) return;

        float w = b.width(), h = b.height();

        Path clip = ChamferDrawable.chamferPath(b.left, b.top, w, h, cutPx);

        canvas.save();

        canvas.clipPath(clip);

        paint.setStyle(Paint.Style.FILL);

        paint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[] {0xFFFBDDE2, 0xFFF7C9D1, 0xFF0E0E13}, new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));

        paint.setColor(0xFFFFFFFF);

        canvas.drawRect(b, paint);

        // Irisan merah kanan: lebar 190dp dari 390 acuan, tepi kiri miring
        float sliceW = w * 190f / 390f, slant = h * 60f / 204f;

        Path slice = new Path();

        slice.moveTo(b.right - sliceW + slant, b.top);

        slice.lineTo(b.right, b.top);

        slice.lineTo(b.right, b.bottom);

        slice.lineTo(b.right - sliceW, b.bottom);

        slice.close();

        paint.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                new int[] {0xE6FF1F3D, 0x8CA30F24}, null, Shader.TileMode.CLAMP));

        canvas.drawPath(slice, paint);

        // Garis diagonal tipis sejajar tepi irisan
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);

        paint.setStrokeWidth(Math.max(1f, edgePx));

        paint.setColor(0x8CFF1F3D);

        float off = w * 120f / 390f;

        canvas.drawLine(b.right - off + slant, b.top, b.right - off, b.bottom, paint);

        canvas.restore();

        // Tepi chamfer gradient merah ke garis panel
        paint.setStyle(Paint.Style.STROKE);

        paint.setStrokeWidth(edgePx);

        paint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[] {0xFFC92A41, 0xFF4A0A14, 0xFFE3A5AF}, new float[] {0f, 0.38f, 1f}, Shader.TileMode.CLAMP));

        paint.setColor(0xFFFFFFFF);

        canvas.drawPath(ChamferDrawable.chamferPath(b.left + edgePx / 2, b.top + edgePx / 2, w - edgePx, h - edgePx, cutPx), paint);

        paint.setShader(null);

    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }

    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

}

/** Jajar genjang miring (tombol profil performa, chip): titik (s,0), (w,0), (w-s,h), (0,h) */

final class SkewDrawable extends Drawable {

    private final int fill, edge;

    private final int[] gradient;

    private final float skewPx, edgePx;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    SkewDrawable(int fill, int edge, float skewPx, float edgePx) {

        this.fill = fill; this.edge = edge; this.gradient = null; this.skewPx = skewPx; this.edgePx = edgePx;

    }

    private SkewDrawable(int[] gradient, int edge, float skewPx, float edgePx) {

        this.fill = gradient[0]; this.edge = edge; this.gradient = gradient; this.skewPx = skewPx; this.edgePx = edgePx;

    }

    static SkewDrawable gradient(int[] colors, float skewPx) { return new SkewDrawable(colors, 0, skewPx, 0); }

    private Path path(float x, float y, float w, float h, float s) {

        Path p = new Path();

        p.moveTo(x + s, y);

        p.lineTo(x + w, y);

        p.lineTo(x + w - s, y + h);

        p.lineTo(x, y + h);

        p.close();

        return p;

    }

    @Override public void draw(Canvas canvas) {

        Rect b = getBounds();

        if (b.width() <= 0 || b.height() <= 0) return;

        paint.setStyle(Paint.Style.FILL);

        paint.setShader(null);

        if (edgePx > 0 && edge != 0) {

            paint.setColor(edge);

            canvas.drawPath(path(b.left, b.top, b.width(), b.height(), skewPx), paint);

        }

        float in = edgePx > 0 && edge != 0 ? edgePx : 0;

        if (gradient != null) {

            paint.setShader(new LinearGradient(b.left, b.top, b.right, b.top, gradient, null, Shader.TileMode.CLAMP));

            paint.setColor(0xFFFFFFFF);

        } else paint.setColor(fill);

        canvas.drawPath(path(b.left + in, b.top + in, b.width() - 2 * in, b.height() - 2 * in, skewPx), paint);

        paint.setShader(null);

    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }

    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

}

/** Logo hexagon orisinal SuryaPlay: segi enam merah, lubang tengah gelap, segitiga play putih (viewBox 108) */

final class HexLogoDrawable extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Path poly(float[][] pts, float scale, float ox, float oy) {

        Path p = new Path();

        for (int i = 0; i < pts.length; i++) {

            float x = ox + pts[i][0] * scale, y = oy + pts[i][1] * scale;

            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);

        }

        p.close();

        return p;

    }

    @Override public void draw(Canvas canvas) {

        Rect b = getBounds();

        if (b.width() <= 0 || b.height() <= 0) return;

        float scale = Math.min(b.width(), b.height()) / 108f;

        float ox = b.left + (b.width() - 108 * scale) / 2f, oy = b.top + (b.height() - 108 * scale) / 2f;

        paint.setStyle(Paint.Style.FILL);

        paint.setColor(0xFFC92A41);

        canvas.drawPath(poly(new float[][] {{54, 6}, {96, 30}, {96, 78}, {54, 102}, {12, 78}, {12, 30}}, scale, ox, oy), paint);

        paint.setColor(0xFFF3F4F7);

        canvas.drawPath(poly(new float[][] {{54, 20}, {84, 37}, {84, 71}, {54, 88}, {24, 71}, {24, 37}}, scale, ox, oy), paint);

        paint.setColor(0xFFFFFFFF);

        canvas.drawPath(poly(new float[][] {{46, 40}, {74, 54}, {46, 68}}, scale, ox, oy), paint);

    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }

    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

}
