package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;

/**
 * SuryaPlay design system v2 (GitHub release): a dark, console-like launcher theme in code (no layouts, no AndroidX).
 * Deep charcoal-navy surfaces, one warm gold accent and the SuryaPlay maroon as the secondary brand color; a faint
 * sun glow (SunBackgroundView) sits over the background gradient. Cards are dark raised surfaces with a hairline
 * stroke; text is near-white with a muted blue-grey secondary. Type scale: page title 28, heading 20, body 15,
 * small 13, section label 11 extra-bold tracked. Shapes: cards 18 dp, covers 14 dp, buttons 12 dp, chips pill.
 * Every public helper keeps its v1 signature so GpuDriver, GameActivity and the sheets keep compiling unchanged.
 */
final class Ui {
    private Ui() {}

    enum Kind { PRIMARY, TONAL, SOFT, DANGER, QUIET }   // SOFT: an outlined button for use on a tinted surface

    static final int GAP = 12, SECTION_GAP = 24;

    /** The SuryaPlay constants: maroon and gold, warm cream paper, dark ink (the same in both modes, so a white card reads in both). */
    static final int PAPER = 0xFFFFFFFF;        // raised surface (cards, sheets, nav): hp_surface
    static final int SURFACE_2 = 0xFFEEF0F4;    // a step lighter: tonal buttons, chips, icon tiles (hp_surface_2)
    static final int BG = 0xFFF3F4F7;           // the page background (hp_bg)
    static final int INK = 0xFF1C2030, INK_2 = 0xFF5D6272;
    static final int MAROON = 0xFFC92A41, MAROON_DEEP = 0xFF9E1F33, MAROON_BRIGHT = 0xFFC92A41;
    static final int GOLD = 0xFFC92A41;         // the one accent (hp_accent): red, kept under its old name
    static final int LEAF = 0xFF1F7A50;
    static final int DANGER = 0xFFFF7A88;
    static final int TINT_LIGHT = 0xFFFBDDE2;   // a dark red tint for icon tiles on a surface (hp_tint)

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static int col(Context c, int res) { return c.getColor(res); }

    static boolean isNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Text on the gradient background: dark by day, light at night (the gradient is light by day, dark at night). */
    static int ink(Context c) { return INK; }
    static int ink2(Context c) { return INK_2; }

