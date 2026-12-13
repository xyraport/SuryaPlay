package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.Os;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runs one game in this process (":game"): sets up its folders and environment, starts nxhost_main, and shows a SurfaceView (handed to the host's Vulkan replay with
 * nxhost_set_window) with the newest log lines and the on-screen controls (TouchControls) over it. Gamepad keys and axes, touches, the Activity lifecycle, audio focus and audio route changes go to the host through
 * Native (libnxlaunch.so → libnxhost.so's C interface); all of it reaches the host instance of this process. Leaving ends the process: the host starts once per process.
 */
public final class GameActivity extends Activity implements SurfaceHolder.Callback, InputManager.InputDeviceListener {
    private static final int KEEP_LOGS = 10;

    /* FULLSCREEN11: full screen immersive, swipe tepi buat munculin bar sebentar */
    


    /* FULL23: fullscreen beneran. API 30+ hanya WindowInsetsController,
       TANPA flag legacy setSystemUiVisibility (campuran keduanya di
       Android 15/16 bikin status/nav bar muncul lagi walau toggle On).
       Kalau bar muncul lagi (swipe/screenshot/dialog), listener insets
       menyembunyikan ulang. Toggle Full screen tetap mengontrol on/off. */
    private void hideBars23() {
        try {
            android.view.Window w = getWindow();
            android.view.View d = w.getDecorView();
            if (Prefs.fullscreen(this)) {
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    android.view.WindowManager.LayoutParams lp = w.getAttributes();
                    lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    w.setAttributes(lp);
                }
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(false);
                    android.view.WindowInsetsController c = d.getWindowInsetsController();
                    if (c == null) c = w.getInsetsController();
                    if (c != null) {
                        c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                        c.hide(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.navigationBars());
                    }
                    d.setOnApplyWindowInsetsListener((v, in) -> {
                        if (Prefs.fullscreen(this) && in.isVisible(android.view.WindowInsets.Type.statusBars()))
                            v.postDelayed(() -> hideBars23(), 350);
                        return in;
                    });
                } else {
                    d.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                            | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
            } else {
                w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                d.setOnApplyWindowInsetsListener(null);
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(true);
                    android.view.WindowInsetsController c = d.getWindowInsetsController();
                    if (c == null) c = w.getInsetsController();
                    if (c != null) c.show(android.view.WindowInsets.Type.systemBars());
                } else {
                    d.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
                }
            }
        } catch (Throwable ignore) {}
    }
    void applyFullscreen23() {
        hideBars23();
        try {
            android.view.View d = getWindow().getDecorView();
            d.post(() -> hideBars23());
            d.postDelayed(() -> hideBars23(), 150);
            d.postDelayed(() -> hideBars23(), 600);
            d.postDelayed(() -> hideBars23(), 1500);
        } catch (Throwable ignore) {}
    }
    /* FULL20 cara Peanuts Native: halaman landscape tanpa status bar,
       layar game tanpa system bars (immersive sticky, swipe tepi muncul
       sebentar lalu sembunyi lagi). Toggle Full screen tetap mengontrol:
       ON sembunyi status+nav bar, OFF bar kembali. Diterapkan ulang saat
       focus, resume, dan rotasi (onConfigurationChanged). */
    private void peanutsBars20() {
        try {
            android.view.Window w = getWindow();
            android.view.View d = w.getDecorView();
            if (Prefs.fullscreen(this)) {
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    android.view.WindowManager.LayoutParams lp = w.getAttributes();
                    lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    w.setAttributes(lp);
                }
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(false);
                    android.view.WindowInsetsController c = w.getInsetsController();
                    if (c != null) {
                        c.hide(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.navigationBars());
                        c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    }
                }
                d.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                d.setOnSystemUiVisibilityChangeListener(vis -> {
                    if (Prefs.fullscreen(this) && (vis & android.view.View.SYSTEM_UI_FLAG_FULLSCREEN) == 0)
                        d.postDelayed(() -> peanutsBars20(), 1200);
                });
            } else {
                w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(true);
                    android.view.WindowInsetsController c = w.getInsetsController();
                    if (c != null) c.show(android.view.WindowInsets.Type.systemBars());
                }
                d.setOnSystemUiVisibilityChangeListener(null);
                d.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Throwable ignore) {}
    }
    void applyFullscreen20() {
        peanutsBars20();
        try {
            android.view.View d = getWindow().getDecorView();
            d.post(() -> peanutsBars20());
            d.postDelayed(() -> peanutsBars20(), 150);
            d.postDelayed(() -> peanutsBars20(), 600);
        } catch (Throwable ignore) {}
    }
    /* FULL19: fullscreen kuat, status+nav bar sembunyi beneran */
    private void hideBars19() {
        try {
            android.view.Window w = getWindow();
            android.view.View d = w.getDecorView();
            if (Prefs.fullscreen(this)) {
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    android.view.WindowManager.LayoutParams lp = w.getAttributes();
                    lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    w.setAttributes(lp);
                }
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(false);
                    android.view.WindowInsetsController c = w.getInsetsController();
                    if (c != null) {
                        c.hide(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.navigationBars());
                        c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    }
                }
                d.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            } else {
                w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(true);
                    android.view.WindowInsetsController c = w.getInsetsController();
                    if (c != null) c.show(android.view.WindowInsets.Type.systemBars());
                }
                d.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Throwable ignore) {}
    }
    void applyFullscreen19() {
        hideBars19();
        try {
            android.view.View d = getWindow().getDecorView();
            d.post(() -> hideBars19());
            d.postDelayed(() -> hideBars19(), 150);
            d.postDelayed(() -> hideBars19(), 600);
        } catch (Throwable ignore) {}
    }
    void applyFullscreen11() { /* CRASH18 fullscreen aman, gagal diam */ try { applyFullscreen11Inner(); } catch (Throwable ignored) {} }
    void applyFullscreen11Inner() {
        android.view.Window w = getWindow();
        if (Prefs.fullscreen(this)) {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
                android.view.WindowInsetsController c = w.getInsetsController();
                if (c != null) { c.hide(android.view.WindowInsets.Type.systemBars()); c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
            } else {
                w.getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
        } else {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(true);
                android.view.WindowInsetsController c = w.getInsetsController();
                if (c != null) c.show(android.view.WindowInsets.Type.systemBars());
            } else w.getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) applyFullscreen23(); }


    private TextView overlay;
    private TextView tag, fps, fpsRest;   // the build tag (top right) and the stats panel (top left, Overlay), drawn by the launcher over the game (no GPU work in the host)
    private LinearLayout fpsPanel;
    private PerfGraph perfGraph, perfBar;
    private int fpsTarget = 60;   // the yellow bar's full width: the game's fps cap when one is set (start), else 60
    private Overlay stats;
    private static Boolean overlayEnv;   // DM_OVERLAY in env.txt: overrides the setting for this run (static: a screen created again keeps it)
    private TouchControls controls;
    private SidePanel panel;
    private final HashSet<Integer> pads = new HashSet<>();   // the gamepads connected: the on-screen controls hide while there is one
    private File log;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean input, started;
    private InputManager inputManager;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private AudioDeviceCallback route;
    private boolean routeReady;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().getDecorView().post(() -> applyFullscreen23()); /* CRASH18 tunda fullscreen */
        // This game's own host (libnxhost_<title ID>.so, with its profile compiled in): a game this APK has no profile for gets a sentence, not a crash
        String id = String.valueOf(getIntent().getStringExtra("title_id"));
        try {
            Native.load(id);
            Native.setTextListener(new TextInput(this));
        } catch (IllegalStateException e) {
            setContentView(new FrameLayout(this));
            fail(e.getMessage());
            return;
        }
        FrameLayout root = new FrameLayout(this);
        SurfaceView surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        root.addView(surface);
        // The log's last lines (tail()): bottom left, one block only as high as its text, so it stays clear of the build tag in the corner above
        overlay = overlayText(Gravity.BOTTOM | Gravity.START, 1f);
        root.addView(overlay, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));
        // The on-screen controls take every touch and pass it to the host, which tells controls from touchscreen fingers
        controls = new TouchControls(this, Native.hasInput());
        root.addView(controls, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        // The build tag: always shown, whatever the overlay switches say, so every screenshot and recording names its build; bold, in the top-right corner, dropped below the top edge
        tag = overlayText(Gravity.TOP | Gravity.END, 1f);
        Ui.init(this);
        android.text.SpannableStringBuilder badge = new android.text.SpannableStringBuilder("SURYAPLAY  V" + BuildConfig.VERSION_NAME);
        badge.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFFFFF), 0, 5, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        badge.setSpan(new android.text.style.ForegroundColorSpan(0xFFFF1F3D), 5, 9, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        badge.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFFFFF), 9, badge.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tag.setText(badge);
        tag.setTypeface(Ui.faceDisplay(900)); tag.setTextSize(12); tag.setLetterSpacing(0.10f);
        tag.getPaint().setTextSkewX(-0.18f);
        tag.setShadowLayer(10, 0, 0, 0xB3FF1F3D);
        tag.setBackground(new ChamferDrawable(0xE00C0C10, 0xFFFF1F3D, 8 * getResources().getDisplayMetrics().density, 1));
        tag.setPadding(Math.round(10 * getResources().getDisplayMetrics().density), Math.round(4 * getResources().getDisplayMetrics().density),
                Math.round(10 * getResources().getDisplayMetrics().density), Math.round(4 * getResources().getDisplayMetrics().density));
        FrameLayout.LayoutParams tagLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        tagLp.topMargin = Math.round(10 * getResources().getDisplayMetrics().density);
        tagLp.rightMargin = Math.round(8 * getResources().getDisplayMetrics().density);
        root.addView(tag, tagLp);
        // The log block may grow at most up to the tag's bottom edge (its top margin), so a long log never runs under the tag
        tag.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) overlay.getLayoutParams();
            if (lp.topMargin != b) { lp.topMargin = b; overlay.post(overlay::requestLayout); }
        });
        // The stats panel, kept small so it stays off the game: the FPS line, the yellow bar and frame-time graph under it, then the other rows
        float dp0 = getResources().getDisplayMetrics().density;
        fpsPanel = new LinearLayout(this);
        fpsPanel.setOrientation(LinearLayout.HORIZONTAL);   // overlay satu baris datar ala Winlator
        // overlay datar ala Winlator: tanpa kotak, teks transparan berbayang
        fpsPanel.setPadding(Math.round(4 * dp0), Math.round(2 * dp0), Math.round(4 * dp0), Math.round(2 * dp0));
        fpsPanel.setAlpha(0.92f);
        fpsPanel.setBackground(null);
        // overlay bisa digeser: seret untuk pindah, posisi disimpan
        fpsPanel.setClickable(true);
        fpsPanel.setFocusable(false);
        fpsPanel.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private int startLeft, startTop;
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); downY = e.getRawY();
                        startLeft = lp.leftMargin; startTop = lp.topMargin;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        lp.leftMargin = Math.max(0, startLeft + Math.round(e.getRawX() - downX));
                        lp.topMargin = Math.max(0, startTop + Math.round(e.getRawY() - downY));
                        v.setLayoutParams(lp);
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        Prefs.of(GameActivity.this).edit()
                                .putInt("overlay_x", lp.leftMargin)
                                .putInt("overlay_y", lp.topMargin).apply();
                        return true;
                    default:
                        return false;
                }
            }
        });
        fps = overlayText(Gravity.START, 1f);
        fps.setBackground(null);
        fps.setPadding(0, 0, 0, 0);
        fps.setTypeface(Ui.faceDisplay(900));
        fps.setTextSize(13);
        fps.setShadowLayer(3, 0, 1, 0xCC000000);
        LinearLayout fpsTop = new LinearLayout(this);
        fpsTop.setOrientation(LinearLayout.HORIZONTAL);
        fpsTop.setGravity(Gravity.CENTER_VERTICAL);
        fpsTop.addView(fps, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        perfGraph = new PerfGraph(this, false);
        LinearLayout.LayoutParams graphLp = new LinearLayout.LayoutParams(Math.round(44 * dp0), Math.round(16 * dp0));
        graphLp.leftMargin = Math.round(7 * dp0);
        fpsTop.addView(perfGraph, graphLp);
        fpsPanel.addView(fpsTop, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        perfBar = new PerfGraph(this, true);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.round(7 * dp0));
        barLp.topMargin = Math.round(2 * dp0);
        barLp.bottomMargin = Math.round(2 * dp0);
        perfBar.setVisibility(View.GONE);   // overlay datar: tanpa bar bawah
        fpsPanel.addView(perfBar, barLp);
        fpsRest = overlayText(Gravity.START, 1f);
        fpsRest.setBackground(null);
        fpsRest.setPadding(0, 0, 0, 0);
        fpsRest.setTypeface(Ui.face(600));
        fpsRest.setTextSize(11);
        fpsRest.setTextSize(9);
        fpsRest.setShadowLayer(3, 0, 1, 0xCC000000);
        fpsPanel.addView(fpsRest, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams fpsLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        fpsLp.topMargin = Prefs.of(this).getInt("overlay_y", Math.round(10 * dp0));
        fpsLp.leftMargin = Prefs.of(this).getInt("overlay_x", Math.round(8 * dp0));
        fpsPanel.setMinimumWidth(0);
        root.addView(fpsPanel, root.indexOfChild(controls), fpsLp);   // panel overlay di bawah kontrol, tombol tidak ketutup
        stats = new Overlay(this);
        panel = new SidePanel(this, box -> controls.controlRows(this, box));
        root.addView(panel, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        controls.openSettings = panel::open;
        // The layout editor needs the whole screen: the panel closes, and Paused (over the controls: its first tap would continue the game) hides while it is open;
        // the game stays paused
        controls.onEditStart = () -> { panel.close(); pausedView.setVisibility(View.GONE); };
        controls.onEditEnd = () -> { if (paused) pausedView.setVisibility(View.VISIBLE); };
        // The panel's handle: a small translucent arrow at the right edge, a quarter of the way down (above the shoulder and face buttons of the automatic layout on both of
        // the PNM-N49's screens; half way down it covered A on the outer screen and ZR on the inner one), over the controls so it keeps its own touches wherever they are dragged
        TextView handle = new TextView(this);
        handle.setText("\u2039");
        handle.setTextColor(Color.WHITE);
        handle.setTextSize(22);
        handle.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        float dp = getResources().getDisplayMetrics().density;
        bg.setColor(0x99000000);
        bg.setCornerRadii(new float[] {12 * dp, 12 * dp, 0, 0, 0, 0, 12 * dp, 12 * dp});
        handle.setBackground(bg);
        // Faint while idle (0.4: it sits over the game picture), fully opaque while a finger is on it so the tap is seen
        handle.setAlpha(0.4f);
        handle.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) v.setAlpha(1f);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.setAlpha(0.4f);
            return false;   // the click listener still opens the panel
        });
        handle.setContentDescription("Open the in-game panel");
        handle.setOnClickListener(v -> panel.open());
        root.addView(handle, root.indexOfChild(panel), new FrameLayout.LayoutParams(Math.round(22 * dp), Math.round(56 * dp), Gravity.END | Gravity.TOP));
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> handle.setTranslationY((b - t) * 0.25f - 28 * dp));
        // Paused (pause(): the in-game panel's Pause, or the screen coming back with pause-on-return on): the game is suspended until a tap, or A / Start on a gamepad.
        // Under the panel and its handle, so Stop stays reachable
        pausedView = new TextView(this);
        pausedView.setText("Paused\n\nTap to continue  (A or Start on a gamepad)");
        pausedView.setTextColor(Color.WHITE);
        pausedView.setTextSize(22);
        pausedView.setGravity(Gravity.CENTER);
        pausedView.setBackgroundColor(0x99000000);
        pausedView.setVisibility(View.GONE);
        pausedView.setOnClickListener(v -> unpause());
        root.addView(pausedView, root.indexOfChild(handle), new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        // The host starts once per process. A screen created again while it runs (Android recreated the activity: "Don't keep activities", a font or language
        // change while in the background) takes its window over; a screen restored into a new process (Android ended the old one while it was in the background)
        // has no game to show: the game was stopped, and the user starts it again
        if (hostRunning) attach();
        else if (saved == null) start();
        else fail("The game was stopped while it was in the background (Android ended its process). Unsaved progress is lost; start it again from the launcher.");
    }

    /** The overlay's text (build tag, stats, log lines): all one small size, 8 sp (at 11-12 sp they covered the touch buttons games put in the corners), white with a
     *  shadow on a faint dark pill with tight padding, so it reads over any scene; touches pass through to the controls */
    static final int OVERLAY_SP = 9;
    private TextView overlayText(int gravity, float alpha) {
        TextView t = new TextView(this);
        float dp = getResources().getDisplayMetrics().density;
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(2, 0, 0, Color.BLACK);
        t.setTextSize(OVERLAY_SP);
        t.setGravity(gravity);
        t.setAlpha(alpha);
        t.setPadding(Math.round(8 * dp), Math.round(4 * dp), Math.round(8 * dp), Math.round(4 * dp));
        t.setLineSpacing(0, 1.05f);
        t.setBackground(new ChamferDrawable(0xE00C0C10, 0xFFFF1F3D, 18 * dp, Math.max(1, Math.round(dp))));
        t.setClickable(false);
        t.setFocusable(false);
        return t;
    }


    /** The panel's small chart: the gold frame-time line right of the FPS number (the last 60 readings, 0-33 ms), or the thin yellow bar under it (fps against the target) */
    private static final class PerfGraph extends View {
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG), track = new Paint(Paint.ANTI_ALIAS_FLAG),
                line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float[] hist = new float[0];
        private float fpsNow = -1;
        private int target = 60;
        private final boolean barOnly;
        PerfGraph(Context c, boolean barOnly) {
            super(c);
            this.barOnly = barOnly;
            bar.setColor(0xFFFF1F3D);
            track.setColor(0x33FFFFFF);
            line.setColor(0xFFFF1F3D);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.5f * c.getResources().getDisplayMetrics().density);
            line.setStrokeJoin(Paint.Join.ROUND);
            fill.setColor(0x33FF1F3D);
        }
        void update(float[] h, float f, int t) { hist = h; fpsNow = f; target = t > 0 ? t : 60; invalidate(); }
        @Override protected void onDraw(Canvas cv) {
            float dp = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
            if (barOnly) {
                float barH = Math.max(2f, 3 * dp), r = barH / 2, y = (h - barH) / 2;
                cv.drawRoundRect(0, y, w, y + barH, r, r, track);
                float frac = fpsNow < 0 ? 0 : Math.max(0, Math.min(1, fpsNow / target));
                if (frac > 0) cv.drawRoundRect(0, y, Math.max(barH, w * frac), y + barH, r, r, bar);
                return;
            }
            float top = 2 * dp, bottom = h - 2 * dp;
            if (hist.length < 2 || bottom <= top) return;
            Path p = new Path();
            for (int i = 0; i < hist.length; i++) {
                float x = w * i / (hist.length - 1);
                float y = bottom - Math.max(0, Math.min(1, hist[i] / 33.3f)) * (bottom - top);
                if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            Path under = new Path(p);
            under.lineTo(w, bottom);
            under.lineTo(0, bottom);
            under.close();
            cv.drawPath(under, fill);
            cv.drawPath(p, line);
        }
    }

    private boolean overlayOn() { return overlayEnv != null ? overlayEnv : Prefs.overlay(this); }

    /** The overlay, twice a second: top right the frame rate and the other items that are on (Overlay); nothing is read while it is off */
    private void fpsTick() {
        if (stopped || paused) { ui.postDelayed(this::fpsTick, 2000); return; }   // nothing to show: no readings (thermal, battery, the host's counters) while suspended
        boolean on = overlayOn();
        CharSequence t = on ? stats.tick() : null;
        fpsPanel.setVisibility(t != null ? View.VISIBLE : View.GONE);
        if (t != null) {
            // The first line (dot + FPS) stays on top; the bar and graph go under it, the other rows below them
            int nl = t.toString().indexOf('\n');
            boolean graph = stats.graphOn();
            if (graph && nl >= 0) {
                fps.setText(t.subSequence(0, nl));
                fpsRest.setText(t.subSequence(nl + 1, t.length()).toString().replace("\n", "  "));
                fpsRest.setVisibility(View.VISIBLE);
            } else {
                fps.setText(t);
                fpsRest.setVisibility(View.GONE);
            }
            perfGraph.setVisibility(graph ? View.VISIBLE : View.GONE);
            perfBar.setVisibility(graph ? View.VISIBLE : View.GONE);
            if (graph) {
                perfGraph.update(stats.frameHistory(), stats.lastFps(), fpsTarget);
                perfBar.update(stats.frameHistory(), stats.lastFps(), fpsTarget);
            }
        }
        ui.postDelayed(this::fpsTick, 500);
    }

    private String saveHow = "new", saveNote;

    /**
     * The game's save folder: the one picked in Folders, else the app's own saves/&lt;id&gt; (AppStorage.save; the device save beside it). An older version's save in
     * the old default folder beside the game (&lt;Switch2 root&gt;/saves/&lt;id&gt; for the play app, saves-test/&lt;id&gt; for the test app: Prefs.oldSaveDefault) is
     * copied in once, when the app's save is empty (defaultSave, SaveMigrate). An empty folder is then filled from the private save of the first versions
     * (&lt;app files&gt;/save/&lt;id&gt;, "migrated"), else from &lt;Switch2 root&gt;/save-seed/&lt;id&gt; (seeded). Falls back to that private folder.
     */
    private File saveDir(File files, File game, String id) throws IOException {
        File priv = new File(files, "save/" + id);
        String chosen = Prefs.folder(this, "save_" + id);   // the user's pick (Folders…): used as it is, never migrated into or seeded (the launcher asked about copying)
        File dir = testSave != null ? new File(testSave) : chosen != null ? new File(chosen) : defaultSave(game, id);
        // The save's lock first (kept while the game runs), then a restore (Restore saves…) or swap stopped part way is finished (SaveStore's journal, the host's
        // rules); one that cannot be finished stops the start: never a half save
        holdLock(dir);
        try {
            if (SaveStore.recoverLocked(dir)) saveNote = "a save restore or swap that was stopped was finished first";
        } catch (IOException e) {
            throw new IOException("The save folder has an unfinished restore that cannot be finished: " + e.getMessage());
        }
        if (testSave != null) {   // a test run's own save folder (env.txt, test app only): used as it is
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create the test save folder " + dir);
            saveHow = "DM_SAVE from env-" + id + ".txt (test app)";
            return dir;
        }
        try {
            File root = game.getAbsoluteFile().getParentFile();
            for (String x : new String[] {".old", ".pend1", ".pend2"})   // a commit was interrupted: the host finishes it at mount (plat_swap_recover), before anything is migrated or seeded
                if (new File(dir.getPath() + x).exists()) { saveHow = "recovering"; return dir; }
            if (!dir.isDirectory() && !dir.mkdirs() || !dir.canWrite()) throw new IOException("cannot create " + dir);
            if (chosen != null) { saveHow = isEmpty(dir) ? "chosen, new" : "chosen"; return dir; }
            if (!isEmpty(dir)) { saveHow = "existing"; return dir; }
            if (!isEmpty(priv)) { copyTree(priv, dir); saveHow = "migrated"; return dir; }
            File seed = new File(root, "save-seed/" + id);
            if (!isEmpty(seed)) { copyTree(seed, dir); saveHow = "seeded"; return dir; }
            return dir;
        } catch (IOException | RuntimeException e) {
            saveNote = "save folder " + dir + " unusable (" + e.getMessage() + "), using the app's private folder";
            saveHow = isEmpty(priv) ? "new" : "existing";
            return mkdirs(priv);
        }
    }

    /**
     * The default save: the app's saves/&lt;id&gt;, after the one-time copy of the old default's save into it (SaveMigrate: checked file by file, under both saves'
     * locks, never over a save the app has, the old folder only read). When the copy fails, this start plays the old folder, as before, and says so; the next start
     * tries again. Once copied (Prefs.migratedFrom), the app's save is the game's for good
     */
    private File defaultSave(File game, String id) {
        File app = AppStorage.save(this, id), old = Prefs.oldSaveDefault(game, id);
        if (Prefs.migratedFrom(this, id) != null) return app;
        SaveMigrate.Result r = SaveMigrate.migrate(old, app);
        switch (r.state) {
            case COPIED:
                Prefs.migratedFrom(this, id, old.getPath());
                saveNote = "copied once from " + old + " (" + r.copied.files + " files, " + SaveStore.size(r.copied.bytes) + ", checked); that folder is kept as it was";
                Toast.makeText(this, "Your save was copied into the app's storage (" + app + "). The old folder " + old + " is kept as it was.", Toast.LENGTH_LONG).show();
                return app;
            case FAILED:
                saveNote = "not copied into the app's storage (" + r.message + "): this start plays the save in " + old + "; the next start tries again";
                Toast.makeText(this, "Your save could not be copied into the app's storage (" + r.message + "). This start plays it where it is, " + old + ".", Toast.LENGTH_LONG).show();
                return old;
            default:   // the app has a save already, or there is none to copy
                return app;
        }
    }

    private static boolean isEmpty(File d) { String[] l = d.list(); return l == null || l.length == 0; }

    private static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("cannot create " + to);
            File[] l = from.listFiles();
            if (l != null) for (File f : l) copyTree(f, new File(to, f.getName()));
        } else Files.copy(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    // ---- The readiness check before the host starts (Readiness.java, android/README.md "Readiness check"): the Vulkan facts of the driver this game starts with, against the
    // host's needs and the game's readiness.tsv. Required items missing: a dialog names them with the GPU and driver, and the player goes back or tries anyway; degraded
    // ones: a notice the player can turn off for this phone and driver. Its one line goes into the game's log after the start ([readiness] ...) ----
    private boolean readinessDone, triedAnyway;
    private AlertDialog readinessDlg;
    private String readinessLine;
    private static final long READINESS_WAIT_MS = 8000;

    /** true: the start waits for the check (it calls start() again when the player may go on) */
    private boolean readinessHold(String id) {
        if (readinessDone) return false;
        File files = getExternalFilesDir(null);
        List<String> drv = new ArrayList<>();   // the driver as start() will set it: the launcher's pick, then the user's lines (which win)
        GpuDriver.env(this, id, drv);
        drv.addAll(quietEnv(new File(files, "env.txt")));
        drv.addAll(envLines(Prefs.gameEnv(this, id)));
        drv.addAll(quietEnv(new File(files, "env-" + id + ".txt")));
        String[] denv = Readiness.driverEnv(drv);
        overlay.setText(getIntent().getStringExtra("name") + ": checking this phone's GPU…");
        final boolean[] answered = {false};
        Runnable decide = () -> {   // on the UI thread, once: with the facts, or without them after READINESS_WAIT_MS
            if (answered[0] || isFinishing()) return;
            answered[0] = true;
            readinessDecide(id, probeFacts);
        };
        new Thread(() -> { probeFacts = Native.readiness(denv); probeDone = true; ui.post(decide); }, "nxreadiness").start();
        ui.postDelayed(() -> { if (!probeDone) probeFacts = "unchecked=the GPU check did not answer in " + READINESS_WAIT_MS / 1000 + " s"; decide.run(); }, READINESS_WAIT_MS);
        return true;
    }
    private volatile String probeFacts;
    private volatile boolean probeDone;

    private List<String> quietEnv(File f) {
        try { return f.isFile() ? envLines(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)) : new ArrayList<>(); }
        catch (IOException | SecurityException e) { return new ArrayList<>(); }
    }

    private void readinessDecide(String id, String vulkan) {
        Profile p = Profile.of(id);
        Map<String, String> f = Readiness.merge(vulkan, ReadinessActivity.ramGib(this), Build.VERSION.SDK_INT);
        List<Readiness.Check> l = new ArrayList<>();
        Readiness.Check st = Readiness.status(p != null ? p.status : null);
        if (st != null) l.add(st);
        l.addAll(Readiness.evaluate(f, Readiness.parseReqs(p != null ? p.reqs : null)));
        rFacts = f;
        rChecks = l;
        readinessLine = Readiness.summary(id, f, l);
        String report = Readiness.report(ReadinessActivity.header(this, (p != null ? p.name + " " : "") + id + " (start-up check)"), f, l);
        try { Files.write(new File(getExternalFilesDir(null), "readiness-" + id + ".txt").toPath(), report.getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { /* the screen's report leaves it out */ }
        readinessDone = true;
        List<Readiness.Check> fails = Readiness.of(l, Readiness.Status.FAIL), warns = Readiness.of(l, Readiness.Status.WARNING);
        String gpu = "GPU: " + Readiness.gpu(f) + "\nMemory: " + f.get("ram_gib") + " GiB as Android reports it.";
        // The notice is short (what is missing, by name); Details has each item's sentence, the GPU and Copy report
        if (!fails.isEmpty()) {
            // ui17 readiness ahb: placed hilang tapi AHB ada = fallback AHB pool jalan
            // (vka_mem.c ahb_place), layar tetap digambar; bukan black screen lagi.
            boolean placed = false, placedOnly = true;
            for (Readiness.Check c : fails) {
                boolean placedFact = "ext.VK_KHR_map_memory2".equals(c.fact) || "ext.VK_EXT_map_memory_placed".equals(c.fact) || "feature.memoryMapPlaced".equals(c.fact);
                placed |= placedFact; placedOnly &= placedFact;
            }
            boolean ahb = "1".equals(f.get("ext.VK_ANDROID_external_memory_android_hardware_buffer"));
            GpuDriver.Info drv = GpuDriver.selected(this, id);
            if (placed && placedOnly && ahb) {
                String m = "This GPU driver (" + (drv == null ? "System" : drv.label()) + ") has no placed memory maps, "
                        + "so the AHB fallback is used instead. The game draws normally, but may run slower or still crash. "
                        + "A custom GPU driver with placed memory maps (Settings \u203a GPU driver) is still the best option.";
                readinessDialog("Ready, with limits", m, details(fails, warns, gpu), report, "Continue", false);
            } else {
                StringBuilder m = new StringBuilder("Missing: ");
                for (Readiness.Check c : fails) m.append(c.title).append(", ");
                m.setLength(m.length() - 2);
                if (placed && ahb) m.append(".\n\nPlaced memory maps are missing, so the AHB fallback is used for guest memory; the items above are still missing.");
                else if (placed) m.append(".\n\nWith this GPU driver (").append(drv == null ? "System" : drv.label())
                        .append(") there is no placed memory and no AHB fallback: the screen may stay black. ")
                        .append("Pick a custom driver in Settings \u203a GPU driver, or in this game's Game settings.");
                else m.append(".\n\nThe game may stop or draw wrongly. A custom GPU driver (Settings \u203a GPU driver) may help.");
                readinessDialog("Not ready for this game", m.toString(), details(fails, warns, gpu), report, "Try anyway", true);
            }
        } else if (!warns.isEmpty() && !Prefs.of(this).getString(Prefs.gameKey("readiness_seen", id), "").equals(warnKey(f, warns))) {
            StringBuilder m = new StringBuilder("Runs with less: ");
            for (Readiness.Check c : warns) m.append(c.title).append(", ");
            m.setLength(m.length() - 2);
            m.append('.');
            readinessDialog("Ready, with limits", m.toString(), details(fails, warns, gpu), report, "Continue", false);
        } else start();
    }

    /** The Details of the start-up notice: each failure and warning with its sentence, then the GPU and memory */
    private static String details(List<Readiness.Check> fails, List<Readiness.Check> warns, String gpu) {
        StringBuilder m = new StringBuilder();
        for (Readiness.Check c : fails) m.append("✕ ").append(c.title).append(": ").append(c.message).append("\n\n");
        for (Readiness.Check c : warns) m.append("! ").append(c.title).append(": ").append(c.message).append("\n\n");
        return m.append(gpu).toString();
    }

    /** What the notice was about (the warnings, the GPU and driver): "Don't show again" holds until one of them changes */
    private static String warnKey(Map<String, String> f, List<Readiness.Check> warns) {
        StringBuilder s = new StringBuilder(Readiness.gpu(f));
        for (Readiness.Check c : warns) s.append('|').append(c.title);
        return Integer.toHexString(s.toString().hashCode());
    }

    /**
     * The start-up notice. Required items missing: Try anyway, Back, Details. Only degraded items: Continue (one tap), with "Don't show this again" (until the GPU,
     * the driver or the warnings change), Back and Details; Settings › Readiness check shows the details again at any time.
     */
    private void readinessDialog(String title, String msg, String details, String report, String go, boolean required) {
        String id = titleId();
        android.widget.CheckBox again = required ? null : new android.widget.CheckBox(this);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(title).setCancelable(false).setNeutralButton("Details", null);
        if (again == null) {
            int p = Math.round(20 * getResources().getDisplayMetrics().density);
            android.widget.LinearLayout box = new android.widget.LinearLayout(this);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            box.setPadding(p, p / 2, p, 0);
            TextView t = new TextView(this);
            t.setText(msg);
            t.setTextColor(Ui.INK);   // dialog readiness gaming
            t.setTypeface(Ui.face(500));
            t.setTextSize(15);
            box.addView(t);
            android.widget.Button drv = new android.widget.Button(this);
            drv.setText("Pilih driver custom");   // tombol driver custom gaming
            drv.setTextColor(0xFFFFFFFF);
            drv.setTypeface(Ui.faceDisplay(700));
            drv.setBackground(ChamferDrawable.gradient(new int[] {Ui.MAROON_DEEP, Ui.GOLD}, 0, 12 * getResources().getDisplayMetrics().density, 0));
            drv.setOnClickListener(v -> GpuDriver.dialog(this, 9911));
            box.addView(drv);
            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            sv.addView(box);
            b.setView(sv);
        }
        else {
            int p = Math.round(20 * getResources().getDisplayMetrics().density);
            android.widget.LinearLayout box = new android.widget.LinearLayout(this);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            box.setPadding(p, p / 2, p, 0);
            TextView t = new TextView(this);
            t.setText(msg + "\n\nDetails are also in Settings › Readiness check.");
            t.setTextSize(15);
            box.addView(t);
            again.setText("Don't show this again");
            box.addView(again);
            android.widget.ScrollView sv = new android.widget.ScrollView(this);   // a short screen with several warnings still reaches the box
            sv.addView(box);
            b.setView(sv);
        }
        b.setPositiveButton(go, (d, w) -> {
            if (again != null && again.isChecked())
                Prefs.of(this).edit().putString(Prefs.gameKey("readiness_seen", id), warnKey(rFacts, Readiness.of(rChecks, Readiness.Status.WARNING))).apply();
            triedAnyway = required;
            start();
        });
        b.setNegativeButton("Back", (d, w) -> end());
        AlertDialog d = b.create();
        readinessDlg = d;   // ui17: ditutup sesudah pick driver
        // Details opens over the notice and keeps it open; Copy report there keeps Details open
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            AlertDialog dd = new AlertDialog.Builder(this).setTitle("Readiness check").setMessage(details).setPositiveButton("Close", null).setNeutralButton("Copy report", null).create();
            dd.setOnShowListener(y -> dd.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(u -> ReadinessActivity.copy(this, report)));
            dd.show();
        }));
        d.show();
    }
    // ui17 pick driver: hasil "Pilih driver custom" (9911) dulu dibuang (tidak ada
    // onActivityResult di GameActivity), jadi driver tidak pernah kepakai. Sekarang:
    // terima pick, tutup dialog readiness, cek ulang dengan driver baru, start lagi.
    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 9911) return;
        if (data == null || data.getData() == null) return;   // batal pick: dialog tetap
        GpuDriver.picked(this, data.getData());
        if (readinessDlg != null) { readinessDlg.dismiss(); readinessDlg = null; }
        readinessDone = false; probeDone = false; triedAnyway = false;
        start();
    }

    private void noteOwnRate() {
        try {
            String[] f = Native.fpsCapStatus().split(" ");
            if (Integer.parseInt(f[0]) >= 0 && Integer.parseInt(f[2]) > 0) Prefs.ownRate(this, titleId(), Integer.parseInt(f[1]) == 0);   // presenting: main is loaded
        } catch (RuntimeException e) { /* no answer: left as it was */ }
    }

    private Map<String, String> rFacts;
    private List<Readiness.Check> rChecks;

    private void start() {
        String id = getIntent().getStringExtra("title_id"), name = getIntent().getStringExtra("name");
        File game = new File(getIntent().getStringExtra("game")), packDir = new File(getIntent().getStringExtra("pack"));
        File files = getExternalFilesDir(null);
        try {
            Pack pack = Pack.read(packDir);
            String romfs = pack.romfsPath(game);   // a folder's RomFS folder, or <file>.nup:<selector>/romfs (NUP.md)
            if (romfs == null) throw new IOException(Nup.isNup(game) ? game.getName() + " has no " + pack.romfsSelector() + " with a RomFS" : "no RomFS in " + game);
            if (readinessHold(id)) return;   // after the pack's own checks (a missing pack says so first), before the save is locked or anything is written
            // The user's lines, read first: the paths the launcher sets cannot be changed by them (guard), but the test app's env-<id>.txt may name a test save folder (one game's file only: a global DM_SAVE would point every game at one save)
            List<String> user = new ArrayList<>(guard(userEnv(new File(files, "env.txt")), "env.txt", false));   // diagnostic switches (every game: never DM_SAVE) (DM_SVC=1, DM_FS=1, ...), as the iPhone's Documents/env.txt
            user.addAll(guard(envLines(Prefs.gameEnv(this, id)), "the game's settings", false));   // the game's own lines (its Game settings): after env.txt, so they win for this game
            user.addAll(guard(userEnv(new File(files, "env-" + id + ".txt")), "env-" + id + ".txt", testApp()));   // and env-<title ID>.txt (adb), the same for one game
            File save = saveDir(files, game, id), temp = mkdirs(new File(files, "temp/" + id)), root = mkdirs(new File(files, "root"));
            File aoc = aocLinks(mkdirs(new File(files, "aoc/" + id)), game, pack);
            log = new File(LogProvider.dir(this), id + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".log");
            pruneLogs(id);
            List<String> env = new ArrayList<>(List.of(
                    "DM_ROMFS=" + romfs, "DM_SAVE=" + save, "DM_TEMP=" + temp, "DM_ROOT=" + root, "DM_AOC_DIR=" + aoc,
                    "HOME=" + files, "TMPDIR=" + getCacheDir(), "DM_BUILD_COMMIT=" + BuildConfig.NX_COMMIT,
                    "DM_CTL=" + new File(files, "ctl.txt")));   // live control lines (android/TESTING.md "Live control", android/tools/nxctl.sh); DM_CTL= in env.txt turns it off
            env.add(0, "NX_BUILD_TAG=" + Prefs.buildTag(this) + " \u00b7 signer " + Prefs.signerId(this));   // nxlaunch.c writes it as the log's first line; the signer says which key signed the APK (Signer)
            // Game resolution: the game's own setting, else the main screen's: the window size the host gives the game (window_fn), or the graphics scale and operation
            // mode that give that size (graphics_scale rows), as its profile says (Profile.resolutionEnv); nothing for a game with neither
            Profile prof = Profile.of(id);
            /* GRAFIK13 docked/handheld + cheat */
            String op13 = Prefs.gameOpMode(this, id);
            String win13 = "docked".equals(op13) ? Prefs.windowDocked(this) : "handheld".equals(op13) ? Prefs.windowHandheld(this) : Prefs.gameWindow(this, id);
            /* OPMODE16 docked/handheld fungsi, bukan tampilan: pilihan eksplisit
               jadi satu-satunya DM_OPMODE yang sampai host. resolutionEnv game
               scale juga menulis DM_OPMODE dari pilihan window, dan env.txt user
               ditambah sesudah ini; keduanya dibuang di bawah. */
            String opEnv16 = "auto".equals(op13) ? null : "DM_OPMODE=" + ("handheld".equals(op13) ? 0 : 1);
            String winEnv16 = null;
            if (prof != null) for (String kv : prof.resolutionEnv(win13)) {
                if (kv.startsWith("DM_OPMODE=")) { if (opEnv16 == null) env.add(kv); }
                else { env.add(kv); if (kv.startsWith("DM_WINDOW_SIZE=")) winEnv16 = kv; }
            }
            if (opEnv16 != null) env.add(opEnv16);
            if (Prefs.cheatOn(this, id) && !Prefs.cheatText(this, id).isEmpty()) {
                try {
                    File cf = new File(mkdirs(new File(files, "cheats")), id + ".txt");
                    java.nio.file.Files.write(cf.toPath(), Prefs.cheatText(this, id).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    env.add("DM_CHEATS=" + cf);
                } catch (IOException e) { Native.note("[RED] cheat tidak tertulis: " + e.getMessage()); }
            }
            Lsfg.env(this, env);   // frame generation: the user's Lossless.dll and the settings
            Fsr.env(this, env);

            Preset.env(this, env);   // DM_PRESET + DM_GPU_REPORT (preset terpilih, path laporan GPU host)   // FSR 1 upscaling (the in-game panel)
            int cap = Prefs.fpsCap(this, id);   // the game's own frame rate cap (its in-game panel, its Game settings), else the main screen's (unset: the profile's fps_target)
            if (cap > 0) fpsTarget = cap;
            if (cap >= 0) env.add("DM_FPS_TARGET=" + cap);
            String gpuNote = GpuDriver.env(this, id, env);   // the game's GPU driver, else the main screen's (DM_VK_DRIVER)
            String ts = Prefs.gpuTs(this, id);   // Game settings › GPU timing; unset: the profile's gpu_timestamps (a DM_NVN_GPU_TS line of env.txt or the game's own lines comes later and wins)
            if (ts != null) env.add("DM_NVN_GPU_TS=" + ts);
            env.addAll(user);
            /* OPMODE16 final sesudah env user: pilihan Mode konsol menang,
               tepat satu entri DM_OPMODE + DM_WINDOW_SIZE di env host. */
            if (opEnv16 != null) { env.removeIf(kv -> kv.startsWith("DM_OPMODE=")); env.add(opEnv16); }
            if (opEnv16 != null && winEnv16 != null) { env.removeIf(kv -> kv.startsWith("DM_WINDOW_SIZE=")); env.add(winEnv16); }
            /* LEMON21 resolution scale final ke host + statistik main */
            String scale21 = Prefs.gameResScale(this, id);
            if (!"1".equals(scale21)) { env.removeIf(kv -> kv.startsWith("DM_GRAPHICS_SCALE=")); env.add("DM_GRAPHICS_SCALE=" + scale21); }
            Native.note("[nxlaunch] resolution scale: " + scale21 + "x, mode grafik " + Prefs.gfxMode(this));
            Prefs.sessionStart(this, id);
            String modOverlay = ModRuntime.romfsOverlayEnv(game); if (modOverlay != null) env.add(modOverlay);
            for (String kv : env) if (kv.startsWith("DM_OVERLAY=")) overlayEnv = !kv.substring(11).trim().equals("0");
            String[] args = {"nxhost", packDir.getPath()};
            int r = Native.start(args, env.toArray(new String[0]), log.getPath(), files.getPath());
            if (r != 0) throw new IOException("the host did not start (" + r + (r == -1 ? ": a start was already tried in this process" : "") + ")");
            // Whether this game picks its own frame rate (the host's cap status: no rate it can hold), remembered for its Game settings, which then offer no cap.
            // Read once the game has run a while (the host finds the game's limiter after it starts); the in-game panel updates it too
            ui.postDelayed(this::noteOwnRate, 30000);
            hostRunning = true;
            /* SETAUDIT16 bukti settingan fungsi: env yang benar-benar dikirim ke host */
            StringBuilder sa16=new StringBuilder("[nxlaunch] settings to host:");
            for(String kv:env){ if(kv.startsWith("DM_")&&!kv.startsWith("DM_ROMFS=")&&!kv.startsWith("DM_SAVE=")&&!kv.startsWith("DM_TEMP=")&&!kv.startsWith("DM_ROOT=")&&!kv.startsWith("DM_AOC")&&!kv.startsWith("DM_CTL=")&&!kv.startsWith("DM_BUILD")) sa16.append(" ").append(kv); }
            Native.note(sa16.toString());

            Native.note("[nxlaunch] console mode: " + op13 + (opEnv16 != null ? " (" + opEnv16 + ", window " + win13 + ")" : " (profil game, tanpa DM_OPMODE)")); /* OPMODE16 bukti di log */
            if (readinessLine != null) Native.note(readinessLine + (triedAnyway ? "; the player chose Try anyway" : ""));   // the readiness check (readinessHold)
            Native.note("[nxlaunch] game: " + game + (Nup.isNup(game) ? " (.nup)" : " (folder)") + ", DM_ROMFS " + romfs + ", pack " + packDir);
            Native.note("[nxlaunch] save: " + save + " (" + saveHow + ")" + (saveNote != null ? "; " + saveNote : ""));
            Native.note("nxnative " + BuildConfig.VERSION_NAME + " (" + BuildConfig.NX_COMMIT + "), host libnxhost_" + id + ".so; " + name + " " + id + " version " + pack.version);
            Native.note("device " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + "), " + Build.SUPPORTED_ABIS[0]
                    + "; game " + game + "; pack " + packDir);
            if (envProblem != null) Native.note("[RED] env.txt: " + envProblem);
            if (!refused.isEmpty()) {
                String msg = "not taken: " + String.join(", ", refused) + ": the launcher sets the game's paths (DM_SAVE, DM_ROMFS, DM_TEMP, DM_ROOT, DM_AOC_DIR, HOME)"
                        + (testApp() ? "; DM_SAVE is taken from env-<title ID>.txt only" : "");
                Native.note("[RED] env: " + msg);
                android.widget.Toast.makeText(this, "Environment lines " + msg, android.widget.Toast.LENGTH_LONG).show();
            }
            if (testSave != null) Native.note("[nxlaunch] test app: DM_SAVE from env-" + id + ".txt: " + testSave);
            Native.note("frame generation: " + (Lsfg.on(this) ? "on" : "off") + "; " + Lsfg.note);
            Native.note(gpuNote + " (picked in the launcher; a DM_VK_DRIVER line in env.txt wins, the host's [vk] driver line says which ran)");
            input = Native.hasInput();
            started = true;
            hostSetup();
            overlay.setText(name + ": starting. Log: " + log);
            ui.postDelayed(this::tail, 500);
            ui.postDelayed(this::fpsTick, 500);
        } catch (IOException | RuntimeException e) {
            fail(String.valueOf(e.getMessage()));
        }
    }

    /** Native.start returned 0 in this process: the game runs (until the process ends), and a new screen attaches to it instead of starting it */
    private static boolean hostRunning;

    /**
     * This screen takes over the running game's window (the activity was created again while the game runs). Nothing of start() runs: the save is locked and in use
     * by the host (its recovery must not run beside the host's commits), the DLC links and the log are the first screen's
     */
    private void attach() {
        Native.note("the game's screen opened again; the running game carries on");
        log = null;   // the run's log is the first screen's; this one shows no log
        overlay.setVisibility(View.GONE);
        input = Native.hasInput();
        started = true;
        hostSetup();
        // The host is still stopped (the screen that went sent onStop; nothing runs before onStart). It stays paused when it was (the in-game panel's Pause, or a return
        // not yet continued), and is paused when pause-on-return is on, as a return from the background is: the overlay shows whenever the host is paused, a tap continues
        int hostPaused = Native.paused();
        if (hostPaused < 0) Native.lifecycle(5);   // a host without nxhost_paused: its pause is not known, so it is continued and paused again by the setting alone
        // Pause-on-return only after a real trip to the background: a screen recreated while it showed (a wallpaper colour or theme change) does not pause the game
        if (hostPaused == 1 || hostInBackground && Prefs.pauseOnReturn(this, titleId())) { paused = true; Native.lifecycle(4); pausedView.setVisibility(View.VISIBLE); }
        ui.postDelayed(this::fpsTick, 500);
    }

    /** The game's screen was stopped (the game in the background) and not started again; a stop for a configuration change is no trip to the background */
    private static boolean hostInBackground;

    /**
     * A start that cannot go on: the reason, then the activity and its process end, as Stop does. A failed start must not leave an idle :game process: it would hold
     * this game's host (the next Play of another game would land in it, Native.load) and the save's lock
     */
    private void fail(String why) {
        new AlertDialog.Builder(this).setTitle("Cannot start " + getIntent().getStringExtra("name")).setMessage(why)
                .setPositiveButton("OK", (d, w) -> end()).setCancelable(false).show();
    }

    private void end() {
        backToFrontend();
        finish();
        // On its own handler: onDestroy clears ui's callbacks
        new Handler(Looper.getMainLooper()).postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 300);
    }

    /** A game a frontend started (FrontendLaunch): the app's task goes behind the frontend, so its stop shows the frontend, not Home */
    void backToFrontend() { if (getIntent().getBooleanExtra("frontend", false)) moveTaskToBack(true); }

    /**
     * The screen goes (Stop, or Android recreating the activity while the game runs, which then attaches a new one): what hostSetup registered is let go, and the
     * overlay and log loops stop, so a screen created again does not double them (two deviceAdded per pad, two route resets per change) or keep this one alive.
     * The game itself is left as it is: onStop has suspended it
     */
    @Override public void onTrimMemory(int level) {

        super.onTrimMemory(level);

        // Sistem minta memori dibebaskan: host membuang cache non-esensial lewat live control (ctl "trim")
        try {

            File ext = getExternalFilesDir(null);

            if (ext != null) java.nio.file.Files.write(new File(ext, "ctl.txt").toPath(),
                    "trim\n".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

            Native.note("[nxlaunch] onTrimMemory " + level + ": trim sent to the host");

        } catch (Exception e) { /* trim gagal tidak boleh mengganggu game */ }

    }

    @Override protected void onDestroy() {
        try { Prefs.sessionEnd(this, titleId()); } catch (Exception e) {}
        ui.removeCallbacksAndMessages(null);
        if (inputManager != null) inputManager.unregisterInputDeviceListener(this);
        if (audio != null) {
            if (focus != null) audio.abandonAudioFocusRequest(focus);
            if (route != null) audio.unregisterAudioDeviceCallback(route);
        }
        super.onDestroy();
    }

    /** Play on another game while this one runs reaches this activity (singleTask, the same :game process): this game stays, and the user is told to stop it first */
    @Override protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        String want = i.getStringExtra("title_id"), have = getIntent().getStringExtra("title_id");
        if (want == null || want.equals(have)) return;
        new AlertDialog.Builder(this).setTitle(getIntent().getStringExtra("name") + " is running")
                .setMessage("Stop it first (the in-game panel › Stop the game), then start " + i.getStringExtra("name") + ". One game runs at a time.")
                .setPositiveButton("OK", null).show();
    }

    // ---- The save's lock (SaveStore.Lock on <save>.lock): taken before the save is recovered and kept while this process lives, so a backup or restore of this save
    // never runs beside the game (SaveUi asks SaveStore.inUse); the process ending releases it ----
    private static SaveStore.Lock saveLock;
    private static File saveLocked;

    private static synchronized void holdLock(File save) throws IOException {
        if (saveLock != null && SaveStore.same(saveLocked, save)) return;   // this process holds it already (the game's screen opened again)
        SaveStore.Lock l = SaveStore.tryLock(save);
        if (l == null) throw new IOException("The save " + save + " is in use: a backup or restore of it is working. Try again when it is done.");
        if (saveLock != null) saveLock.close();
        saveLock = l;
        saveLocked = save;
    }

    /** Environment keys only the launcher sets: a line of env.txt, env-<id>.txt or the game's own lines that names one is refused (DM_SAVE: see allowSave) */
    static final java.util.Set<String> PROTECTED = new java.util.HashSet<>(java.util.Arrays.asList("DM_SAVE", "DM_ROMFS", "DM_TEMP", "DM_ROOT", "DM_AOC_DIR", "HOME"));
    private final List<String> refused = new ArrayList<>();
    private String testSave;   // DM_SAVE from env-<id>.txt in the test app: a test run's own save folder (a copied seed), never the user's

    /** lines without the protected keys; each one refused is noted (refused). allowSave: DM_SAVE may stay (the test app's files, which only adb writes) */
    private List<String> guard(List<String> lines, String from, boolean allowSave) {
        List<String> out = new ArrayList<>();
        for (String kv : lines) {
            String k = kv.substring(0, kv.indexOf('=')).trim();
            if (k.equals("DM_SAVE") && allowSave) { testSave = kv.substring(kv.indexOf('=') + 1).trim(); continue; }   // taken as the save folder (locked, recovered) below
            if (PROTECTED.contains(k)) { refused.add(k + " (" + from + ")"); continue; }
            out.add(kv);
        }
        return out;
    }

    static boolean testApp() { return !BuildConfig.NX_PLAY; }

    private static File mkdirs(File d) throws IOException {
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("cannot create " + d);
        return d;
    }

    /** DM_AOC_DIR/<index> → each DLC's RomFS folder in the game folder, or DM_AOC_DIR/<index>.nup → the .nup (hle_fs.c aoc_dir; Pack.aocLinks), as symbolic links in app storage */
    private static File aocLinks(File dir, File game, Pack pack) {
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        for (Map.Entry<String, String> e : pack.aocLinks(game).entrySet()) {
            try { Os.symlink(e.getValue(), new File(dir, e.getKey()).getPath()); } catch (ErrnoException ignored) { /* the game then runs without that DLC */ }
        }
        return dir;
    }

    // A file `adb shell` writes here belongs to the shell user with mode 0660 and group ext_data_rw, which the app is not in: it exists but cannot be read
    // (TESTING.md, Diagnostic switches: chmod 666 after writing it). The run goes on without the switches and the log says why
    private String envProblem;
    private List<String> userEnv(File f) {
        if (!f.exists()) return new ArrayList<>();
        try {
            return envLines(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (IOException | SecurityException e) {
            envProblem = f + " exists but cannot be read (" + e + "): no switches from it this run; after writing it with adb, chmod 666 it";
            return new ArrayList<>();
        }
    }

    /** KEY=VALUE lines; blank lines and # comments skipped */
    static List<String> envLines(String text) {
        List<String> out = new ArrayList<>();
        for (String l : text.split("\n")) {
            l = l.trim();
            if (!l.isEmpty() && !l.startsWith("#") && l.indexOf('=') > 0) out.add(l);
        }
        return out;
    }

    /** The newest KEEP_LOGS logs of this game are kept (each game's logs are <title ID>-<time>.log: one game's runs never push another's out) */
    private void pruneLogs(String id) {
        File[] logs = LogProvider.dir(this).listFiles((d, n) -> n.startsWith(id + "-") && n.endsWith(".log"));
        if (logs == null || logs.length < KEEP_LOGS) return;
        Arrays.sort(logs, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i <= logs.length - KEEP_LOGS; i++) logs[i].delete();
    }

    /** The last lines of the log over the surface, once a second: until the game's first frame, then only with the setting on (TouchControls.showLog), or after a crash */
    private boolean drawing, failed;
    private void tail() {
        if (log == null) return;
        if (stopped || paused) { ui.postDelayed(this::tail, 2000); return; }   // the log does not move while the game is suspended
        try (RandomAccessFile r = new RandomAccessFile(log, "r")) {
            long n = r.length(), from = Math.max(0, n - 2048);
            byte[] b = new byte[(int) (n - from)];
            r.seek(from);
            r.readFully(b);
            String text = new String(b, StandardCharsets.UTF_8);
            if (text.contains("[nvn] frame ") || text.contains("[longframe]") || text.contains("window frame rate")) drawing = true;   // the host logs these once frames are presented
            if (text.contains("CRASH sig=") || text.contains("FATAL")) failed = true;
            overlay.setVisibility(!drawing || failed || TouchControls.showLog(this) ? View.VISIBLE : View.GONE);
            String[] lines = text.split("\n");
            StringBuilder s = new StringBuilder();
            for (int i = Math.max(from > 0 ? 1 : 0, lines.length - 8); i < lines.length; i++) s.append(lines[i]).append('\n');
            overlay.setText(s.toString().trim());
        } catch (IOException ignored) { /* next time */ }
        ui.postDelayed(this::tail, 1000);
    }

    // ---- The host's side of the Activity: input devices, audio focus and route, motion, lifecycle ----
    private void hostSetup() {
        inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        inputManager.registerInputDeviceListener(this, ui);
        for (int id : inputManager.getInputDeviceIds()) onInputDeviceAdded(id);
        Native.motionRotation((android.os.Build.VERSION.SDK_INT >= 30 ? getDisplay() : getWindowManager().getDefaultDisplay()).getRotation());
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN).build())
                .setOnAudioFocusChangeListener(f -> Native.audioInterrupt(f == AudioManager.AUDIOFOCUS_LOSS || f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                        || f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK), ui)
                .build();
        // Granted at once calls no listener: an interruption the screen that went saw (a call while in the background) is over for this one
        if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) Native.audioInterrupt(false);
        else Native.note("audio focus not granted at start");
        // The callback first reports the devices already there: only later changes reopen the streams
        route = new AudioDeviceCallback() {
            @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { if (routeReady) Native.audioRouteChanged(); }
            @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { if (routeReady) Native.audioRouteChanged(); }
        };
        audio.registerAudioDeviceCallback(route, ui);
        ui.post(() -> routeReady = true);
    }

    // ---- Paused: the game suspended while its screen shows (nxhost_lifecycle 4 / 5); on its return from the background with pause-on-return on (the game's setting, on by
    // default), and by the in-game panel's Pause. The host keeps it suspended (clock, graphics, guest threads, audio, focus Background) until unpause() ----
    private boolean paused, stopped;
    private TextView pausedView;

    private String titleId() { return String.valueOf(getIntent().getStringExtra("title_id")); }

    /** The in-game panel's Pause */
    void pause() {
        if (!started || paused) return;
        paused = true;
        Native.lifecycle(4);
        Native.motionStop();
        pausedView.setVisibility(View.VISIBLE);
    }

    private void unpause() {
        if (!paused) return;
        paused = false;
        pausedView.setVisibility(View.GONE);
        Native.lifecycle(5);
        if (resumedNow) Native.motionStart();
    }

    @Override protected void onStart() {
        super.onStart();
        if (!started) return;
        // back from the background: stays suspended (4 before 2, so the host never lets it run in between) until the tap
        if (stopped && !paused && Prefs.pauseOnReturn(this, titleId())) {
            paused = true; Native.lifecycle(4);
            if (!controls.editing()) pausedView.setVisibility(View.VISIBLE);   // the layout editor stays usable; its Done shows Paused (onEditEnd)
        }
        stopped = false;
        hostInBackground = false;
        Native.lifecycle(2);
    }
    @Override protected void onResume() {
        super.onResume(); applyFullscreen23(); /* FULL19 resume */
        if (!started) return;
        resumedNow = true;
        Native.lifecycle(3);
        Native.motionRotation((android.os.Build.VERSION.SDK_INT >= 30 ? getDisplay() : getWindowManager().getDefaultDisplay()).getRotation());
        if (!paused) Native.motionStart();   // paused: the sensors stay off (they would wake the host at their rate for a frozen game); unpause starts them
    }
    private boolean resumedNow;
    @Override protected void onPause() {
        resumedNow = false;
        if (started) { Native.motionStop(); Native.lifecycle(0); }
        super.onPause();
    }
    @Override protected void onStop() {
        if (started) { stopped = true; if (!isChangingConfigurations()) hostInBackground = true; Native.lifecycle(1); }
        super.onStop();
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c); applyFullscreen23(); /* FULL20 rotasi */
        if (started) Native.motionRotation((android.os.Build.VERSION.SDK_INT >= 30 ? getDisplay() : getWindowManager().getDefaultDisplay()).getRotation());
    }

    @Override public void surfaceCreated(SurfaceHolder h) { Native.setSurface(h.getSurface()); }
    // The replay letterboxes the game's 16:9 picture into the window (vka_present.c); TouchControls gives the host that rectangle (nxhost_touch_layout) with its own size
    @Override public void surfaceChanged(SurfaceHolder h, int format, int w, int ht) { Native.setSurface(h.getSurface()); }
    @Override public void surfaceDestroyed(SurfaceHolder h) { Native.setSurface(null); }

    private static boolean gamepad(int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (source & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
    }

    @Override public void onInputDeviceAdded(int id) {
        InputDevice d = InputDevice.getDevice(id);
        // Gamepads and joysticks only: a keyboard with arrow keys (SOURCE_DPAD) gets a player from its first pad key, if it ever sends one
        if (d != null && !d.isVirtual() && (d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK))) {
            Native.deviceAdded(id, d.getName(), false);
            padConnected(id);
        }
        deviceAxes.remove(id);
    }
    @Override public void onInputDeviceRemoved(int id) {
        Native.deviceRemoved(id); deviceAxes.remove(id);
        if (pads.remove(id)) controls.setGamepad(!pads.isEmpty());
    }
    private void padConnected(int id) { if (pads.add(id)) controls.setGamepad(true); }
    @Override public void onInputDeviceChanged(int id) { deviceAxes.remove(id); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (panel == null) return super.dispatchKeyEvent(e);   // no host for this game (onCreate): only the message is shown
        // A gamepad's Home / guide button opens and closes the in-game panel; while it is open the pad moves through it and the game gets no pad keys
        if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_MODE) { if (e.getAction() == KeyEvent.ACTION_UP) panel.toggle(); return true; }
        if (panel.isOpen() && gamepad(e.getSource())) return panel.padKey(e) || super.dispatchKeyEvent(e);
        if (paused && gamepad(e.getSource())) {   // paused: A or Start continues; no pad key reaches the game
            if (e.getAction() == KeyEvent.ACTION_UP && (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A || e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_START)) unpause();
            return true;
        }
        // Back from the phone and keyboard keys stay with the launcher: the host takes only pad buttons
        if (input && gamepad(e.getSource()) && e.getDevice() != null && !e.getDevice().isVirtual()
                && (e.getAction() == KeyEvent.ACTION_DOWN || e.getAction() == KeyEvent.ACTION_UP)
                && Native.key(e.getDeviceId(), e.getKeyCode(), e.getAction() == KeyEvent.ACTION_DOWN)) { padConnected(e.getDeviceId()); return true; }
        return super.dispatchKeyEvent(e);
    }

    // The axes the host reads (input_map.h), and per device the ones it has (InputDevice.getMotionRange): absent axes would read 0 and pull a stick or trigger back
    private static final int[] AXES = {MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY,
            MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS, MotionEvent.AXIS_BRAKE};
    private final HashMap<Integer, int[]> deviceAxes = new HashMap<>();
    private final float[] axisValues = new float[AXES.length];

    private int[] axesOf(InputDevice d, int source) {
        int[] have = deviceAxes.get(d.getId());
        if (have != null) return have;
        int n = 0;
        int[] tmp = new int[AXES.length];
        for (int a : AXES) if (d.getMotionRange(a, source) != null) tmp[n++] = a;
        have = Arrays.copyOf(tmp, n);
        deviceAxes.put(d.getId(), have);
        return have;
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (!input || panel.isOpen() || paused || (e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK || e.getAction() != MotionEvent.ACTION_MOVE || e.getDevice() == null)
            return super.onGenericMotionEvent(e);
        int[] have = axesOf(e.getDevice(), e.getSource());
        for (int i = 0; i < have.length; i++) axisValues[i] = e.getAxisValue(have[i]);
        return Native.axes(e.getDeviceId(), have, axisValues) || super.onGenericMotionEvent(e);   // the host reads have.length values
    }


    /** Back (the phone's button or its edge swipe) opens and closes the in-game panel, which has Stop */
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (panel != null) panel.toggle(); else end(); }
}