    static GradientDrawable round(int fill, float radiusPx, int stroke, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) g.setStroke(strokePx, stroke);
        return g;
    }

    /** A card's background: white, 20 dp corners, a light warm hairline edge (the same in both modes: the cards are white). */
    static Drawable cardBackground(Context c) { return new ChamferDrawable(PAPER, cardStroke(c), dp(c, 14), dp(c, 1)); }
    static int cardStroke(Context c) { return 0xFFE3A5AF; }

    // ---- Backgrounds (the living gradient, not a flat color) ----

    /** The screen background: a rich multi-stop gradient, dark indigo-violet-teal at night, soft pastel lavender-sky-mint-cream by day. Static (no animation), so it costs nothing. */
    static GradientDrawable background(Context c) {
        int[] colors = {0xFFF3F4F7, 0xFFF3F4F7, 0xFFF3F4F7, 0xFFF3F4F7};
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        g.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return g;
    }

    /** The background's top stop, opaque: the status-bar scrim (Ui.page) in the same tone, so scrolled cards never run under the clock. */
    static int backgroundTop(Context c) { return BG; }

    /** The short gradient bar under a page header: maroon into gold. */
    static GradientDrawable accentBar(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {MAROON_DEEP, GOLD});
        g.setCornerRadius(0);
        return g;
    }

    // ---- Game covers ----

    /** One of five rich maroon two-stop gradients, picked by the title ID: a game's fallback cover always has its own maroon. */
    private static final int[][] COVER_GRADIENTS = {
            {0xFFFBDDE2, 0xFFFBDDE2},
            {0xFFFFFFFF, 0xFFEEF0F4},
            {0xFFFBDDE2, 0xFF4A0A14},
            {0xFFF3F4F7, 0xFFFBDDE2},
            {0xFFEEF0F4, 0xFFE3A5AF},
    };

    static GradientDrawable coverGradient(Context c, String seed) {
        int h = seed == null ? 0 : seed.hashCode() & 0x7fffffff;
        int[] p = COVER_GRADIENTS[h % COVER_GRADIENTS.length];
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, p);
        g.setCornerRadius(0);
        return g;
    }

    /** A cover file downsampled to about targetW px wide, or null when it is missing, unreadable or not an image. Never throws. */
    private static Bitmap coverBitmap(File f, int targetW) {
        if (f == null || !f.isFile() || !f.canRead()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > targetW * 2) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getPath(), opts);
        } catch (OutOfMemoryError | RuntimeException e) {
            return null;
        }
    }

    /**
     * A game's cover: its own art when the pack folder holds icon.png or cover.png (center-cropped, clipped to the rounded corners), else the per-game maroon
     * gradient panel with a big initial. The caller sets the height through the layout params. Never crashes on a missing or broken file.
     */
    static View gameCover(Context c, String titleId, String name, File packDir) { return gameCover(c, titleId, name, packDir, 40); }

    /** The same, with the initial's size for a smaller thumb (the list view's cover). */
    static View gameCover(Context c, String titleId, String name, File packDir, float initialSp) {
        FrameLayout cover = new FrameLayout(c);
        cover.setBackground(coverGradient(c, titleId));
        cover.setClipToOutline(true);   // the bitmap is clipped to the gradient's rounded corners (the background is its outline)
        Bitmap bmp = null;
        if (packDir != null) {
            for (String n : new String[] {"icon.png", "cover.png"}) {
                bmp = coverBitmap(new File(packDir, n), 960);
                if (bmp != null) break;
            }
        }
        if (bmp != null) {
            ImageView iv = new ImageView(c);
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cover.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            String n = name == null ? "" : name.trim();
            TextView t = new TextView(c);
            t.setText(n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT));
            t.setTextSize(initialSp);
            t.setTypeface(face(800));
            t.setTextColor(Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setIncludeFontPadding(false);
            t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cover.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
        return cover;
    }

    /** A touch ripple in peel brown over a shape (the shape is its mask) */
    static Drawable ripple(Context c, Drawable shape) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.BLACK);
        return new RippleDrawable(ColorStateList.valueOf(0x33FF1F3D), shape, mask);
    }

    static Drawable ripple(Context c, GradientDrawable shape) {
        GradientDrawable mask = new GradientDrawable();   // an opaque copy of the shape: a transparent button (QUIET) still shows its ripple
        mask.setColor(Color.BLACK);
        mask.setCornerRadius(shape.getCornerRadius());
        return new RippleDrawable(ColorStateList.valueOf(0x33FF1F3D), shape, mask);
    }

    // Bundled gaming font (Orbitron, SIL OFL 1.1; assets/fonts/OFL.txt), loaded once from assets.
    private static Typeface fontMedium, fontSemiBold, fontBold, fontDisplay, fontDisplayBold;
    private static boolean fontTried;
    static void init(Context c) {
        if (fontTried || c == null) return;
        fontTried = true;
        // Chakra Petch for text, Orbitron for brand/titles/numbers (both SIL OFL 1.1; assets/fonts/OFL*.txt).
        // Each falls back on its own: a missing file never crashes the launcher.
        try { fontMedium = Typeface.createFromAsset(c.getAssets(), "fonts/ChakraPetch-Medium.ttf"); } catch (RuntimeException e) { fontMedium = null; }
        try { fontSemiBold = Typeface.createFromAsset(c.getAssets(), "fonts/ChakraPetch-SemiBold.ttf"); } catch (RuntimeException e) { fontSemiBold = null; }
        try { fontBold = Typeface.createFromAsset(c.getAssets(), "fonts/ChakraPetch-Bold.ttf"); } catch (RuntimeException e) { fontBold = null; }
        try { fontDisplay = Typeface.createFromAsset(c.getAssets(), "fonts/Orbitron-Black.ttf"); } catch (RuntimeException e) { fontDisplay = null; }
        try { fontDisplayBold = Typeface.createFromAsset(c.getAssets(), "fonts/ChakraPetch-Bold.ttf"); } catch (RuntimeException e) { fontDisplayBold = null; }
    }
    static Typeface face(int weight) {
        Typeface f = weight >= 700 ? fontBold : weight >= 600 ? fontSemiBold : fontMedium;
        return f != null ? f : Typeface.create(Typeface.SANS_SERIF, weight, false);
    }
    /** Orbitron for the brand, titles and numbers: Black (900), Bold below it */
    static Typeface faceDisplay(int weight) {
        Typeface f = weight >= 900 ? fontDisplay : fontDisplayBold;
        if (f == null) f = fontDisplayBold != null ? fontDisplayBold : fontDisplay;
        return f != null ? f : face(weight);
    }

    /** A vector icon (res/drawable/ic_*.xml) tinted with a palette color */
    static Drawable icon(Context c, int drawable, int colorRes) {
        Drawable d = c.getDrawable(drawable).mutate();
        d.setTint(col(c, colorRes));
        return d;
    }

    /** A vector icon tinted with a literal color (a mark on a white card, a dock caption's icon). */
    static Drawable iconRaw(Context c, int drawable, int color) {
        Drawable d = c.getDrawable(drawable).mutate();
        d.setTint(color);
        return d;
    }

    // ---- Text ----

    static TextView text(Context c, CharSequence s, float sp, int colorRes, int weight) {
        init(c);
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(col(c, colorRes));
        t.setTypeface(face(weight));
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    /** Text on the gradient background (a game's name under its cover, a header title): dark by day, light at night. */
    static TextView inkText(Context c, CharSequence s, float sp, int weight) {
        init(c);
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(ink(c));
        t.setTypeface(face(weight));
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    static TextView ink2Text(Context c, CharSequence s, float sp, int weight) {
        init(c);
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(ink2(c));
        t.setTypeface(face(weight));
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    /** Text on a white card (a sheet's lines, a dialog's note): always dark, so it reads in both modes. */
    static TextView cardText(Context c, CharSequence s, float sp, int weight) {
        init(c);
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(INK);
        t.setTypeface(face(weight));
        t.setLineSpacing(0, 1.1f);
        return t;
    }


    /** Wordmark SURYAPLAY: "SURYA" putih + "PLAY" merah, Orbitron 900 miring; tag versi opsional di kanan */

    static LinearLayout wordmark(Context c, float sp, String version) {

        init(c);

        LinearLayout row = new LinearLayout(c);

        row.setOrientation(LinearLayout.HORIZONTAL);

        row.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView surya = new TextView(c);

        surya.setText("SURYA");

        surya.setTextSize(sp);

        surya.setTypeface(faceDisplay(900));

        surya.setLetterSpacing(0.10f);

        surya.setTextColor(INK);

        surya.getPaint().setTextSkewX(-0.18f);

        row.addView(surya);

        TextView play = new TextView(c);

        play.setText("PLAY");

        play.setTextSize(sp);

        play.setTypeface(faceDisplay(900));

        play.setLetterSpacing(0.10f);

        play.setTextColor(GOLD);

        play.getPaint().setTextSkewX(-0.18f);

        row.addView(play);

        if (version != null) {

            TextView tag = new TextView(c);

            tag.setText("V" + version);

            tag.setTextSize(sp * 0.72f);

            tag.setTypeface(faceDisplay(700));

            tag.setLetterSpacing(0.08f);

            tag.setTextColor(0xFFFFFFFF);

            tag.getPaint().setTextSkewX(-0.18f);

            tag.setGravity(android.view.Gravity.CENTER);

            tag.setBackground(SkewDrawable.gradient(new int[] {MAROON_DEEP, GOLD}, dp(c, 8)));

            tag.setPadding(dp(c, 14), dp(c, 3), dp(c, 10), dp(c, 3));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);

            lp.leftMargin = dp(c, 6);

            row.addView(tag, lp);

        }

        row.setContentDescription("SuryaPlay" + (version != null ? " " + version : ""));

        return row;

    }

    static TextView title(Context c, CharSequence s) {
        TextView t = inkText(c, s, 30, 900);
        t.setTypeface(faceDisplay(900));
        t.setLetterSpacing(0.06f);
        t.setShadowLayer(0, dp(c, 2), 0, 0xD9FF1F3D);   // the red glitch shadow, no blur
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    /** A card's heading: always dark (the cards are white). */
    static TextView heading(Context c, CharSequence s) { return cardText(c, s, 20, 700); }
    /** A card's body: always dark (the cards are white). */
    static TextView body(Context c, CharSequence s) { return cardText(c, s, 15, 400); }
    /** Small text on a card or in a sheet: always dark (the cards and sheets are white). */
    static TextView small(Context c, CharSequence s) {
        TextView t = cardText(c, s, 13, 400);
        t.setTextColor(INK_2);
        return t;
    }

    /** A rounded little label (the build tag, a step): a full pill now */
    static TextView chip(Context c, CharSequence s) {
        TextView t = ink2Text(c, s, 13, 600);
        t.setBackground(round(SURFACE_2, dp(c, 999), cardStroke(c), dp(c, 1)));
        t.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        return t;
    }

    /** The same, for a white card: dark text on a light gold tint. */
    static TextView cardChip(Context c, CharSequence s) {
        TextView t = cardText(c, s, 13, 600);
        t.setTextColor(GOLD);
        t.setBackground(round(TINT_LIGHT, dp(c, 999), 0, 0));
        t.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        return t;
    }

    /** A group's label above its card (the settings page, a sheet): extra-bold, wide tracking */
    static TextView section(Context c, CharSequence s) {
        String label = "// " + String.valueOf(s).toUpperCase(java.util.Locale.ROOT);
        TextView t = ink2Text(c, label, 11, 600);
        android.text.SpannableString span = new android.text.SpannableString(label);
        span.setSpan(new android.text.style.ForegroundColorSpan(GOLD), 0, 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setText(span);
        t.setAllCaps(false);
        t.setLetterSpacing(0.28f);
        t.setPadding(dp(c, 4), 0, 0, 0);
        t.setAccessibilityHeading(true);
        return t;
    }

    /** A short state: a colored dot and a word (Ready, Shaders needed, …) */
    static TextView status(Context c, CharSequence s, int colorRes) {
        TextView t = inkText(c, "", 12, 600);
        status(t, s, colorRes);
        return t;
    }

    static void status(TextView t, CharSequence s, int colorRes) {
        String label = String.valueOf(s);
        if (label.equals("Ready") || label.startsWith("Ready ")) label = "SIAP MAIN";
        else if (label.equals("Checking...")) label = "MEMERIKSA";
        else if (label.equals("Not supported")) label = "BELUM SIAP";
        t.setText("\u25C6 " + label);
        t.setLetterSpacing(0.16f);
        t.setTextColor(colorRes == R.color.hp_danger ? DANGER : colorRes == R.color.hp_leaf ? LEAF : colorRes == R.color.hp_accent ? GOLD : INK_2);   // v2 literal colors; callers pass the v1 resource ids
        Context c = t.getContext();
        t.setBackground(round(SURFACE_2, dp(c, 999), cardStroke(c), dp(c, 1)));
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    /** A small warning chip ("! Pack from other tools") whose tap shows the whole sentence in a small dialog */
    static TextView warnChip(Activity a, CharSequence s, CharSequence title, CharSequence message) {
        TextView t = inkText(a, "!  " + s, 12, 600);
        t.setTextColor(GOLD);
        t.setBackground(ripple(a, round(TINT_LIGHT, dp(a, 999), 0, 0)));
        t.setPadding(dp(a, 10), dp(a, 5), dp(a, 12), dp(a, 5));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setContentDescription(s + ": tap for details");
        t.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle(title).setMessage(message).setPositiveButton("OK", null).show());
        return t;
    }

    /** A game's tile: the first letter of its name on maroon, rounded (the small fallback; game cards use the big Ui.gameCover instead) */
    static TextView tile(Context c, String name, int sizeDp) {
        String n = name == null ? "" : name.trim();
        TextView t = inkText(c, n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT), sizeDp * 0.4f, 800);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setBackground(coverGradient(c, name));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    // ---- Cover marks (Home's grid) ----

    /** The "New" pill on a cover's top-left corner: maroon, white text. */
    static TextView newPill(Context c) {
        TextView t = new TextView(c);
        t.setText("New");
        t.setTextSize(10);
        t.setTypeface(face(800));
        t.setTextColor(Color.WHITE);
        t.setBackground(round(GOLD, dp(c, 999), 0, 0));
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        t.setSingleLine(true);
        t.setElevation(dp(c, 2));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    /** The Ready mark on a cover's top-right corner: a leaf-green circle with a cream check. */
    static TextView readyMark(Context c) {
        TextView t = new TextView(c);
        t.setText("✓");
        t.setTextSize(13);
        t.setTypeface(face(800));
        t.setTextColor(0xFF1C2030);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(LEAF);
        t.setBackground(disc);
        t.setElevation(dp(c, 2));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        t.setLayoutParams(new FrameLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        return t;
    }

    /** The "NO SUPPORT" pill for a game this APK has no profile for: dark red, white text. */
    static TextView unsupportedPill(Context c) {
        TextView t = new TextView(c);
        t.setText("NO SUPPORT");
        t.setTextSize(10);
        t.setTypeface(face(800));
        t.setTextColor(Color.WHITE);
        t.setBackground(round(0xFFC92A41, dp(c, 999), 0, 0));
        t.setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        t.setSingleLine(true);
        t.setElevation(dp(c, 2));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    // ---- Containers ----

    /** A card: white, rounded 20 dp, a light warm hairline edge, vertical, 20 dp inside */
    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(cardBackground(c));
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** A card for list rows (settings, the Readiness check): the rows reach close to its edges */
    static LinearLayout listCard(Context c) {
        LinearLayout l = card(c);
        l.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
        return l;
    }

    /** A card inside a card: the tint color, no edge */
    static LinearLayout inner(Context c, int fillRes) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(SURFACE_2, dp(c, 14), 0, 0));
        int p = dp(c, 6);
        l.setPadding(p, p, p, p);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    static LinearLayout.LayoutParams fill() { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    static LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    static LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1); }

    /** Adds v to a vertical parent with a gap above it (none for the first child) */
    static <V extends View> V add(LinearLayout parent, V v, int gapDp) { return add(parent, v, gapDp, fill()); }
    static <V extends View> V add(LinearLayout parent, V v, int gapDp, LinearLayout.LayoutParams lp) {
        if (parent.getChildCount() > 0) lp.topMargin = dp(parent.getContext(), gapDp);
        parent.addView(v, lp);
        return v;
    }

    static View spacer(Context c) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1)); return v; }

    /** A thin tint line between a sheet's groups */
    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(cardStroke(c));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }

    // ---- Pages ----

    /**
     * A page's scrolling column, added to a frame: the same gutter and top spacing on every screen, clear of the status bar, the navigation bar and a cutout (edge
     * to edge, targetSdk 35), at a readable width centered on a wide window, with a scrim in the background's top tone under the status bar so scrolled cards never run under the clock.
     * Returns the column to fill.
     */
    static LinearLayout page(Activity a, FrameLayout frame, int maxWidthDp) {
        View scrim = new View(a);
        scrim.setBackgroundColor(backgroundTop(a));
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            Insets i = android.os.Build.VERSION.SDK_INT >= 30 ? in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()) : Insets.of(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            int w = a.getResources().getDisplayMetrics().widthPixels;
            int gutter = dp(a, a.getResources().getConfiguration().screenWidthDp < 360 ? 16 : 24);
            int side = Math.max(gutter, (w - i.left - i.right - dp(a, maxWidthDp)) / 2);
            v.setPadding(side + i.left, i.top + dp(a, 8), side + i.right, i.bottom + dp(a, 24));
            scrim.getLayoutParams().height = i.top;
            scrim.requestLayout();
            return in;
        });
        frame.requestApplyInsets();   // a page built after the first layout gets the insets again (else it starts under the status bar)
        return content;
    }

    /** A page's header, the same on every screen: 72 dp high; a leading view (the SuryaPlay mark, or a back button), the title, and an optional trailing button, with a short gradient bar under it */
    static LinearLayout header(Context c, View leading, CharSequence title, View trailing) { return header(c, leading, title, null, trailing); }

    /** The same, with a small line under the title in the accent yellow (Home: the build identifier, Prefs.buildId), or none when null */
    static LinearLayout header(Context c, View leading, CharSequence title, CharSequence subtitle, View trailing) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout h = row(c);
        h.setMinimumHeight(dp(c, 64));
        if (leading != null) h.addView(leading);
        TextView t = title(c, title);
        t.setAccessibilityHeading(true);
        int pad = dp(c, leading != null ? 14 : 4);
        if (subtitle == null) {
            t.setPadding(pad, 0, dp(c, 8), 0);
            h.addView(t, weight());
        } else {
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(pad, 0, dp(c, 8), 0);
            col.addView(t);
            TextView s = ink2Text(c, subtitle, 11, 600);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setTextIsSelectable(true);
            col.addView(s);
            h.addView(col, weight());
        }
        if (trailing != null) h.addView(trailing);
        wrap.addView(h);
        View accent = new View(c);
        accent.setBackground(accentBar(c));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(c, 48), dp(c, 3));
        ap.topMargin = dp(c, 10);
        wrap.addView(accent, ap);
        return wrap;
    }

    /** The back button of a page's header */
    static ImageView back(Context c, View.OnClickListener l) { return iconButton(c, R.drawable.ic_back, "Back", Kind.TONAL, l); }

    // ---- Buttons ----

    private static void style(Context c, View b, Kind k, float radiusDp) {
        int fill, stroke = 0;
        switch (k) {
            case PRIMARY: fill = GOLD; break;
            case TONAL: fill = SURFACE_2; stroke = cardStroke(c); break;
            case SOFT: fill = Color.TRANSPARENT; stroke = cardStroke(c); break;
            case DANGER: fill = 0xFFFBDDE2; break;
            default: fill = Color.TRANSPARENT; break;
        }
        b.setBackground(ripple(c, round(fill, dp(c, radiusDp), stroke, stroke != 0 ? dp(c, 1.5f) : 0)));
    }

    private static int textColor(Kind k) {   // literal v2 colors (the resource palette is v1's)
        switch (k) {
            case PRIMARY: return 0xFFFFFFFF;
            case DANGER: return DANGER;
            case QUIET: return GOLD;
            default: return INK;
        }
    }

    /**
     * A button: 52 dp high, 18 dp corners, one line (labels are kept short; the button grows to fit its label, and a half-width one ellipsizes rather than wraps).
     * PRIMARY banana yellow, TONAL the soft tint, SOFT an outline, DANGER red-orange on its tint, QUIET text only in the accent. Disabled ones fade
     */
    static Button button(Context c, CharSequence s, Kind k, View.OnClickListener l) {
        Button b = new Button(c) {
            @Override public void setEnabled(boolean on) { super.setEnabled(on); setAlpha(on ? 1f : 0.42f); }
        };
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(face(k == Kind.PRIMARY ? 700 : 600));
        b.setLetterSpacing(0f);
        b.setStateListAnimator(null);
        b.setMinWidth(dp(c, 64));
        b.setMinimumWidth(dp(c, 64));
        b.setMinHeight(dp(c, 50));
        b.setMinimumHeight(dp(c, 50));
        int h = dp(c, k == Kind.QUIET ? 12 : 18);
        b.setPadding(h, 0, h, 0);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setTextColor(textColor(k));
        style(c, b, k, 12);
        b.setOnClickListener(l);
        return b;
    }

    /** A card's big action (Play, Prepare, Add game): an icon and a label centered, 56 dp high; setText changes the label, setIcon the icon */
    static final class Action extends LinearLayout {
        final ImageView icon;
        final TextView label;
        final Kind kind;

        Action(Context c, int drawable, CharSequence s, Kind k, View.OnClickListener l) {
            super(c);
            kind = k;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER);
            setMinimumHeight(dp(c, 56));
            setPadding(dp(c, 10), 0, dp(c, 10), 0);
            style(c, this, k, 14);
            setClickable(true);
            setFocusable(true);
            icon = new ImageView(c);
            icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(icon, new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
            label = inkText(c, s, 16, 700);
            label.setTextColor(textColor(k));
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams lp = wrap();
            lp.leftMargin = dp(c, 10);
            addView(label, lp);
            setIcon(drawable);
            setOnClickListener(l);
        }

        void setText(CharSequence s) { label.setText(s); setContentDescription(s); }

        void setIcon(int drawable) {
            icon.setImageDrawable(drawable == 0 ? null : Ui.iconRaw(getContext(), drawable, textColor(kind)));
            icon.setVisibility(drawable == 0 ? GONE : VISIBLE);
        }

        @Override public void setEnabled(boolean on) { super.setEnabled(on); setAlpha(on ? 1f : 0.42f); }
        @Override public CharSequence getAccessibilityClassName() { return Button.class.getName(); }
    }

    static Action action(Context c, int drawable, CharSequence s, Kind k, View.OnClickListener l) { return new Action(c, drawable, s, k, l); }

    /** A square icon button, 44 dp, 14 dp corners (a page's back and settings buttons, a card's ⋯) */
    static ImageView iconButton(Context c, int drawable, String description, Kind k, View.OnClickListener l) { return iconButton(c, drawable, description, k, l, INK); }

    /** The same, with the icon in a literal color (a ⋯ on a game tile, where the icon must read on the gradient). */
    static ImageView iconButton(Context c, int drawable, String description, Kind k, View.OnClickListener l, int iconColor) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(iconRaw(c, drawable, iconColor));
        v.setScaleType(ImageView.ScaleType.CENTER);
        style(c, v, k, 10);
        v.setContentDescription(description);
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(l);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        return v;
    }

    /** A header/dock action: a gold icon in a maroon disc with a caption under it, 64 dp wide (Home's header and dock). Deliberately NOT Peanuts' cream rounded-square tile: the disc echoes the Surya badge and the maroon/gold of the logo. */
    static LinearLayout homeAction(Context c, int drawable, CharSequence caption, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setBackground(ripple(c, round(0, dp(c, 14), 0, 0)));
        b.setPadding(dp(c, 4), dp(c, 2), dp(c, 4), dp(c, 2));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(l);
        b.setContentDescription(caption);
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(iconRaw(c, drawable, GOLD));
        ic.setScaleType(ImageView.ScaleType.CENTER);
        ic.setBackground(round(SURFACE_2, dp(c, 14), cardStroke(c), dp(c, 1)));
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        b.addView(ic, new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        TextView t = new TextView(c);
        t.setText(caption);
        t.setTextSize(10);
        t.setTypeface(face(700));
        t.setTextColor(INK_2);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        LinearLayout.LayoutParams tp = wrap();
        tp.topMargin = dp(c, 2);
        b.addView(t, tp);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    /** A card's ⋯ (Manage): borderless, its icon in the ink color so it reads on the gradient */
    static ImageView more(Context c, String description, View.OnClickListener l) { return iconButton(c, R.drawable.ic_more, description, Kind.QUIET, l, ink(c)); }

    /** Two buttons side by side, each half the width */
    static LinearLayout pair(Context c, View a, View b) {
        LinearLayout r = row(c);
        r.addView(a, weight());
        if (b != null) {
            LinearLayout.LayoutParams lp = weight();
            lp.leftMargin = dp(c, 10);
            r.addView(b, lp);
        }
        return r;
    }

    /** The SuryaPlay mark: a round maroon sun-disc with a gold rim and a play triangle (Home's header, the empty library). */
    static ImageView badge(Context c, int sizeDp) {
        ImageView v = new ImageView(c);
        v.setBackground(new HexLogoDrawable());   // the hexagon mark: red hex, dark core, white play triangle
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    static ProgressBar progress(Context c) {
        ProgressBar bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(ColorStateList.valueOf(GOLD));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(SURFACE_2));
        bar.setScaleY(1.6f);
        return bar;
    }

    // ---- List rows ----

    /** One row of a list card or a sheet: an emoji tile, a title over its current value, and a chevron (or a switch); the whole row is the touch target */
    static final class Setting {
        final LinearLayout view;
        final TextView value;
        Switch toggle;

        Setting(Context c, String emoji, String title, View.OnClickListener l) {
            view = row(c);
            view.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
            view.setMinimumHeight(dp(c, 64));
            view.setBackground(ripple(c, round(Color.TRANSPARENT, dp(c, 14), 0, 0)));
            view.setOnClickListener(l);
            if (emoji != null && !emoji.isEmpty()) {   // the row's emoji as a small rounded tile (the Manage sheet's rows); settings rows pass "" and get none
                TextView tile = new TextView(c);
                tile.setText(emoji);
                tile.setTextSize(20);
                tile.setGravity(Gravity.CENTER);
                tile.setIncludeFontPadding(false);
                tile.setBackground(round(SURFACE_2, dp(c, 12), cardStroke(c), dp(c, 1)));
                tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40));
                tp.rightMargin = dp(c, 12);
                view.addView(tile, tp);
            }
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_VERTICAL);
            col.setPadding(dp(c, 6), 0, dp(c, 8), 0);
            TextView t = cardText(c, title, 17, 600);   // the rows sit on white cards and white sheets: always dark
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(t, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            value = small(c, "");
            value.setMaxLines(1);
            value.setEllipsize(TextUtils.TruncateAt.END);
            value.setVisibility(View.GONE);   // shown by value(…) when there is one
            col.addView(value, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            view.addView(col, weight());
        }

        Setting chevron(Context c) {
            ImageView ch = new ImageView(c);
            ch.setImageDrawable(iconRaw(c, R.drawable.ic_chevron, INK_2));
            ch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.addView(ch, new LinearLayout.LayoutParams(dp(c, 12), dp(c, 12)));
            return this;
        }

        Setting toggle(Context c, boolean on, android.widget.CompoundButton.OnCheckedChangeListener l) {
            toggle = new Switch(c);
            toggle.setShowText(false);
            toggle.setSwitchMinWidth(dp(c, 50));
            android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
            track.addState(new int[] {android.R.attr.state_checked},
                    SkewDrawable.gradient(new int[] {MAROON_DEEP, GOLD}, dp(c, 8)));
            track.addState(new int[] {}, new SkewDrawable(cardStroke(c), 0, dp(c, 8), 0));
            toggle.setTrackDrawable(track);
            toggle.setThumbDrawable(new SkewDrawable(0xFFFFFFFF, 0, dp(c, 6), 0));
            toggle.setChecked(on);
            toggle.setOnCheckedChangeListener(l);
            view.addView(toggle);
            return this;
        }

        Setting value(CharSequence s) { value.setText(s); value.setVisibility(s == null || s.length() == 0 ? View.GONE : View.VISIBLE); return this; }
    }

    // ---- Dialogs ----

    /** A dialog whose content scrolls (a short screen, the folded phone, landscape): every custom dialog view goes through here. Its window is white (the cards), its title dark, its buttons maroon. */
    static AlertDialog.Builder sheet(Activity a, CharSequence title, View content) {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        int p = dp(a, 20);
        content.setPadding(p, dp(a, 4), p, dp(a, 8));
        sv.addView(content);
        return new AlertDialog.Builder(a) {
            private void whiten(AlertDialog d) {
                if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new ChamferDrawable(PAPER, cardStroke(a), dp(a, 14), dp(a, 1)));   // whiten: chamfer
            }
            @Override public AlertDialog create() {
                AlertDialog d = super.create();
                whiten(d);
                return d;
            }
            @Override public AlertDialog show() {
                AlertDialog d = super.show();
                whiten(d);
                TextView t = d.findViewById(android.R.id.title);
                if (t != null) t.setTextColor(INK);
                Button positive = d.getButton(AlertDialog.BUTTON_POSITIVE);
                if (positive != null) positive.setTextColor(GOLD);
                Button negative = d.getButton(AlertDialog.BUTTON_NEGATIVE);
                if (negative != null) negative.setTextColor(INK_2);
                Button neutral = d.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (neutral != null) neutral.setTextColor(INK_2);
                return d;
            }
        }.setTitle(title).setView(sv);
    }

    /** The adapter for a single-choice list whose option text stays readable on the dark dialog background. */
    static android.widget.ArrayAdapter<String> choiceAdapter(Activity a, String[] labels) {
        return new android.widget.ArrayAdapter<String>(a, android.R.layout.select_dialog_singlechoice, labels) {
            @Override public android.view.View getView(int position, android.view.View convertView, android.view.ViewGroup parent) {
                android.view.View v = super.getView(position, convertView, parent);
                if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(INK);
                return v;
            }
        };
    }

    /** A single-choice dialog whose option text stays readable on the dark dialog background (the stock setSingleChoiceItems text follows the theme and comes out dark). */
    static void singleChoice(Activity a, String title, String[] labels, int checked, android.content.DialogInterface.OnClickListener onPick) {
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(a, android.R.layout.select_dialog_singlechoice, labels) {
            @Override public android.view.View getView(int position, android.view.View convertView, android.view.ViewGroup parent) {
                android.view.View v = super.getView(position, convertView, parent);
                if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(INK);
                return v;
            }
        };
        new AlertDialog.Builder(a).setTitle(title)
                .setSingleChoiceItems(adapter, checked, onPick)
                .setNegativeButton("Cancel", null).show();
    }

    /**
     * Asks before something is deleted or forgotten: what goes and what stays, in the message; the yes button in the danger color, Cancel the default.
     */
    static void confirmDanger(Activity a, String title, CharSequence message, String yes, Runnable r) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setMessage(message)
                .setPositiveButton(yes, (x, w) -> r.run()).setNegativeButton("Cancel", null).create();
        d.setOnShowListener(x -> {
            Button b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (b != null) b.setTextColor(DANGER);
            Button n = d.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (n != null) n.requestFocus();
        });
        d.show();
    }
}

