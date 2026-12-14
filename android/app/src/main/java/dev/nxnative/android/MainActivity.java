package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The launcher. Two pages in one activity (so every picker's result comes back here): Home, the short path to playing (pick your dump, prepare it, Play), and Settings
 * (the defaults of every game, GPU driver, folders, the Readiness check, the self-test, logs, the build), opened from the bottom navigation; Back returns to Home.
 * <p>
 * Home (UI v2, GitHub release): a compact brand header (sun badge, name, version), a toolbar row of surface tiles (Find, Sort, View, FAQ, Build all), filter chips, then the games as cards — cover on top, name and state inside the card (two columns on a phone, three from 540 dp, four from 700 dp) — or compact list rows, on the View button. Add game is a floating gold button at the bottom-right. Settings lives in the bottom nav only.
 * A tile is its cover art, its name and state under it, and ⋯ Manage; tapping the tile plays it, or prepares it when that is what it needs. With no game, a single card says what to do
 * and has Add game. "Add game" takes a dump folder or .nup of any game this APK has a profile for (Profile: one host per game), or a folder that holds several (all added,
 * one summary: addAll): the best pack PackFind finds (the picked pack folder, the app's, beside the game, &lt;id&gt;-work/&lt;any&gt; up to three folders above it) is used when it fits
 * or only needs the automatic shader update, else the app offers to prepare one on the phone (or a card with Prepare, from a folder of games). A game without a profile in this APK
 * is refused with a sentence (Profile.missing), never started.
 * <p>
 * No floating dock and no header tools: the tools live in the toolbar row under the header, and Add game is a floating button. The background is the dark v2 gradient with one faint sun glow (SunBackgroundView) over it.
 * <p>
 * Each page sits in one ScrollView over the aurora gradient, so it scrolls on any screen (the folded phone's outer display, landscape, a split window), at a
 * readable width, centered on a wide window. The activity handles rotation itself (configChanges), so a size change builds the page again (onConfigurationChanged).
 */
public final class MainActivity extends Activity {
    private static final int PICK_GAME = 1, PICK_PACK = 2, PICK_DLL = 3, PICK_DRIVER = 4, PICK_NUP = 5;

    /** Home's sort: the order the list came in, A–Z, Z–A. */
    private static final int SORT_ADDED = 0, SORT_NAME_ASC = 1, SORT_NAME_DESC = 2;
    /** Home's view: the cover grid, or compact rows. */
    private static final int VIEW_GRID = 0, VIEW_LIST = 1;
    /** Home's filter chips. */
    private static final int FILTER_ALL = 0, FILTER_READY = 1, FILTER_BUILD = 2, FILTER_UNSUPPORTED = 3;
    private static final String[] FILTER_NAMES = {"All", "Ready", "Build needed", "Not supported"};
    /** A game's last known state (the checks fill it in): ready to play, wants preparing, no profile here, or anything else. */
    private static final String STATE_READY = "ready", STATE_BUILD = "build", STATE_UNSUPPORTED = "unsupported", STATE_OTHER = "other";

    private final List<Game> games = new ArrayList<>();
    private LinearLayout gameBox;   // the game tiles (refresh)
    private View accessCard;
    private Ui.Setting overlayRow, resRow, capRow, lsfgRow, gpuRow, updateRow, presetRow, scaleRow, gfxRow, opRow, dockResRow, handResRow; /* GRAFIK13 */
    private boolean resumed, settingsPage;
    private boolean merged;   // the list's duplicates were merged (Game.collapse) since this activity started
    private File pendingGame;   // a game folder (or .nup) waiting for its pack folder
    private String pendingId;
    private File pendingPackPick;   // the pack folder the user just picked (remembered in Prefs once it is accepted)
    private FrameLayout frame;   // the page root
    // Home's structure: the sun background (off), the Add-game floating button, and the grid's filter/sort/view state (kept in Prefs, so a rotation keeps them)
    private SunBackgroundView sunView;
    private HomeDock dock;   // unused now (the dock is gone); kept so the scroll listener's null check still compiles
    private View fab;   // Add game's floating button (home only, bottom-right above the nav pill)
    private ScrollView scrollView;
    private LinearLayout homeContent;
    private View heroView;   // Home's column (the wide screens' search row goes under its header)
    private LinearLayout toolsRowView;   // the toolbar row's inner row (rebuilt when the view or Build all changes)
    private LinearLayout searchRow;     // the wide screens' search row under the header (null when closed)
    private final List<TextView> chipViews = new ArrayList<>();
    private TextView homeHint;          // "Tap a game to play it." under the chips
    private final List<View> tileViews = new ArrayList<>();   // the tiles, in the same order as tileGames
    private final List<Game> tileGames = new ArrayList<>();
    private final List<List<View>> rowTiles = new ArrayList<>();   // each grid row's tiles (to hide a row whose tiles are all filtered out)
    private final Map<String, String> stateOf = new HashMap<>();   // a game's folder → its last known state
    private String homeQuery = "";
    private int sortMode, viewMode, filterMode;
    private int lastScrollY;
    private float downX, downY;
    private long downTime;

    /** The dock's buttons: Find opens its search, Sort and View cycle, Build all prepares the first game that wants it. */
    private final HomeDock.Listener dockListener = new HomeDock.Listener() {
        @Override public void onFind() { if (dock != null) dock.showSearch(homeQuery); }
        @Override public void onSort() { sortCycle(); }
        @Override public void onView() { viewCycle(); }
        @Override public void onBuildAll() { buildAll(); }
        @Override public void onQuery(String q) { homeQuery = q; applyFilter(); }
        @Override public void onSearchClosed() { homeQuery = ""; applyFilter(); }
    };

    /** The list's scroll: down hides the dock, up (or the top) brings it back. */
    private final ViewTreeObserver.OnScrollChangedListener scrollListener = () -> {
        if (scrollView == null || dock == null) return;
        int y = scrollView.getScrollY();
        if (y > lastScrollY + 8) dock.hide();
        else if (y < lastScrollY - 8 || y == 0) dock.show();
        lastScrollY = y;
    };

    /** A tap on the list (not a scroll): the sun under it pulses. Never consumes the touch: scrolling and taps keep working. */
    private final View.OnTouchListener touchListener = (v, e) -> {
        if (e.getAction() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); downTime = e.getEventTime(); }
        else if (e.getAction() == MotionEvent.ACTION_UP) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (dx * dx + dy * dy < dp(12) * dp(12) && e.getEventTime() - downTime < 400) {
                if (sunView != null) sunView.pulseAt(e.getX(), e.getY());
            }
        }
        return false;
    };

    /* UIFIXALL1 */
    private void fixLibrary(android.view.View v){
        float dp=getResources().getDisplayMetrics().density;
        if(v instanceof android.widget.TextView){
            android.widget.TextView t=(android.widget.TextView)v;
            CharSequence cs=t.getText(); String s=cs==null?"":cs.toString();
            if(s.length()>18 && s.contains(":")){
                t.setSingleLine(false); t.setMaxLines(2); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setPadding(t.getPaddingLeft(),t.getPaddingTop(),Math.round(56*dp),t.getPaddingBottom());
            }
            if(s.matches("[0-9]{2}")){
                if(t.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams){
                    android.view.ViewGroup.MarginLayoutParams lp=(android.view.ViewGroup.MarginLayoutParams)t.getLayoutParams();
                    lp.bottomMargin=Math.round(6*dp); t.setLayoutParams(lp);
                }
            }
            if(s.contains("GAME CONTROL TEST1") && !s.contains("TEST1")) t.setText(s.replace("GAME CONTROL TEST1","GAME CONTROL TEST1"));
        }
        if(v instanceof android.widget.ImageButton || v instanceof android.widget.Button){
            v.setMinimumWidth(Math.round(48*dp)); v.setMinimumHeight(Math.round(48*dp));
        }
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup vg=(android.view.ViewGroup)v;
            for(int i=0;i<vg.getChildCount();i++) fixLibrary(vg.getChildAt(i));
        }
    }

@Override
protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        crashLog18(); /* CRASH18 */
        getWindow().getDecorView().post(() -> applyFullscreen23()); /* CRASH18 tunda fullscreen */
        Ui.init(this);
        if (saved != null) settingsPage = saved.getBoolean("settings");
        sortMode = Prefs.of(this).getInt("home_sort", SORT_ADDED);
        viewMode = Prefs.of(this).getInt("home_view", VIEW_GRID);
        filterMode = Prefs.of(this).getInt("home_filter", FILTER_ALL);
        frame = new FrameLayout(this);
        frame.setBackground(Ui.background(this));   // the living gradient (Ui.background), not a flat color
        setContentView(frame);
        getWindow().getDecorView().post(() -> fixLibrary(getWindow().getDecorView())); /* UIFIXALL1 */
        build();
        if (saved == null) fromIntent(getIntent());
        try { Updater.onStart(this); } catch (Throwable ignored) {} /* CRASH18 */

        try { WhatsNew.maybeShow(this); } catch (Throwable ignored) {} /* CRASH18 */   // Apa yang baru: sekali per update (assets/changelog.json)   // the release app: a newer release on GitHub opens the update popup (once per process start: not on a resume or a rotation)
    }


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
    

    /* CRASH18: crash launcher berikutnya menulis log yang bisa dikirim */
    private void crashLog18() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                String txt = "SuryaPlay crash " + new java.util.Date() + "\n" + sw;
                try { java.nio.file.Files.write(new java.io.File(getExternalFilesDir(null), "suryaplay-crash.log").toPath(), txt.getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
                try { java.nio.file.Files.write(new java.io.File("/storage/emulated/0/Download/game port/suryaplay-crash.log").toPath(), txt.getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(th, e);
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("settings", settingsPage);
    }

    /** Rotation, a window resize: the same page again */
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c); applyFullscreen23(); /* FULL20 rotasi */
        build();
        if (resumed) { onResumeViews(); if (!settingsPage) Ondevice.resume(this); }
    }

    /** Home ↔ Settings */
    private void page(boolean settings) {
        if (settingsPage == settings) return;
        settingsPage = settings;
        if (settings) Ondevice.pause(this);   // its card is on Home only: no updates while Settings shows
        build();
        if (resumed) { onResumeViews(); if (!settings) Ondevice.resume(this); }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (settingsPage) page(false);
        else super.onBackPressed();
    }

    /** (Re)builds the current page over the gradient (Ui.page: the same gutter, width and header spacing as every screen) */
    private void build() {
        while (frame.getChildCount() > 0) frame.removeViewAt(0);
        dock = null;   // gone with the frame's children (the dock itself is gone; updateDock is a no-op now)
        fab = null;   // gone with the frame's children; updateFab makes a new one when Home wants it
        toolsRowView = null;   // gone with the frame's children; toolsRow makes a new one
        searchRow = null;
        homeContent = null;
        sunView = new SunBackgroundView(this);   // the v2 sun glow, behind the page, over the gradient
        frame.addView(sunView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout content = Ui.page(this, frame, 900);
        scrollView = findScroll();
        if (scrollView != null) {
            scrollView.getViewTreeObserver().addOnScrollChangedListener(scrollListener);
            scrollView.setOnTouchListener(touchListener);
        }
        if (settingsPage) buildSettings(content);
        else buildHome(content);
        addNavBar();
        updateDock();
        updateFab();
        applyFullscreen23(); /* FULL23 sesudah build halaman */
    }

    /** The page's ScrollView (Ui.page adds it first, under the scrim): the dock hides and shows on its scroll. */
    private ScrollView findScroll() {
        for (int k = 0; k < frame.getChildCount(); k++) {
            View v = frame.getChildAt(k);
            if (v instanceof ScrollView) return (ScrollView) v;
        }
        return null;
    }

    /** The scroll's bottom clearance: the nav pill alone (100 dp), or the nav pill plus the Add-game floating button above it (160 dp, home only). */
    private void updateScrollMargin() {
        if (scrollView == null) return;
        FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) scrollView.getLayoutParams();
        slp.bottomMargin = dp(fab != null ? 160 : 100);
        scrollView.setLayoutParams(slp);
    }

    /** The dock is gone (its floating pill was a Peanuts signature): the tools live in the toolbar row now, so this only keeps the scroll clearance right. */
    private void updateDock() {
        if (dock != null) { frame.removeView(dock); dock = null; }
        updateScrollMargin();
    }

    /** Add game's floating button (home only): a maroon disc with a white "+" at the bottom-right, above the nav pill. It is the only Add game on Home now — the full-width button is gone. */
    private void updateFab() {
        boolean want = false;   // mockup: tanpa FAB, tambah game lewat tile di grid
        if (!want) {
            if (fab != null) { frame.removeView(fab); fab = null; }
            updateScrollMargin();
            return;
        }
        if (fab == null) {
            ImageView b = new ImageView(this);
            b.setImageDrawable(Ui.iconRaw(this, R.drawable.ic_add, 0xFFFFFFFF));
            b.setScaleType(ImageView.ScaleType.CENTER);
            b.setBackground(Ui.ripple(this, new ChamferDrawable(Ui.GOLD, 0, dp(18), 0)));
            b.setElevation(dp(6));
            b.setClickable(true);
            b.setFocusable(true);
            b.setOnClickListener(v -> addGame());
            b.setContentDescription("Add game");
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM | Gravity.END);
            lp.rightMargin = dp(20);
            lp.bottomMargin = dp(92);   // above the nav pill
            frame.addView(b, lp);
            fab = b;
        }
        updateScrollMargin();
    }

    /** The grid's columns from the content's width: 2 on a phone, 3 from 540 dp, 4 from 700 dp. */
    private int columnsFor() {
        Configuration c = getResources().getConfiguration();
        int gutter = c.screenWidthDp < 360 ? 16 : 24;
        int contentW = Math.min(c.screenWidthDp - 2 * gutter, 900);
        return 2; /* TERANG2 kartu 2 kolom */
    }

    /** Bottom navigation: a floating white pill (Library | Settings) with an icon and a label per item, hovering above the content */
    private void addNavBar() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setBackground(Ui.round(0xFF0E0E12, 0, Ui.cardStroke(this), dp(1)));
        pill.setPadding(dp(6), dp(6), dp(6), dp(6));
        pill.setElevation(dp(8));
        pill.addView(navItem(R.drawable.ic_play, "LIBRARY", !settingsPage, v -> page(false)), Ui.weight());
        pill.addView(navItem(R.drawable.ic_settings, "SETTINGS", settingsPage, v -> page(true)), Ui.weight());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.leftMargin = dp(0);
        lp.rightMargin = dp(0);
        lp.bottomMargin = dp(0);
        frame.addView(pill, lp);
        updateScrollMargin();   // clear of the floating pill (and the dock, when there is one)
    }

    /** One item of the floating pill: icon + label, filled maroon when active, quiet ink when not */
    private View navItem(int drawable, String label, boolean active, View.OnClickListener l) {
        // navItem vertikal mockup: ikon di atas label, garis merah + gradient saat aktif
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(16), dp(10), dp(16), dp(10));
        int fg = active ? 0xFFFFFFFF : Ui.ink2(this);
        if (active) {
            android.graphics.drawable.GradientDrawable grad = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {0x33FF1F3D, 0x00FF1F3D});
            item.setBackground(grad);
        }
        ImageView ic = new ImageView(this);
        ic.setImageDrawable(Ui.iconRaw(this, drawable, active ? Ui.GOLD : fg));
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams icp = new LinearLayout.LayoutParams(dp(22), dp(22));
        icp.gravity = Gravity.CENTER_HORIZONTAL;
        item.addView(ic, icp);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(11);
        t.setTypeface(Ui.face(700));
        t.setLetterSpacing(0.22f);
        t.setTextColor(fg);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = Ui.wrap();
        tp.topMargin = dp(3);
        tp.gravity = Gravity.CENTER_HORIZONTAL;
        item.addView(t, tp);
        wrap.addView(item, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (active) {
            View line = new View(this);
            line.setBackground(Ui.round(Ui.GOLD, 0, 0, 0));
            line.setElevation(dp(4));
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(dp(64), dp(3), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            wrap.addView(line, llp);
        }
        item = null;
        wrap.setClickable(true);
        wrap.setFocusable(true);
        wrap.setOnClickListener(l);
        wrap.setContentDescription(label);
        return wrap;
    }

    private void buildHome(LinearLayout content) {
        homeContent = content;
        overlayRow = null; opRow = null; dockResRow = null; handResRow = null; /* CRASH18 */
        homeQuery = "";
        content.addView(homeHeader());
        Ui.add(content, profileSelector(), 10);
        heroView = heroPanelMock();
        Ui.add(content, heroView, 10);
        accessCard = accessCard();
        Ui.add(content, accessCard, 16);
        Ondevice.attach(this, content, content.getChildCount());   // a game being prepared and its progress (hidden when there is none)
        fixGap(content, Ui.GAP);
        homeHint = null;   // mockup: tanpa chips filter dan hint; filter/sort/view/FAQ di menu header
        gameBox = new LinearLayout(this);
        gameBox.setOrientation(LinearLayout.VERTICAL);
        Ui.add(content, gameBox, 16);
        Ui.add(content, monitorPanel(), 14);
        refresh();
    }

    /** Home's header, 56 dp: the SuryaPlay mark, the name and the build. No tools here (Peanuts puts them in the header) — they live in the toolbar row under it, Settings lives in the bottom nav, and Add game is a floating button. */
    private View homeHeader() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout h = Ui.row(this);
        h.setMinimumHeight(dp(56));
        h.addView(Ui.badge(this, 42));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(8), 0);
        LinearLayout t = Ui.wordmark(this, 20, null);
        t.setAccessibilityHeading(true);
        col.addView(t);
        TextView s = Ui.ink2Text(this, "GAME CONTROL TEST1", 10, 600);
        s.setTextColor(Ui.GOLD);
        s.setLetterSpacing(0.34f);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(s);
        h.addView(col, Ui.weight());
        h.addView(headerIcon(R.drawable.ic_search, "Cari game", v -> showInlineSearch()));
        ImageView gear = headerIcon(R.drawable.ic_help, "FAQ", v -> showFaq());
        gear.setOnLongClickListener(v -> { headerMenu(); return true; });
        LinearLayout.LayoutParams gp = Ui.wrap();
        gp.leftMargin = dp(10);
        h.addView(gear, gp);
        wrap.addView(h);
        return wrap;   // v2: no accent bar under the brand header; the sun glow carries the identity
    }

    /** The toolbar row under the header: Find, Sort, View, FAQ, and Build all when a game wants preparing. One row, left-aligned, scrollable if it ever outgrows the screen — not Peanuts' header tools, not a floating dock. Settings is not here; it lives in the bottom nav. */

    /** Pemilih profil performa: HEMAT/SEIMBANG/TURBO terhubung ke Preset (low/mid/high); aktif = preset efektif */

    private View profileSelector() {

        LinearLayout wrap = new LinearLayout(this);

        wrap.setOrientation(LinearLayout.VERTICAL);

        wrap.addView(Ui.section(this, "Profil Performa"));

        LinearLayout row = new LinearLayout(this);

        row.setOrientation(LinearLayout.HORIZONTAL);

        String[][] profiles = {{"low", "HEMAT"}, {"mid", "SEIMBANG"}, {"high", "TURBO"}};

        String effective = Preset.effective(this);

        for (String[] p : profiles) {

            boolean active = p[0].equals(effective);

            TextView b = new TextView(this);

            b.setText(p[1]);

            b.setTextSize(13);

            b.setTypeface(Ui.face(700));

            b.setLetterSpacing(0.16f);

            b.setGravity(Gravity.CENTER);

            b.setTextColor(active ? 0xFFFFFFFF : Ui.ink2(this));

            b.setBackground(active
                    ? SkewDrawable.gradient(new int[] {Ui.MAROON_DEEP, Ui.GOLD}, dp(12))
                    : new SkewDrawable(Ui.SURFACE_2, Ui.cardStroke(this), dp(12), dp(1)));

            b.setClickable(true);

            b.setFocusable(true);

            b.setContentDescription("Profil " + p[1]);

            String key = p[0];

            b.setOnClickListener(v -> { Preset.override(this, key); build(); });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);

            lp.leftMargin = dp(2); lp.rightMargin = dp(2);

            row.addView(b, lp);

        }

        Ui.add(wrap, row, 6);

        return wrap;

    }

    /** Hero game terakhir dimainkan (atau game pertama yang siap); tanpa game: panel kosong + Tambah Game */

    private View heroPanel() {

        java.util.List<Game> all = Game.load(this);

        Game hero = null;

        for (Game g : all) if (g.used > 0 && (hero == null || g.used > hero.used)) hero = g;

        if (hero == null && !all.isEmpty()) hero = all.get(0);

        LinearLayout panel = new LinearLayout(this);

        panel.setOrientation(LinearLayout.VERTICAL);

        panel.setBackground(ChamferDrawable.gradient(new int[] {0xFFFBDDE2, 0xFFF7C9D1, 0xFF0E0E13}, Ui.GOLD, dp(28), dp(1)));

        panel.setPadding(dp(14), dp(10), dp(14), dp(10));

        panel.setMinimumHeight(dp(204));

        panel.setGravity(Gravity.BOTTOM);

        if (hero == null) {

            TextView tag = Ui.ink2Text(this, "BELUM ADA GAME", 11, 700);

            tag.setLetterSpacing(0.26f);

            panel.addView(tag);

            TextView title = Ui.inkText(this, "Tambah game pertamamu", 24, 900);

            title.setTypeface(Ui.faceDisplay(900));

            Ui.add(panel, title, 5);

            TextView add = heroButton("TAMBAH GAME");

            add.setOnClickListener(v -> addGame());

            Ui.add(panel, add, 12);

            return panel;

        }

        final Game g = hero;

        TextView tag = Ui.inkText(this, g.used > 0 ? "TERAKHIR DIMAINKAN" : "SIAP DIMAINKAN", 11, 700);

        tag.setLetterSpacing(0.26f);

        panel.addView(tag);

        TextView title = Ui.inkText(this, g.name.toUpperCase(java.util.Locale.ROOT), 22, 900);

        title.setTypeface(Ui.faceDisplay(900));

        title.setLetterSpacing(0.03f);

        title.setShadowLayer(0, dp(2), 0, 0xD9FF1F3D);

        title.setMaxLines(2);

        title.setEllipsize(TextUtils.TruncateAt.END);

        Ui.add(panel, title, 5);

        StringBuilder sub = new StringBuilder();

        GpuDriver.Info drv = GpuDriver.selected(this);

        sub.append(drv == null ? "Vulkan" : drv.label());

        if (g.used > 0) sub.append("  -  ").append(relTime(g.used));

        TextView subtitle = Ui.ink2Text(this, sub.toString(), 13, 600);

        subtitle.setLetterSpacing(0.10f);

        Ui.add(panel, subtitle, 4);

        LinearLayout row = new LinearLayout(this);

        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView play = heroButton("MAIN SEKARANG");

        play.setOnClickListener(v -> launch(g));

        row.addView(play, Ui.weight());

        int cap = Prefs.fpsCap(this, g.titleId);

        if (cap > 0) {

            TextView fps = new TextView(this);

            fps.setText(cap + "\nFPS");

            fps.setTextSize(14);

            fps.setTypeface(Ui.faceDisplay(700));

            fps.setGravity(Gravity.CENTER);

            fps.setTextColor(0xFF1C2030);

            fps.setBackground(new ChamferDrawable(0xE6FFFFFF, 0xFFE3A5AF, dp(10), dp(1)));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(38));

            lp.leftMargin = dp(10);

            row.addView(fps, lp);

        }

        Ui.add(panel, row, 8);

        return panel;

    }

    private TextView heroButton(String label) {

        TextView b = new TextView(this);

        b.setText(label);

        b.setTextSize(13);

        b.setTypeface(Ui.faceDisplay(900));

        b.setLetterSpacing(0.18f);

        b.setGravity(Gravity.CENTER);

        b.setTextColor(0xFFFFFFFF);

        b.setBackground(ChamferDrawable.gradient(new int[] {Ui.MAROON_DEEP, Ui.GOLD}, 0, dp(16), 0));

        b.setClickable(true);

        b.setFocusable(true);

        b.setContentDescription(label);

        b.setMinimumHeight(dp(38));

        b.setPadding(dp(14), dp(8), dp(14), dp(8));

        return b;

    }

    private String relTime(long when) {

        long mins = Math.max(0, (System.currentTimeMillis() - when) / 60000);

        if (mins < 60) return mins + " MENIT LALU";

        if (mins < 60 * 24) return (mins / 60) + " JAM LALU";

        return (mins / (60 * 24)) + " HARI LALU";

    }

    /** Monitor sistem: hanya data nyata (RAM, preset, Vulkan, jumlah game); tanpa angka tiruan */

    private View monitorPanel() {

        LinearLayout wrap = new LinearLayout(this);

        wrap.setOrientation(LinearLayout.VERTICAL);

        wrap.addView(Ui.section(this, "Monitor Sistem"));

        LinearLayout panel = new LinearLayout(this);

        panel.setOrientation(LinearLayout.HORIZONTAL);

        panel.setBackground(new ChamferDrawable(Ui.PAPER, Ui.cardStroke(this), dp(12), dp(1)));

        panel.setPadding(dp(12), dp(10), dp(12), dp(10));

        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);

        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();

        if (am != null) am.getMemoryInfo(mi);

        long total = mi.totalMem, used = Math.max(0, total - mi.availMem);

        int ramPct = total > 0 ? (int) (used * 100 / total) : 0;

        int[] vk = DeviceInfo.vulkanVersion(this);

        panel.addView(monitorCol(ramPct + "%", "RAM", ramPct), Ui.weight());

        android.content.Intent batt = registerReceiver(null,
                new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));

        int tempTenths = batt == null ? -1 : batt.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1);

        panel.addView(monitorCol(tempTenths < 0 ? "-" : Math.round(tempTenths / 10f) + "\u00B0", "SUHU",
                tempTenths < 0 ? 0 : Math.min(100, tempTenths / 5)), Ui.weight());

        panel.addView(monitorCol(Preset.name(Preset.effective(this)).toUpperCase(java.util.Locale.ROOT), "PRESET",
                "high".equals(Preset.effective(this)) ? 100 : "mid".equals(Preset.effective(this)) ? 66 : 33), Ui.weight());

        panel.addView(monitorCol(vk == null ? "-" : vk[0] + "." + vk[1], "VULKAN", vk == null ? 0 : 100), Ui.weight());

        Ui.add(wrap, panel, 6);

        return wrap;

    }

    private View monitorCol(String value, String label, int pct) {

        LinearLayout col = new LinearLayout(this);

        col.setOrientation(LinearLayout.VERTICAL);

        col.setPadding(dp(4), 0, dp(4), 0);

        TextView v = Ui.inkText(this, value, 14, 700);

        v.setTypeface(Ui.faceDisplay(700));

        v.setSingleLine(true);

        col.addView(v);

        TextView l = Ui.ink2Text(this, label, 10, 600);

        l.setLetterSpacing(0.22f);

        Ui.add(col, l, 3);

        LinearLayout bar = new LinearLayout(this);

        bar.setOrientation(LinearLayout.HORIZONTAL);

        bar.setBackground(Ui.round(Ui.cardStroke(this), 0, 0, 0));

        View fill = new View(this);

        fill.setBackground(Ui.round(Ui.GOLD, 0, 0, 0));

        bar.addView(fill, new LinearLayout.LayoutParams(0, dp(4), Math.max(0, Math.min(100, pct))));

        bar.addView(new View(this), new LinearLayout.LayoutParams(0, dp(4), Math.max(0, 100 - Math.min(100, pct))));

        Ui.add(col, bar, 5);

        return col;

    }


    private ImageView headerIcon(int drawable, String desc, View.OnClickListener l) {

        ImageView b = new ImageView(this);

        b.setImageDrawable(Ui.iconRaw(this, drawable, Ui.INK));

        b.setScaleType(ImageView.ScaleType.CENTER);

        b.setPadding(dp(11), dp(11), dp(11), dp(11));

        b.setBackground(Ui.ripple(this, new ChamferDrawable(Ui.SURFACE_2, Ui.cardStroke(this), dp(10), dp(1))));

        b.setClickable(true);

        b.setFocusable(true);

        b.setContentDescription(desc);

        b.setOnClickListener(l);

        b.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));

        return b;

    }

    /** Menu header (tekan lama roda gigi): fungsi toolbar lama yang tidak ada di mockup */

    private void headerMenu() {

        String[] items = {"Urutkan (Sort)", "Tampilan grid/list (View)", "Filter: " + FILTER_NAMES[filterMode], "FAQ"};

        new android.app.AlertDialog.Builder(this).setTitle("Menu")
                .setItems(items, (d, w) -> {
                    if (w == 0) sortCycle();
                    else if (w == 1) viewCycle();
                    else if (w == 2) setFilter((filterMode + 1) % FILTER_NAMES.length);
                    else showFaq();
                }).show();

    }

    private String gameNumber(Game g) {

        String name = g.name == null ? "" : g.name.trim();

        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*$").matcher(name);

        if (m.find()) return m.group(1);

        String letters = name.replaceAll("[^A-Za-z]", "");

        return letters.length() >= 2 ? letters.substring(0, 2).toUpperCase(java.util.Locale.ROOT) : name;

    }

    /** Hero persis mockup: irisan merah, angka raksasa, tag, judul, subjudul, MAIN SEKARANG + chip FPS */

    private View heroPanelMock() {

        java.util.List<Game> all = Game.load(this);

        Game hero = null;

        for (Game g : all) if (g.used > 0 && (hero == null || g.used > hero.used)) hero = g;

        if (hero == null && !all.isEmpty()) hero = all.get(0);

        FrameLayout frame = new FrameLayout(this);

        frame.setBackground(new HeroDrawable(dp(28), dp(1)));

        frame.setMinimumHeight(dp(150)); // ui17 library ringkas

        LinearLayout panel = new LinearLayout(this);

        panel.setOrientation(LinearLayout.VERTICAL);

        panel.setPadding(dp(14), dp(10), dp(14), dp(10));

        panel.setGravity(Gravity.BOTTOM);

        frame.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (hero == null) {

            TextView tag = Ui.inkText(this, "BELUM ADA GAME", 11, 700);

            tag.setLetterSpacing(0.26f);

            panel.addView(tag);

            TextView title = Ui.inkText(this, "TAMBAH GAME PERTAMAMU", 19, 900);

            title.setTypeface(Ui.faceDisplay(900));

            Ui.add(panel, title, 5);

            TextView add = heroButton("TAMBAH GAME");

            add.setOnClickListener(v -> addGame());

            Ui.add(panel, add, 12);

            return frame;

        }

        final Game g = hero;

        TextView ghost = new TextView(this);

        ghost.setText(gameNumber(g));

        ghost.setTextSize(84);

        ghost.setTypeface(Ui.faceDisplay(900));

        ghost.setLetterSpacing(-0.02f);

        ghost.setTextColor(0x24FFFFFF);

        ghost.setIncludeFontPadding(false);

        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);

        glp.rightMargin = dp(14);

        glp.topMargin = dp(6);

        frame.addView(ghost, glp);

        LinearLayout tagRow = Ui.row(this);

        View dash = new View(this);

        dash.setBackground(Ui.round(Ui.GOLD, 0, 0, 0));

        tagRow.addView(dash, new LinearLayout.LayoutParams(dp(26), dp(3)));

        TextView tag = Ui.inkText(this, g.used > 0 ? "TERAKHIR DIMAINKAN" : "SIAP DIMAINKAN", 11, 700);

        tag.setLetterSpacing(0.26f);

        LinearLayout.LayoutParams tlp = Ui.wrap();

        tlp.leftMargin = dp(8);

        tagRow.addView(tag, tlp);

        panel.addView(tagRow);

        TextView title = Ui.inkText(this, g.name.toUpperCase(java.util.Locale.ROOT), 22, 900);

        title.setTypeface(Ui.faceDisplay(900));

        title.setLetterSpacing(0.03f);

        title.setShadowLayer(0, dp(2), 0, 0xD9FF1F3D);

        title.setMaxLines(2);

        title.setEllipsize(TextUtils.TruncateAt.END);

        Ui.add(panel, title, 5);

        GpuDriver.Info drv = GpuDriver.selected(this);

        String sub = "VULKAN" + (drv == null ? "" : " \u00B7 " + drv.label().toUpperCase(java.util.Locale.ROOT))
                + (g.used > 0 ? " \u00B7 " + relTime(g.used) : "");

        TextView subtitle = Ui.ink2Text(this, sub, 11, 600);

        subtitle.setLetterSpacing(0.10f);

        subtitle.setTextColor(0xFF1C2030); /* KONTRAS10 hero terang: teks driver gelap */
        subtitle.setBackground(new ChamferDrawable(0xE6FFFFFF, 0xFFE3A5AF, dp(8), dp(1)));
        subtitle.setPadding(dp(8), dp(4), dp(8), dp(4));

        Ui.add(panel, subtitle, 4);

        LinearLayout row = new LinearLayout(this);

        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView play = heroButton("MAIN SEKARANG  \u25B6");

        play.setOnClickListener(v -> launch(g));

        row.addView(play, Ui.weight());

        int cap = Prefs.fpsCap(this, g.titleId);

        if (cap > 0) {

            TextView fps = new TextView(this);

            fps.setText(cap + "\nFPS");

            fps.setTextSize(14);

            fps.setTypeface(Ui.faceDisplay(700));

            fps.setGravity(Gravity.CENTER);

            fps.setTextColor(0xFF1C2030);

            fps.setBackground(new ChamferDrawable(0xE6FFFFFF, 0xFFE3A5AF, dp(10), dp(1)));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(38));

            lp.leftMargin = dp(10);

            row.addView(fps, lp);

        }

        Ui.add(panel, row, 8);

        return frame;

    }

    /** Tile pustaka persis mockup: indeks, judul, status, angka besar; ketuk main, tekan lama menu */

    private View gameTileMock(Game g, int index) {

        FrameLayout c = new FrameLayout(this);

        boolean other = Profile.of(g.titleId) == null;

        boolean last = g.used > 0;

        c.setBackground(Ui.ripple(this, ChamferDrawable.gradient(
                new int[] {Ui.SURFACE_2, 0xFFF3F4F7}, last ? Ui.GOLD : Ui.cardStroke(this), dp(18), dp(1))));

        c.setMinimumHeight(dp(78));

        c.setClickable(true);

        c.setFocusable(true);

        c.setContentDescription(g.name);

        TextView ghost = new TextView(this);

        ghost.setText(gameNumber(g));

        ghost.setTextSize(44);

        ghost.setTypeface(Ui.faceDisplay(900));

        ghost.setTextColor(0x12FFFFFF);

        ghost.setIncludeFontPadding(false);

        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);

        glp.rightMargin = dp(6);

        glp.bottomMargin = dp(-14);

        c.addView(ghost, glp);

        TextView idx = Ui.ink2Text(this, String.format(java.util.Locale.ROOT, "%02d", index + 1), 11, 700);

        idx.setTextColor(Ui.GOLD);

        idx.setLetterSpacing(0.20f);

        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);

        ilp.leftMargin = dp(10);

        ilp.topMargin = dp(7);

        c.addView(idx, ilp);

        LinearLayout bottom = new LinearLayout(this);

        bottom.setOrientation(LinearLayout.VERTICAL);

        bottom.setPadding(dp(10), dp(18), dp(10), dp(7));

        TextView name = Ui.inkText(this, g.name.toUpperCase(java.util.Locale.ROOT), 12, 700);

        name.setTypeface(Ui.faceDisplay(700));

        name.setLetterSpacing(0.06f);

        name.setMaxLines(2);

        name.setEllipsize(TextUtils.TruncateAt.END);

        bottom.addView(name);

        LinearLayout info = new LinearLayout(this);

        info.setOrientation(LinearLayout.VERTICAL);

        TextView st = other ? Ui.status(this, "Not supported", R.color.hp_danger) : Ui.status(this, "Checking...", R.color.hp_text_2);

        st.setBackground(null);

        st.setPadding(0, 0, 0, 0);

        st.setTextSize(10);

        info.addView(st, Ui.wrap());

        LinearLayout.LayoutParams ip = Ui.wrap();

        ip.topMargin = dp(4);

        bottom.addView(info, ip);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);

        c.addView(bottom, blp);

        FrameLayout coverBox = new FrameLayout(this);

        coverBox.setVisibility(View.GONE);

        c.addView(coverBox, new FrameLayout.LayoutParams(1, 1));

        // ikon game tile kanan atas (dari icon.png/cover.png di pack)
        View icon = Ui.gameCover(this, g.titleId, g.name, new java.io.File(g.packDir), 18);

        FrameLayout.LayoutParams iclp = new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.TOP | Gravity.END);

        iclp.topMargin = dp(8);

        iclp.rightMargin = dp(8);

        c.addView(icon, iclp);

        Primary primary = new Primary();

        primary.run = () -> launch(g);

        primary.label = "Play";

        c.setOnClickListener(v -> { if (primary.run != null) primary.run.run(); });

        c.setOnLongClickListener(v -> { manage(g); return true; });

        if (other) stateOf.put(g.gameDir, STATE_UNSUPPORTED);
        else check(g, st, primary, info, coverBox);

        tileViews.add(c);

        tileGames.add(g);

        return c;

    }

    private View addGameTile() {

        FrameLayout c = new FrameLayout(this);

        c.setBackground(Ui.ripple(this, new ChamferDrawable(Ui.PAPER, Ui.cardStroke(this), dp(18), dp(1))));

        c.setMinimumHeight(dp(78));

        c.setClickable(true);

        c.setFocusable(true);

        c.setContentDescription("Tambah game");

        c.setOnClickListener(v -> addGame());

        TextView plus = Ui.inkText(this, "+", 24, 700);

        plus.setTextColor(Ui.GOLD);

        plus.setGravity(Gravity.CENTER);

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);

        c.addView(plus, plp);

        TextView label = Ui.ink2Text(this, "TAMBAH GAME", 11, 700);

        label.setLetterSpacing(0.16f);

        label.setGravity(Gravity.CENTER);

        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);

        llp.bottomMargin = dp(8);

        c.addView(label, llp);

        return c;

    }

    private HorizontalScrollView toolsRow() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(this);
        toolsRowView = row;
        fillToolsRow(row);
        hsv.addView(row);
        return hsv;
    }

    /** (Re)fills the toolbar row's buttons. */
    private void fillToolsRow(LinearLayout row) {
        row.removeAllViews();
        row.addView(Ui.homeAction(this, R.drawable.ic_search, "Find", v -> showInlineSearch()));
        row.addView(Ui.homeAction(this, R.drawable.ic_sort, "Sort", v -> sortCycle()));
        row.addView(Ui.homeAction(this, viewMode == VIEW_GRID ? R.drawable.ic_view_list : R.drawable.ic_view_grid, "View", v -> viewCycle()));
        row.addView(Ui.homeAction(this, R.drawable.ic_help, "FAQ", v -> showFaq()));
        if (anyBuild()) row.addView(Ui.homeAction(this, R.drawable.ic_build, "Build all", v -> buildAll()));
    }

    /** Rebuilds the toolbar row's buttons in place (the View icon flips, Build all appears/vanishes). */
    private void refreshToolsRow() {
        if (toolsRowView != null) fillToolsRow(toolsRowView);
    }

    /** The filter chips over the grid: All / Ready / Build needed / Not supported, with their counts. */
    private HorizontalScrollView chipsRow() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(this);
        chipViews.clear();
        for (int k = 0; k < FILTER_NAMES.length; k++) {
            final int f = k;
            TextView chip = new TextView(this);
            chip.setTextSize(13);
            chip.setTypeface(Ui.face(600));
            chip.setSingleLine(true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setOnClickListener(v -> setFilter(f));
            LinearLayout.LayoutParams lp = Ui.wrap();
            if (k > 0) lp.leftMargin = dp(8);
            row.addView(chip, lp);
            chipViews.add(chip);
        }
        hsv.addView(row);
        return hsv;
    }

    private void setFilter(int f) {
        filterMode = f;
        Prefs.of(this).edit().putInt("home_filter", f).commit();
        applyFilter();
        refreshChips();
    }

    /** The chips' counts (from the checks' last known state) and which one is picked. */
    private void refreshChips() {
        if (chipViews.isEmpty()) return;
        int[] counts = new int[FILTER_NAMES.length];
        counts[FILTER_ALL] = games.size();
        for (Game g : games) {
            String s = stateOf.get(g.gameDir);
            if (STATE_READY.equals(s)) counts[FILTER_READY]++;
            else if (STATE_BUILD.equals(s)) counts[FILTER_BUILD]++;
            else if (STATE_UNSUPPORTED.equals(s)) counts[FILTER_UNSUPPORTED]++;
        }
        for (int k = 0; k < chipViews.size(); k++) {
            TextView chip = chipViews.get(k);
            chip.setText(FILTER_NAMES[k] + " · " + counts[k]);
            boolean sel = (k == filterMode);
            chip.setTextColor(sel ? 0xFFFFFFFF : Ui.INK_2);
            chip.setBackground(Ui.ripple(this, Ui.round(sel ? Ui.GOLD : Ui.SURFACE_2, Ui.dp(this, 999), sel ? 0 : Ui.cardStroke(this), sel ? 0 : Ui.dp(this, 1))));
        }
    }

    /** The wide screens' search row, under the header (a phone searches from the dock). */
    private LinearLayout buildSearchRow() {
        LinearLayout r = Ui.row(this);
        EditText e = new EditText(this);
        e.setHint("Find a game");
        e.setTextSize(17);
        e.setTextColor(Ui.ink(this));
        e.setHintTextColor(Ui.ink2(this));
        e.setTypeface(Ui.face(400));
        e.setSingleLine(true);
        e.setBackground(Ui.round(Ui.SURFACE_2, Ui.dp(this, 14), Ui.GOLD, Ui.dp(this, 1)));
        int ep = Ui.dp(this, 16);
        e.setPadding(ep, 0, ep, 0);
        e.setMinimumHeight(Ui.dp(this, 52));
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int n, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int n) {}
            @Override public void afterTextChanged(Editable s) { homeQuery = s.toString(); applyFilter(); }
        });
        r.addView(e, Ui.weight());
        ImageView close = new ImageView(this);
        close.setImageDrawable(Ui.iconRaw(this, R.drawable.ic_close, Ui.ink2(this)));
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setBackground(Ui.ripple(this, Ui.round(0, Ui.dp(this, 22), 0, 0)));
        close.setContentDescription("Close search");
        close.setClickable(true);
        close.setFocusable(true);
        close.setOnClickListener(v -> hideInlineSearch());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        cp.leftMargin = Ui.dp(this, 8);
        r.addView(close, cp);
        return r;
    }

    private void showInlineSearch() {
        if (searchRow != null || homeContent == null) return;
        searchRow = buildSearchRow();
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.topMargin = dp(12);
        searchRow.setLayoutParams(lp);
        homeContent.addView(searchRow, 1);   // under the header
        View field = searchRow.getChildAt(0);
        field.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideInlineSearch() {
        if (searchRow == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        View field = searchRow.getChildAt(0);
        if (imm != null) imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
        if (homeContent != null) homeContent.removeView(searchRow);
        searchRow = null;
        homeQuery = "";
        applyFilter();
    }

    /** A short FAQ sheet (Home's header): the answers to the questions every new user asks. */
    private void showFaq() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        faq(box, "About SuryaPlay 1.0.3", "SuryaPlay supports MotoGP 19, MotoGP 20, MotoGP 24 and Story of Seasons: Grand Bazaar. Version 1.0.3 is a fix update for phones whose system Vulkan is 1.1 but whose selected Turnip driver provides Vulkan 1.3 or newer.");
        faq(box, "Updating from 1.0.2", "Install the 1.0.3 APK over the existing app. Do not uninstall SuryaPlay first, so the library, imported packs, settings and saves stay in place.");
        faq(box, "My phone is Vulkan 1.1. Can I play?", "The host still needs a Vulkan 1.3 or newer driver. A phone whose system driver is Vulkan 1.1 can work when a compatible custom driver, such as Turnip for a supported Adreno GPU, is selected. Version 1.0.2 blocked these phones by checking only the system version; 1.0.3 checks the driver that will actually run the game. Without a compatible Vulkan 1.3 driver, the readiness check will explain what is missing.");
        faq(box, "Which GPU driver should I use?", "A driver can be selected globally or per game. If the system driver flickers, stays black or is older than Vulkan 1.3, try a compatible Turnip driver. If a custom driver causes problems on a phone with a newer system driver, try System again. The best driver depends on the GPU and game.");
        faq(box, "How do I add a game?", "Use Add game, then pick your dump folder (the one containing base/, and updates/ if present) or your game .nup file. The recommended release path is Import pack: a pack built on PC, imported on the phone. Preparing a pack directly on the phone is not reliable yet.");
        faq(box, "A game says No pack", "No pack means SuryaPlay cannot read pack.tsv from the recorded folder. After reinstalling the app, check Android All files access first, then check that the pack folder still exists. Do not delete or re-import a complete pack before checking access and its path.");
        faq(box, "Grand Bazaar", "Playable at about 30 fps, the game's own limit, with a Turnip driver. On the system Qualcomm driver the boot scene can stay black until the menu and gameplay can flicker; use Turnip for now. DLC is not included yet.");
        faq(box, "Indonesian language mod (Grand Bazaar)", "Open the game menu, then Mods, then Import the Indonesian mod zip and keep it enabled. Keep the game language on English; the mod replaces the English text.");
        faq(box, "Console mode and resolution", "Settings, then Graphics & Performance: console mode Auto / Handheld / Docked, separate docked (1080p) and handheld (720p) resolutions, and resolution scale. Console mode and resolution can also be set per game. Fullscreen is still a known issue, so the toggle does not guarantee a wider picture in every game.");
        faq(box, "Cheats", "Each game has a Cheats menu (Atmosphere-style codes) in Game settings. The host does not apply cheats in-game yet, so codes are only stored for now.");
        faq(box, "What was fixed in 1.0.3", "\u2022 Phones with system Vulkan 1.1 are no longer blocked before the selected Turnip or other custom driver is checked.\n\u2022 The in-app changelog and FAQ were corrected: 1.0.1 no longer duplicates 1.0.2, and the known issues now name the affected game.\n\u2022 No game, pack, save or settings changes.");
        faq(box, "Known issues", "\u2022 MotoGP 20: the Career rider suit still shows black; faces can look pale before a race; performance can drop hard in pit scenes or after a crash; wider fullscreen is not available yet.\n\u2022 MotoGP 24: custom Career suits can show noise or appear black or grey, and some mod liveries are grey.\n\u2022 Grand Bazaar: use Turnip if the system driver flickers or stays black; DLC is not included yet.\n\u2022 Cheats are stored but not applied in-game yet.");
        faq(box, "Where is my save?", "Settings, then Device, then Folders shows the save folder. The menu on a game card can back up and restore saves.");
        faq(box, "Something went wrong, what should I do?", "Open Settings, then Help, then Share log to send the newest log, or use Share log in a game card menu for that game log. Include the phone model, game, and selected GPU driver.");
        Ui.sheet(this, "FAQ", box).setPositiveButton("Done", null).show();
    }
    private void faq(LinearLayout box, String q, String a) {
        TextView t = Ui.cardText(this, q, 16, 700);
        LinearLayout.LayoutParams lp = Ui.fill();
        if (box.getChildCount() > 0) lp.topMargin = dp(16);
        box.addView(t, lp);
        TextView s = Ui.cardText(this, a, 15, 400);
        s.setTextColor(Ui.INK_2);
        LinearLayout.LayoutParams sp = Ui.fill();
        sp.topMargin = dp(4);
        box.addView(s, sp);
    }

    private void sortCycle() {
        sortMode = (sortMode + 1) % 3;
        Prefs.of(this).edit().putInt("home_sort", sortMode).commit();
        refresh();
        Toast.makeText(this, sortMode == SORT_NAME_ASC ? "Sorted A–Z" : sortMode == SORT_NAME_DESC ? "Sorted Z–A" : "Sorted by added", Toast.LENGTH_SHORT).show();
    }

    private void viewCycle() {
        viewMode = viewMode == VIEW_GRID ? VIEW_LIST : VIEW_GRID;
        Prefs.of(this).edit().putInt("home_view", viewMode).commit();
        refresh();
        refreshToolsRow();
        Toast.makeText(this, viewMode == VIEW_GRID ? "Grid view" : "List view", Toast.LENGTH_SHORT).show();
    }

    /** The first game that wants preparing (from the checks' last known state): Build all prepares it, the way its own tile does. */
    private void buildAll() {
        for (Game g : games) {
            if (STATE_BUILD.equals(stateOf.get(g.gameDir))) {
                if (!needAccess()) Ondevice.prepare(this, new File(g.gameDir), false);
                return;
            }
        }
        Toast.makeText(this, "Nothing needs building.", Toast.LENGTH_SHORT).show();
    }

    private boolean anyBuild() {
        for (Game g : games) if (STATE_BUILD.equals(stateOf.get(g.gameDir))) return true;
        return false;
    }

    private void sortGames(List<Game> list) {
        if (sortMode == SORT_NAME_ASC) list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        else if (sortMode == SORT_NAME_DESC) list.sort((a, b) -> b.name.compareToIgnoreCase(a.name));
    }

    private boolean matchesQuery(Game g) {
        if (homeQuery == null || homeQuery.isEmpty()) return true;
        String q = homeQuery.toLowerCase(java.util.Locale.ROOT);
        return g.name.toLowerCase(java.util.Locale.ROOT).contains(q) || g.titleId.toLowerCase(java.util.Locale.ROOT).contains(q);
    }

    private boolean matchesFilter(Game g) {
        if (filterMode == FILTER_ALL) return true;
        String s = stateOf.get(g.gameDir);
        if (filterMode == FILTER_READY) return STATE_READY.equals(s);
        if (filterMode == FILTER_BUILD) return STATE_BUILD.equals(s);
        return STATE_UNSUPPORTED.equals(s);
    }

    /** Shows only the tiles the filter and the search let through (and hides a grid row whose tiles are all hidden). */
    private void applyFilter() {
        for (int k = 0; k < tileViews.size(); k++) {
            Game g = tileGames.get(k);
            tileViews.get(k).setVisibility(matchesFilter(g) && matchesQuery(g) ? View.VISIBLE : View.GONE);
        }
        for (List<View> row : rowTiles) {
            boolean any = false;
            for (View t : row) if (t.getVisibility() == View.VISIBLE) { any = true; break; }
            if (!row.isEmpty() && row.get(0).getParent() instanceof View) ((View) row.get(0).getParent()).setVisibility(any ? View.VISIBLE : View.GONE);
        }
    }

    /** The Ondevice card is added without a margin: give it the cards' gap */
    private void fixGap(LinearLayout col, int gapDp) {
        for (int k = 1; k < col.getChildCount(); k++) {
            View v = col.getChildAt(k);
            ViewGroup.LayoutParams p = v.getLayoutParams();
            if (p instanceof LinearLayout.LayoutParams && ((LinearLayout.LayoutParams) p).topMargin == 0) ((LinearLayout.LayoutParams) p).topMargin = dp(gapDp);
        }
    }

    private View accessCard() {
        LinearLayout c = Ui.card(this);
        c.setBackground(Ui.round(Ui.TINT_LIGHT, dp(18), Ui.GOLD, dp(1)));
        c.addView(Ui.heading(this, "Allow file access"));
        Ui.add(c, Ui.body(this, "Needed to read your game dump."), 4);
        Ui.add(c, Ui.button(this, "Allow", Ui.Kind.PRIMARY, v -> openAccessSettings()), 14, Ui.wrap());
        // kartu izin: visibilitas awal dari status izin, jangan tunggu onResume
        c.setVisibility((android.os.Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()) ? View.GONE : View.VISIBLE);
        return c;
    }

    /** Home's games: a heading with the count over the grid of square tiles (or compact rows, on the View button); with none, a single card that says what to do */
    void refresh() {
        // hero dibangun ulang supaya game yang baru di-import langsung tampil
        if (homeContent != null && heroView != null && heroView.getParent() == homeContent) {
            int hi = homeContent.indexOfChild(heroView);
            homeContent.removeViewAt(hi);
            heroView = heroPanelMock();
            LinearLayout.LayoutParams hlp = Ui.fill();
            hlp.topMargin = dp(14);
            homeContent.addView(heroView, hi, hlp);
        }
        games.clear();
        games.addAll(Game.load(this));
        if (gameBox == null) return;
        if (!merged && games.size() > 1) {   // a list an older version left with two entries of one game: one card each (GameList.collapse; reads the dumps: off the main thread)
            merged = true;
            new Thread(() -> { if (Game.collapse(this)) runOnUiThread(() -> { if (!isFinishing()) refresh(); }); }, "nx-list-merge").start();
        }
        gameBox.removeAllViews();
        tileViews.clear();
        tileGames.clear();
        rowTiles.clear();
        if (games.isEmpty() && !Ondevice.showing()) {
            // pustaka kosong: tanpa tile tambah game, cukup tombol di hero
            gameBox.addView(Ui.section(this, "Pustaka Game  00"));
            if (homeHint != null) homeHint.setVisibility(View.GONE);
            refreshChips();
            updateDock();
            return;
        }
        if (homeHint != null) homeHint.setVisibility(View.VISIBLE);
        List<Game> shown = new ArrayList<>(games);
        sortGames(shown);
        gameBox.addView(Ui.section(this, "Pustaka Game  " + String.format(java.util.Locale.ROOT, "%02d", games.size())));
        if (viewMode == VIEW_LIST) {
            for (int k = 0; k < shown.size(); k++) {
                View item = gameRow(shown.get(k));
                Ui.add(gameBox, item, k == 0 ? 12 : Ui.GAP);
            }
        } else {
            int cols = columnsFor();
            LinearLayout row = null;
            List<View> rowList = null;
            for (int k = 0; k < shown.size(); k++) {
                if (k % cols == 0) {
                    row = Ui.row(this);
                    row.setGravity(Gravity.TOP);
                    Ui.add(gameBox, row, k == 0 ? 12 : Ui.GAP);
                    rowList = new ArrayList<>();
                    rowTiles.add(rowList);
                }
                View tile = gameTileMock(shown.get(k), k);
                LinearLayout.LayoutParams lp = Ui.weight();
                if (k % cols != 0) lp.leftMargin = dp(Ui.GAP);
                row.addView(tile, lp);
                rowList.add(tile);
            }
            // Tile TAMBAH GAME di akhir grid (mockup), lalu placeholder pengisi baris terakhir.
            {
                int k = shown.size();
                if (k % cols == 0) {
                    row = Ui.row(this);
                    row.setGravity(Gravity.TOP);
                    Ui.add(gameBox, row, Ui.GAP);
                    rowList = new ArrayList<>();
                    rowTiles.add(rowList);
                }
                LinearLayout.LayoutParams alp = Ui.weight();
                if (k % cols != 0) alp.leftMargin = dp(Ui.GAP);
                row.addView(addGameTile(), alp);
            }
            int rem = (shown.size() + 1) % cols;
            if (rem != 0 && row != null) {
                for (int k = rem; k < cols; k++) {
                    View ph = new View(this);
                    LinearLayout.LayoutParams pp = Ui.weight();
                    pp.leftMargin = dp(Ui.GAP);
                    row.addView(ph, pp);
                }
            }
        }
        applyFilter();
        refreshChips();
        updateDock();
    }

    /** No game yet: the mark, the steps, and Add game — one centered card */
    private View emptyCard() {
        LinearLayout c = Ui.card(this);
        ImageView b = Ui.badge(this, 72);
        LinearLayout.LayoutParams bp = Ui.wrap();
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        c.addView(b, bp);
        TextView h = Ui.heading(this, "Library is empty");
        LinearLayout.LayoutParams hp = Ui.wrap();
        hp.topMargin = dp(16);
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        c.addView(h, hp);
        TextView t = Ui.body(this, "Pick your dump folder, the one with base/ (and updates/), or your game's .nup file.");
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = Ui.wrap();
        tp.topMargin = dp(6);
        tp.gravity = Gravity.CENTER_HORIZONTAL;
        c.addView(t, tp);
        Ui.Action add = Ui.action(this, R.drawable.ic_add, "Add game", Ui.Kind.PRIMARY, v -> addGame());
        LinearLayout.LayoutParams ap = Ui.fill();
        ap.topMargin = dp(20);
        c.addView(add, ap);
        return c;
    }

    /** A game's tile in the grid: a square cover with its marks, the name under it, its state, and ⋯ Manage. Tapping the tile plays it (or prepares it, when that is what it needs): the tile is the Play button now. */
    private View gameTile(Game g) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.ripple(this, Ui.round(Ui.PAPER, Ui.dp(this, 18), Ui.cardStroke(this), Ui.dp(this, 1))));
        c.setPadding(dp(10), dp(10), dp(10), dp(12));
        c.setElevation(dp(2));
        c.setClickable(true);
        c.setFocusable(true);
        c.setContentDescription(g.name);
        FrameLayout coverBox = new FrameLayout(this);
        View cover = Ui.gameCover(this, g.titleId, g.name, new File(g.packDir));
        coverBox.addView(cover, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(70));
        c.addView(coverBox, cp);
        coverBox.post(() -> {   // make the cover exactly square once its width is known (the tiles share the row, so the width is a column)
            int w = coverBox.getWidth();
            if (w > 0) {
                ViewGroup.LayoutParams p = coverBox.getLayoutParams();
                if (p.height != w) { p.height = w; coverBox.setLayoutParams(p); }
            }
        });
        // The marks over the cover: Ready at the top-right, New at the top-left, NO SUPPORT when this APK has no profile for it.
        boolean other = Profile.of(g.titleId) == null;   // no profile in this APK: it cannot run here (Profile.missing says why)
        if (other) {
            cover.setAlpha(0.55f);
            TextView tape = Ui.unsupportedPill(this);
            FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            tp.topMargin = dp(8);
            coverBox.addView(tape, tp);
        } else {
            if (g.used == 0) {   // never played: new to this phone
                TextView pill = Ui.newPill(this);
                FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
                pp.leftMargin = dp(6);
                pp.topMargin = dp(6);
                coverBox.addView(pill, pp);
            }
            if (STATE_READY.equals(stateOf.get(g.gameDir))) {
                TextView mark = Ui.readyMark(this);
                mark.setTag("ready");
                FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
                mp.rightMargin = dp(6);
                mp.topMargin = dp(6);
                coverBox.addView(mark, mp);
            }
        }
        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams rp = Ui.fill();
        rp.topMargin = dp(10);
        TextView name = Ui.inkText(this, g.name, 13, 700);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(name, Ui.weight());
        row.addView(Ui.more(this, "Manage " + g.name, v -> manage(g)));
        c.addView(row, rp);
        LinearLayout info = new LinearLayout(this);   // the state and whatever check() adds under it (a detail, a warning chip)
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ip = Ui.wrap();
        ip.topMargin = dp(6);
        c.addView(info, ip);
        TextView st = other ? Ui.status(this, "Not supported", R.color.hp_danger) : Ui.status(this, "Checking...", R.color.hp_text_2);
        info.addView(st, Ui.wrap());
        Primary primary = new Primary();
        primary.run = () -> launch(g);
        primary.label = "Play";
        c.setOnClickListener(v -> { if (primary.run != null) primary.run.run(); });
        c.setOnLongClickListener(v -> { manage(g); return true; });
        if (other) stateOf.put(g.gameDir, STATE_UNSUPPORTED);
        else check(g, st, primary, info, coverBox);
        tileViews.add(c);
        tileGames.add(g);
        return c;
    }

    /** A game's row in the list view: a small cover, its name and state, and ⋯ Manage. Tapping the row plays it (or prepares it), the same as a tile. */
    private View gameRow(Game g) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.ripple(this, Ui.round(Ui.PAPER, Ui.dp(this, 18), Ui.cardStroke(this), Ui.dp(this, 1))));
        c.setPadding(dp(12), dp(12), dp(8), dp(12));
        c.setElevation(dp(2));
        c.setClickable(true);
        c.setFocusable(true);
        c.setContentDescription(g.name);
        LinearLayout row = Ui.row(this);
        View cover = Ui.gameCover(this, g.titleId, g.name, new File(g.packDir), 22);
        boolean other = Profile.of(g.titleId) == null;   // no profile in this APK: it cannot run here (Profile.missing says why)
        if (other) cover.setAlpha(0.55f);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(64), dp(64));
        row.addView(cover, cp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp = Ui.weight();
        clp.leftMargin = dp(12);
        TextView name = Ui.inkText(this, g.name, 13, 700);
        name.setSingleLine(false); name.setMaxLines(2); /* UIFIX1 */
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name, Ui.wrap());
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView st = other ? Ui.status(this, "Not supported", R.color.hp_danger) : Ui.status(this, "Checking...", R.color.hp_text_2);
        info.addView(st, Ui.wrap());
        LinearLayout.LayoutParams ip = Ui.wrap();
        ip.topMargin = dp(4);
        col.addView(info, ip);
        row.addView(col, clp);
        row.addView(Ui.more(this, "Manage " + g.name, v -> manage(g)));
        c.addView(row);
        // The detail and warning chips go under the row, where there is room for them.
        LinearLayout extra = new LinearLayout(this);
        extra.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ep = Ui.wrap();
        ep.leftMargin = dp(76);
        c.addView(extra, ep);
        Primary primary = new Primary();
        primary.run = () -> launch(g);
        primary.label = "Play";
        c.setOnClickListener(v -> { if (primary.run != null) primary.run.run(); });
        c.setOnLongClickListener(v -> { manage(g); return true; });
        if (other) stateOf.put(g.gameDir, STATE_UNSUPPORTED);
        else check(g, st, primary, extra, null);
        tileViews.add(c);
        tileGames.add(g);
        return c;
    }

    /** What a tile does when tapped (Play, or Prepare when that is what the game needs): the check fills it in, the tile reads it. */
    private static final class Primary {
        Runnable run;
        String label;
    }

    /** Why a game cannot start as it is, in a few words (unfinished or busy pack code, another game build, no current shader library), and whether Prepare fixes it */
    private static final class Problem {
        final String label;
        final boolean prepare;   // Prepare (on the phone, from the dump) makes what is missing
        boolean shadersOnly;   // only the shader library is missing
        boolean playable;      // ... and an older library of the same ABI plays while the update makes it (Pack.playableLibrary)
        boolean legacy;        // ... or only one made before versioned updates, played with a warning (Pack.legacyLibrary)
        String detail = "";    // what was compared (BuildCheck: the build IDs that differ), shown small under the state and logged

        Problem(String label, boolean prepare) { this.label = label; this.prepare = prepare; }
    }

    /** The card's short state when the game cannot start as it is; null when it can */
    private Problem problem(Game g) {
        File pd = new File(g.packDir), gd = new File(g.gameDir);
        boolean dump = Ondevice.isDump(gd);
        Pack p;
        try { p = Pack.read(pd); } catch (IOException e) { return new Problem(dump ? "Needs preparing" : "No pack", dump); }
        if (p.unfinishedModule() != null) return new Problem(dump ? "Needs preparing" : "Pack unfinished", dump);
        if (PackCheck.rewriting(this, pd, gd, p.titleId) != null) return new Problem("Preparing…", false);
        BuildCheck.Result b = BuildCheck.build(p, gd);
        if (!b.ok()) {
            android.util.Log.w("nxnative", g.titleId + " " + g.gameDir + " with pack " + g.packDir + ": " + b.label() + ": " + b.detail);
            Problem s = new Problem(b.label(), dump && (b.kind == BuildCheck.Kind.OTHER_BUILD || b.kind == BuildCheck.Kind.MISSING));   // Prepare makes a pack of the dump's build; it cannot fix unreadable files, an unsupported build or another version's data
            s.detail = b.detail;
            return s;
        }
        if (Pack.libraryProblem(pd, g.titleId) != null) {
            Problem s = new Problem("Shaders needed", dump);
            s.shadersOnly = true;
            s.playable = Pack.playableLibrary(pd, g.titleId) != null;
            s.legacy = !s.playable && Pack.legacyLibrary(pd, g.titleId) != null;
            return s;
        }
        return null;
    }

    /** The tile's state, checked off the main thread (NSO headers, the stamp, and for a ready pack the rewriter's key, which hashes the modules) */
    private void check(Game g, TextView st, Primary primary, LinearLayout info, FrameLayout coverBox) {
        new Thread(() -> {
            // An APK update whose shaders did not change: the pack's older library becomes this version's by its header (Pack.restamp), before anything else is decided
            String restamped = Pack.restamp(new File(g.packDir), g.titleId);
            if (restamped != null) android.util.Log.i("nxnative", g.titleId + ": shader library v-" + restamped + " taken over as v-" + BuildConfig.NX_DMSH_VK_CHAIN + " (restamp)");
            Problem problem = problem(g);
            Boolean ok = null;
            if (problem == null) try { ok = PackCheck.code(this, Pack.read(new File(g.packDir)), new File(g.gameDir)); } catch (IOException e) { ok = null; }
            Boolean code = ok;
            runOnUiThread(() -> {
                if (info.getParent() == null) return;
                // An APK update's new shaders: made in the background with no question when the pack's older library is one the delta manifest knows (Ondevice.autoUpdate)
                if (problem != null && problem.shadersOnly && problem.prepare) Ondevice.autoUpdate(this, new File(g.gameDir), new File(g.packDir), g.titleId);
                String state;
                if (problem == null) { Ui.status(st, "Ready", R.color.hp_leaf); state = STATE_READY; }
                else if (problem.playable) { Ui.status(st, "Ready · updating shaders", R.color.hp_leaf); state = STATE_READY; }
                else if (problem.legacy) { Ui.status(st, "Ready · shaders need one update", R.color.hp_accent); state = STATE_READY; }
                else { Ui.status(st, problem.label, problem.prepare ? R.color.hp_accent : R.color.hp_danger); state = problem.prepare ? STATE_BUILD : STATE_OTHER; }
                stateOf.put(g.gameDir, state);
                // The cover's Ready mark follows the state (the New pill stays until the game is played).
                if (coverBox != null) {
                    for (int i = coverBox.getChildCount() - 1; i >= 0; i--) {
                        View v = coverBox.getChildAt(i);
                        if ("ready".equals(v.getTag())) coverBox.removeViewAt(i);
                    }
                    if (STATE_READY.equals(state)) {
                        TextView mark = Ui.readyMark(this);
                        mark.setTag("ready");
                        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
                        mp.rightMargin = dp(6);
                        mp.topMargin = dp(6);
                        coverBox.addView(mark, mp);
                    }
                }
                if (problem != null && !problem.detail.isEmpty()) {   // which build IDs (or which file) the state is about
                    TextView d = Ui.small(this, problem.detail);
                    d.setTextIsSelectable(true);
                    d.setTextSize(11);
                    LinearLayout.LayoutParams dl = Ui.wrap();
                    dl.topMargin = dp(2);
                    info.addView(d, dl);
                }
                if (problem != null && problem.legacy) {   // Play stays Play; a chip says why the shaders want one more update
                    TextView n = Ui.warnChip(this, "Shaders need one update", "Shaders need one update", ShaderLibs.LEGACY_WARNING);
                    LinearLayout.LayoutParams wl = Ui.wrap();
                    wl.topMargin = dp(6);
                    info.addView(n, wl);
                }
                if (problem != null && problem.prepare && !problem.playable && !problem.legacy) {   // the tile prepares (Ondevice asks first and says what it will make)
                    primary.label = problem.shadersOnly ? "Prepare shaders" : "Prepare";
                    primary.run = () -> { if (!needAccess()) Ondevice.prepare(this, new File(g.gameDir), false); };
                }
                if (!Boolean.FALSE.equals(code)) { stateChanged(); return; }
                // A pack whose code other tools made: a small chip; its tap says what that means
                TextView n = Ui.warnChip(this, "Pack from other tools", "Pack from other tools",
                        "This game's pack was made by other tools than this app's. It usually still runs. If the game misbehaves, ⋯ › Prepare again remakes it from your dump.");
                LinearLayout.LayoutParams lp = Ui.wrap();
                lp.topMargin = dp(6);
                info.addView(n, lp);
                stateChanged();
            });
        }, "nx-pack-check").start();
    }

    /** A tile's state changed: the chips, the filter, the dock and the toolbar follow it. */
    private void stateChanged() {
        applyFilter();
        refreshChips();
        updateDock();
        refreshToolsRow();
    }

    /**
     * A game's Manage sheet (⋯ on its card, or a long press): a list of actions (its folders, its settings, its log, its saves, Prepare again for a dump), its facts
     * (title ID, folders) below, and, apart at the bottom, Remove from the list (asked first; it deletes nothing on the storage). Play never sits next to it.
     */
    private void manage(Game g) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        File save = Folders.save(this, g);
        String lp = Pack.libraryProblem(new File(g.packDir), g.titleId);
        String noProfile = Profile.missing(g.titleId, g.name);
        AlertDialog[] d = new AlertDialog[1];
        if (noProfile != null) Ui.add(box, Ui.small(this, noProfile), 0);
        // Saves: backups in <Switch2>/save-backups/<id>/, verified; a restore backs up the current save first (SaveUi, SaveStore)
        if (noProfile == null) Ui.add(box, new Ui.Setting(this, "⚙️", "Game settings", v -> { d[0].dismiss(); GameSettings.dialog(this, g); }).chevron(this).view, 0);
        Ui.add(box, new Ui.Setting(this, "📁", "Folders", v -> { d[0].dismiss(); Folders.dialog(this, g); }).chevron(this).view, 0);
        Ui.add(box, new Ui.Setting(this, "🧩", "Mods", v -> { d[0].dismiss(); ModsUi.dialog(this, g); }).value(ModsUi.summary(this, g)).chevron(this).view, 0);
        Ui.add(box, new Ui.Setting(this, "💾", "Back up saves", v -> { d[0].dismiss(); SaveUi.backup(this, g); }).value("To " + SaveUi.backups(g)).chevron(this).view, 0);
        Ui.add(box, new Ui.Setting(this, "↩️", "Restore saves", v -> { d[0].dismiss(); SaveUi.restoreList(this, g); }).chevron(this).view, 0);
        Ui.add(box, new Ui.Setting(this, "📥", "Import save", v -> { d[0].dismiss(); SaveUi.importPick(this, g); }).chevron(this).view, 0);
        if (Ondevice.isDump(new File(g.gameDir)) && noProfile == null)
            Ui.add(box, new Ui.Setting(this, "🔁", "Prepare again", v -> { d[0].dismiss(); Ondevice.prepare(this, new File(g.gameDir), true); }).value("Remakes what does not fit").chevron(this).view, 0);
        // The pack as one .zip, out and in (PackUi, PackZip): an import goes into the app's packs/<id> and is checked before it replaces anything
        Ui.add(box, new Ui.Setting(this, "📦", "Export pack…", v -> { d[0].dismiss(); PackUi.exportPick(this, g); }).value("One .zip, into a folder you pick").chevron(this).view, 0);
        if (noProfile == null)
            Ui.add(box, new Ui.Setting(this, "📲", "Import pack…", v -> { d[0].dismiss(); PackUi.importPick(this, g); }).value("A .zip or a pack folder").chevron(this).view, 0);
        Ui.add(box, new Ui.Setting(this, "📨", "Share log", v -> { d[0].dismiss(); shareLog(g.titleId); }).chevron(this).view, 0);
        TextView info = Ui.small(this, "Title ID: " + g.titleId + "\nGame: " + g.gameDir + (Nup.isNup(new File(g.gameDir)) ? " (.nup)" : "") + "\nPack: " + g.packDir
                + "\nShaders: " + (lp == null ? "present (" + BuildConfig.NX_DMSH_VK_CHAIN + ")" : lp) + "\nSaves: " + (save != null ? save.getPath() : "not set"));
        info.setTextIsSelectable(true);
        info.setTextSize(12);
        info.setPadding(dp(4), 0, dp(4), 0);
        Ui.add(box, info, 16);
        Ui.add(box, Ui.divider(this), 16, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        Ui.add(box, Ui.button(this, "Remove from list", Ui.Kind.DANGER, v -> { d[0].dismiss(); confirmRemove(g); }), 16);
        d[0] = Ui.sheet(this, g.name, box).setPositiveButton("Done", null).show();
    }

    private void openAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
        }
    }

    boolean needAccess() {
        if ((android.os.Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager())) return false;
        new AlertDialog.Builder(this).setTitle("Allow file access").setMessage("The app needs All files access to read your game dump. Allow it, then come back.")
                .setPositiveButton("Open settings", (d, w) -> openAccessSettings()).setNegativeButton("Cancel", null).show();
        return true;
    }

    void pickFolder(int request, String title) {
        Toast.makeText(this, title, Toast.LENGTH_LONG).show();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
        startActivityForResult(i, request);
    }

    /** Add game: the dump is a folder (base/, updates/) or one .nup file (NUP.md); the user says which, then the system picker opens for it */
    void addGame() {
        if (needAccess()) return;
        Ui.singleChoice(this, "Add game: your dump is…", new String[] {"A folder (with base/, and updates/ if any)", "A .nup file"}, -1, (d, w) -> {
            if (w == 0) pickFolder(PICK_GAME, "Pick your dump folder (with base/, and updates/ if any)");
            else pickNup();
        });
    }

    /** The system file picker for a .nup; its document is turned into its /storage path (PathUtil.documentToPath), as a picked folder is */
    private void pickNup() {
        Toast.makeText(this, "Pick your game's .nup file", Toast.LENGTH_LONG).show();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
        startActivityForResult(i, PICK_NUP);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (Ondevice.activityResult(this, request, result, data)) return;
        if (ModImporter.activityResult(this, request, result, data, ModImporter.pendingGame())) return;
        if (request == ReadinessActivity.REQUEST) { if (result == ReadinessActivity.FIX_DRIVER) GpuDriver.dialog(this, PICK_DRIVER); return; }   // its "Pick a GPU driver"
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == PICK_DRIVER) { GpuDriver.picked(this, data.getData()); return; }
        if (PackUi.documentResult(this, request, data.getData())) return;
        if (request == PICK_NUP) {
            String p = PathUtil.documentToPath(this, data.getData()); /* SAVE24 */
            if (p == null) { error("That file is not on this phone's storage by a path the app can read (" + data.getData() + "). Pick it from the phone's storage (☰ › the phone's name), not from Recent or Downloads."); return; }
            gamePicked(new File(p));
            return;
        }
        if (request == PICK_DLL) {
            String err = Lsfg.install(this, data.getData());
            Toast.makeText(this, err == null ? "Lossless.dll installed" : "Lossless.dll not installed: " + err, Toast.LENGTH_LONG).show();
            return;
        }
        String path = PathUtil.treeToPath(this, data.getData()); /* SAVE24 */
        if (path == null) { error("That folder is not on this phone's storage (" + data.getData() + ")."); return; }
        File dir = new File(path);
        if (Folders.activityResult(this, request, dir)) return;
        if (SaveUi.activityResult(this, request, dir)) return;
        if (PackUi.activityResult(this, request, dir)) return;
        if (request == PICK_GAME) gamePicked(dir);
        else if (request == PICK_PACK && pendingGame != null) { pendingPackPick = dir; addWithPack(pendingGame, pendingId, dir); }
    }

    /**
     * A picked game: one .nup, one dump folder (base/exefs/main.npdm or exefs/main.npdm), or a folder that holds games (PackFind.gamesIn: its .nup files and
     * dump subfolders), all of which are added (addAll); a folder with one game is that game
     */
    private void gamePicked(File game) {
        if (Nup.isNup(game) || Nup.wrongCase(game)) { nupPicked(game); return; }
        if (Pack.npdmOf(game) != null) { addAll(List.of(game), true); return; }
        List<File> found = PackFind.gamesIn(game);
        if (found.size() == 1) { gamePicked(found.get(0)); return; }
        if (found.isEmpty()) {
            error(game + " has no main.npdm (base/exefs/, updates/<version>/exefs/ or exefs/), no .nup file and no game folder in it. Pick the game's own folder, its .nup file, or the folder that holds your games.");
            return;
        }
        addAll(found, false);
    }

    /** A single .nup (NUP.md): its name and access checked here, the rest as every game (addAll) */
    private void nupPicked(File nup) {
        if (Nup.wrongCase(nup)) { error(nup.getName() + ": rename it so that its name ends in \".nup\" (lower case); the game and the tools read only that name."); return; }
        if (!nup.canRead()) { error(nup + " cannot be read. Check that All files access is on."); return; }
        addAll(List.of(nup), true);
    }

    /** What the background check of Add game found for one game */
    private static final class Pick {
        final File game;
        String id, name, error;   // error: why it cannot be added (unreadable, no profile in this APK), in a sentence
        boolean unsupported;      // no profile in this APK
        boolean dump;             // a dump Prepare starts from (Pack.isDump)
        PackFind.Found pack;      // a pack that plays now or after the automatic shader update (Folders.find), null: none
        DumpLayout.Found found;   // without a pack: the version Prepare would start from, or why it cannot (DumpLayout.find)
        String key;               // its game build (Game.key: title, version, main's build ID), null when it cannot be told
        final List<Game> others = new ArrayList<>();   // Home's entries of the same title that are another dump (GameList.others): the user decides

        Pick(File game) { this.game = game; name = game.getName(); }
    }

    /**
     * Add game for one or more games: each is identified off the main thread (a .nup's TOC is hashed) with its best pack (Folders.find: the picked folder,
     * the app's, beside the game, &lt;id&gt;-work/&lt;any&gt; above it) and checked (PackCheck.blocking), then added on the main thread. A game with a pack that plays
     * now or after the automatic shader update is added with it, with no question. single: one picked game, as before: a dump without such a pack goes to Prepare
     * (Ondevice asks first; it offers an existing pack folder or Import pack… too), a one-version folder to the pack folder picker, and a problem is one message.
     * Several (a picked folder's games): a dump without a usable pack gets a card with its Prepare button (one job at a time is the user's to start), and one
     * message sums up what was added, what this app cannot run and what needs Prepare.
     * One card per game (GameList): the same file or the same title and build replaces its entry; another dump of a title on the list is asked about (single:
     * replace it or keep both) or kept beside it (several, said in the summary)
     */
    private void addAll(List<File> picked, boolean single) {
        Toast.makeText(this, single ? "Checking " + picked.get(0).getName() + "…" : "Checking " + picked.size() + " games…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<Pick> out = new ArrayList<>();
            for (File g : picked) {
                Pick k = new Pick(g);
                out.add(k);
                if (Nup.wrongCase(g)) { k.error = g.getName() + ": rename it so that its name ends in \".nup\" (lower case)."; continue; }
                try { k.id = Pack.titleIdOf(g); } catch (IOException e) { k.error = e.getMessage(); continue; }
                String why = Profile.missing(k.id, single ? "This game" : g.getName());
                if (why != null) { k.unsupported = true; k.error = why; continue; }
                k.name = Profile.of(k.id).name;
                k.dump = Pack.isDump(g);
                String pp = Folders.pickedPack(this, k.id);
                File pd = pp == null ? null : new File(pp);
                try { if (pd != null && !Pack.read(pd).titleId.equals(k.id)) pd = null; } catch (IOException e) { pd = null; }
                k.pack = Folders.find(this, pd, g, k.id);
                if (k.pack == null) k.found = DumpLayout.find(g);   // no pack: whether Prepare can start from it (any layout), or why it cannot (another build, incomplete)
                else if (!k.pack.pack.gameVersion(g).equals(k.pack.pack.version))   // the pack's build under another version number of this dump: the same code, played as it is
                    android.util.Log.i("nxnative", "Add game: " + g.getName() + " keeps the pack's build (version " + k.pack.pack.version + ") as version " + k.pack.pack.gameVersion(g) + ": same build IDs, same code");
                k.key = Game.key(g.getPath(), k.id);   // read here, off the main thread: the add takes the keys from the cache
                List<Game> list = Game.load(this);
                for (int i : GameList.others(list, k.id, g.getPath(), k.key, Game::key)) k.others.add(list.get(i));
                android.util.Log.i("nxnative", "Add game: " + g + " (" + k.id + ", " + k.key + "): " + (k.pack == null ? "no usable pack" : "pack " + k.pack.dir + (k.pack.tier == PackFind.READY ? " (ready)" : " (shader update)"))
                        + (k.others.isEmpty() ? "" : "; " + k.others.size() + " other dump(s) of it on the list"));
            }
            runOnUiThread(() -> { if (!isFinishing()) added(out, single); });
        }, "nx-add-game").start();
    }

    private void added(List<Pick> picks, boolean single) {
        if (single) {
            Pick k = picks.get(0);
            if (k.error != null) { error(k.error); return; }
            askReplace(k.name, k.game, k.others, replace -> {
                if (k.pack != null) { addWithPack(k.game, k.id, k.pack.dir, replace); return; }
                if (replace != null) removeEntries(replace);   // the user chose this dump: the other's card goes now (nothing is deleted), this one's comes with its pack
                if (k.found != null && k.found.error == null) {
                    if (k.found.build >= 0 && k.found.build != k.found.version)
                        android.util.Log.i("nxnative", "Add game: " + k.game.getName() + " " + DumpLayout.name(k.found.version) + " is " + Profile.of(k.id).buildName(k.found.build) + " by its build IDs");
                    Ondevice.prepare(this, k.game, false);
                    return;
                }   // a dump of a supported build: Prepare makes its pack
                pendingGame = k.game;
                pendingId = k.id;
                String what = Nup.isNup(k.game) ? ".nup" : "folder";
                // Why Prepare cannot start from it (another build than this app's, an incomplete dump), plainly; a pack made elsewhere can still be picked
                String why = k.found != null && k.found.error != null ? k.found.error
                        : "No pack found for this " + what + ", and it is not a dump Prepare can start from.";
                new AlertDialog.Builder(this).setTitle(k.found != null && k.found.version < 0 && k.found.titleId != null && Profile.of(k.found.titleId) != null && !DumpLayout.versions(k.game).isEmpty()
                                ? "Another version of " + k.name : "No pack for this " + what)
                        .setMessage(why + "\n\nIf you have a pack folder made for exactly this " + what + " (with pack.tsv), you can pick it.")
                        .setPositiveButton("OK", null)
                        .setNeutralButton("Pick a pack folder", (d, w) -> pickFolder(PICK_PACK, "Pick the pack folder (android-pack, with pack.tsv)")).show();
            });
            return;
        }
        List<String> ok = new ArrayList<>(), unsupported = new ArrayList<>(), prepare = new ArrayList<>(), noPack = new ArrayList<>(), failed = new ArrayList<>(), twice = new ArrayList<>();
        for (Pick k : picks) {
            if (k.unsupported) { unsupported.add(k.game.getName() + " (" + k.id + ")"); continue; }
            if (k.error != null) { failed.add(k.error); continue; }
            if (k.pack != null) {
                String err = add(k.game, k.id, k.pack.dir, null);
                if (err == null) ok.add(k.pack.pack.name.isEmpty() ? k.name : k.pack.pack.name);
                else failed.add(k.game.getName() + ": " + err);
            } else if (k.dump) {
                cardFor(k.game, k.id);
                prepare.add(k.name);
            } else noPack.add(k.game.getName());
            if (!k.others.isEmpty() && (k.pack != null || k.dump)) twice.add(k.game.getName());
        }
        refresh();
        StringBuilder m = new StringBuilder();
        if (!ok.isEmpty()) m.append("Added: ").append(TextUtils.join(", ", ok)).append(".");
        if (!prepare.isEmpty()) m.append(m.length() > 0 ? "\n\n" : "").append("Needs Prepare: ").append(TextUtils.join(", ", prepare))
                .append(". No pack that fits was found: its card's Prepare makes one on this phone (one game at a time).");
        if (!unsupported.isEmpty()) m.append(m.length() > 0 ? "\n\n" : "").append("Not supported by this app: ").append(TextUtils.join(", ", unsupported))
                .append(". This app runs: ").append(TextUtils.join(", ", profileIds())).append(".");
        if (!noPack.isEmpty()) m.append(m.length() > 0 ? "\n\n" : "").append("No pack found: ").append(TextUtils.join(", ", noPack))
                .append(". Add it on its own to pick its pack folder.");
        if (!failed.isEmpty()) m.append(m.length() > 0 ? "\n\n" : "").append("Not added: ").append(TextUtils.join(" ", failed));
        if (!twice.isEmpty()) m.append(m.length() > 0 ? "\n\n" : "").append("Another dump of the same game was on the list already, so both cards are kept: ")
                .append(TextUtils.join(", ", twice)).append(". ⋯ › Remove from list takes one away (nothing is deleted).");
        android.util.Log.i("nxnative", "Add game: " + m.toString().replace("\n\n", " | "));
        new AlertDialog.Builder(this).setTitle(ok.isEmpty() && prepare.isEmpty() ? "No game added" : "Games added").setMessage(m).setPositiveButton("OK", null).show();
    }

    /**
     * Another dump of a game that is on the list (another file, another build or one that cannot be told): asks whether this one replaces it (its list entry
     * only; nothing is deleted) or both are kept. then gets the entries' game paths to replace, or null to keep them; nothing to ask: null at once
     */
    private void askReplace(String name, File game, List<Game> others, java.util.function.Consumer<List<String>> then) {
        if (others.isEmpty()) { then.accept(null); return; }
        List<String> dirs = new ArrayList<>();
        StringBuilder s = new StringBuilder();
        for (Game o : others) { dirs.add(o.gameDir); s.append("\n• ").append(o.gameDir); }
        new AlertDialog.Builder(this).setTitle("Replace " + name + "?")
                .setMessage("Another dump of " + name + " is on your list:" + s + "\n\nUse " + game.getName() + " instead? Only the list entry changes: no dump, pack or save is deleted.")
                .setPositiveButton("Replace", (d, w) -> then.accept(dirs))
                .setNeutralButton("Keep both", (d, w) -> then.accept(null))
                .setNegativeButton("Cancel", null).show();
    }

    /** These game paths' list entries go (exact paths, as the list keeps them); nothing on the storage changes */
    private void removeEntries(List<String> gameDirs) {
        synchronized (Game.class) {
            List<Game> list = Game.load(this);
            list.removeIf(x -> gameDirs.contains(x.gameDir));
            Game.save(this, list);
        }
        refresh();
    }

    private static List<String> profileIds() {
        List<String> ids = new ArrayList<>();
        for (Profile p : Profile.all()) ids.add(p.titleId);
        return ids;
    }

    /**
     * The list entry of a game, made when it has none: a game that still needs its pack gets a card whose pack folder is the app's packs/&lt;id&gt;, where Prepare
     * and Import pack… put it (the card says "Needs preparing" and its button prepares). An existing entry of the same game (the same file, or the same title and
     * build: GameList.matches) is kept as it is
     */
    Game cardFor(File game, String id) {
        List<Game> list = Game.load(this);
        List<Integer> same = GameList.matches(list, id, game.getPath(), Game.key(game.getPath(), id), Game::key);
        if (!same.isEmpty()) return list.get(same.get(0));
        Profile p = Profile.of(id);
        Game g = Game.put(this, new Game(id, p == null ? id : p.name, game.getPath(), AppStorage.pack(this, id).getPath()));
        refresh();
        return g;
    }

    /** Prepare's "Use an existing pack…": the picked pack folder becomes the game's (addWithPack; remembered for this title like a pack picked in Folders) */
    void pickPackFor(File game, String id) {
        pendingGame = game;
        pendingId = id;
        pickFolder(PICK_PACK, "Pick the pack folder (the one with pack.tsv and shaders/)");
    }

    private boolean addWithPack(File game, String id, File packDir) { return addWithPack(game, id, packDir, null); }

    private boolean addWithPack(File game, String id, File packDir, List<String> replace) {
        String err = add(game, id, packDir, replace);
        if (err != null) { error(err); return false; }
        refresh();
        if (packDir.equals(pendingPackPick)) Folders.pickedPack(this, id, packDir.getPath());   // a pack folder the user picked is remembered for this game's next pick and updates
        String note = "";
        String lp = Pack.libraryProblem(packDir, id);
        if (lp != null) note += " " + lp;
        String name;
        try { name = Pack.read(packDir).name; } catch (IOException e) { name = id; }
        Toast.makeText(this, "Added " + (name.isEmpty() ? id : name) + "." + note, Toast.LENGTH_LONG).show();
        return true;
    }

    /**
     * The game into the list with this pack folder (Game.put: replacing the entries of the same file or the same title and build, and those in replace, which
     * the user chose to replace); null when added, else why not in a sentence
     */
    private String add(File game, String id, File packDir, List<String> replace) {
        Pack pack;
        try { pack = Pack.read(packDir); } catch (IOException e) { return e.getMessage(); }
        if (!pack.titleId.equals(id)) return "The pack is for " + pack.titleId + ", the game " + (Nup.isNup(game) ? ".nup" : "folder") + " holds " + id + ".";
        String why = Profile.missing(id, pack.name.isEmpty() ? null : pack.name);
        if (why != null) return why;
        if (Nup.isNup(game)) {
            String romfs;
            try { romfs = pack.romfsPath(game); } catch (IOException e) { return game.getName() + " cannot be used: " + e.getMessage(); }
            if (romfs == null) return game.getName() + " has no " + pack.romfsSelector() + " with a RomFS (the pack is for version " + pack.version + ").";
        } else if (pack.romfs(game) == null) return "No RomFS in " + game + " (looked for " + pack.romfsRel + ", romfs/ and updates/<version>/romfs).";
        Game.put(this, new Game(id, pack.name.isEmpty() ? id : pack.name, game.getPath(), packDir.getPath()), replace);
        return null;
    }

    /** Remove from the list (the Manage sheet): says exactly what goes (the list entry) and what stays (the folders and the saves) */
    private void confirmRemove(Game g) {
        File save = Folders.save(this, g);
        Ui.confirmDanger(this, "Remove " + g.name + "?",
                "Only the list entry goes. Your dump, its pack and your saves" + (save != null ? " (" + save.getPath() + ")" : "") + " stay on the phone; Add game brings it back.",
                "Remove", () -> {
                    List<Game> list = Game.load(this);
                    list.removeIf(x -> x.gameDir.equals(g.gameDir));
                    Game.save(this, list);
                    refresh();
                });
    }

    void launch(Game g) {
        if (needAccess()) return;
        String why = Profile.missing(g.titleId, g.name);
        if (why != null) { error(why); return; }
        if (SaveUi.busy(g.titleId)) { error("A save backup or restore of " + g.name + " is still working: Play waits for it."); return; }
        if (PackUi.busy(g.titleId)) { error("An export or import of " + g.name + "'s pack is still working: Play waits for it."); return; }
        File gd = new File(g.gameDir);
        boolean dump = Ondevice.isDump(gd);
        Runnable pickPack = () -> { pendingGame = gd; pendingId = g.titleId; pickFolder(PICK_PACK, "Pick the pack folder (the one with pack.tsv and shaders/)"); };
        Pack p;
        try {
            p = Pack.read(new File(g.packDir));
        } catch (IOException e) {
            if (dump) packProblem(g, "The pack cannot be used: " + e.getMessage(), pickPack);
            else error(e.getMessage());
            return;
        }
        // The pack's code must be of the game build in the folder (else the game crashes at once), and of a build this app supports: a plain message, and Prepare
        // again from the dump, instead of a start that cannot work
        String bad = PackCheck.blocking(this, p, gd);
        if (bad != null) { packProblem(g, bad, pickPack); return; }
        // The host loads <pack>/shaders/v-<its DMSH_VK_CHAIN>/dmsh_vk.lib: without it the game runs but draws nothing. Say so, and offer to prepare the shaders
        // (a dump) or another pack folder
        String lp = Pack.libraryProblem(new File(g.packDir), g.titleId);
        if (lp != null && Pack.playableLibrary(new File(g.packDir), g.titleId) != null) {   // the older library plays while the update makes this version's (vka_shader.c lib_load)
            if (dump) Ondevice.autoUpdate(this, gd, new File(g.packDir), g.titleId);
            start(g);
            return;
        }
        if (lp != null && Pack.legacyLibrary(new File(g.packDir), g.titleId) != null) {   // made before versioned updates: never blocks Play, says so (the host warns in its log too)
            if (dump) Ondevice.autoUpdate(this, gd, new File(g.packDir), g.titleId);
            Toast.makeText(this, ShaderLibs.LEGACY_WARNING, Toast.LENGTH_LONG).show();
            start(g);
            return;
        }
        if (lp != null) {
            AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Shaders missing")
                    .setMessage((dump ? "Prepare " + Ondevice.shadersText(new File(g.packDir), g.titleId).replaceFirst("^Updates", "Tentang").replaceFirst("^Makes", "makes") : "Without them the game draws nothing.")
                            + "\n\n" + lp)
                    .setNeutralButton("Pick pack folder", (d, w) -> pickPack.run()).setNegativeButton("Cancel", null);
            if (dump) b.setPositiveButton("Prepare", (d, w) -> Ondevice.prepare(this, gd, false));
            else b.setPositiveButton("Start anyway", (d, w) -> start(g));
            b.show();
            return;
        }
        start(g);
    }

    /** A pack that cannot run with this game folder: why, then Prepare again from the dump (the default), or another pack folder */
    private void packProblem(Game g, String why, Runnable pickPack) {
        File gd = new File(g.gameDir);
        boolean dump = Ondevice.isDump(gd);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("The pack cannot start this game")
                .setMessage((dump ? "Prepare again fixes it from your dump, on this phone.\n\n" : "") + why + "\n\nPack: " + g.packDir)
                .setNegativeButton("Cancel", null).setNeutralButton("Pick pack folder", (d, w) -> pickPack.run());
        if (dump) b.setPositiveButton("Prepare again", (d, w) -> Ondevice.prepare(this, gd, false));
        b.show();
    }

    private void start(Game g) {
        // Jangan gerbang dari FEATURE_VULKAN_HARDWARE_VERSION sistem: HP Vulkan 1.1 bisa jalan lewat custom driver Turnip 1.3+. GameActivity.readinessHold() memeriksa driver yang benar-benar dipilih, termasuk DM_VK_DRIVER dari env.
        Game.touch(this, g);   // the entry played last is the one kept if the list ever holds this game twice
        startActivity(new Intent(this, GameActivity.class).putExtra("title_id", g.titleId).putExtra("name", g.name).putExtra("game", g.gameDir).putExtra("pack", g.packDir));
    }

    /** The overlay's master switch and its items (Overlay.rows); the main screen's switch follows the master switch */
    private void overlayItems() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Overlay.rows(this, box, null);
        Ui.sheet(this, "Overlay", box).setPositiveButton("Done", null).setOnDismissListener(d -> refreshSettings()).show();
    }

    private String resLabel() { return Prefs.windowName(Prefs.window(this), true); }

    /** Game resolution: the window size the host gives the game (DM_WINDOW), from the next start */
    private void gameRes() {
        int i = Math.max(0, java.util.Arrays.asList(Prefs.WINDOWS).indexOf(Prefs.window(this)));
        Ui.singleChoice(this, "Game resolution", Prefs.WINDOW_NAMES, i, (d, w) -> { Prefs.window(this, Prefs.WINDOWS[w]); refreshSettings(); d.dismiss(); });
    }

    /* GRAFIK13 docked/handheld: DM_OPMODE host, resolusi ikut mode */
    private void opModePick() {
        int i = Math.max(0, java.util.Arrays.asList(Prefs.OPMODES).indexOf(Prefs.opMode(this)));
        Ui.singleChoice(this, "Mode konsol", Prefs.OPMODE_NAMES, i, (d, w) -> { Prefs.opMode(this, Prefs.OPMODES[w]); refreshSettings(); d.dismiss(); });
    }
    private void resModePick(boolean docked) {
        String cur = docked ? Prefs.windowDocked(this) : Prefs.windowHandheld(this);
        int i = Math.max(0, java.util.Arrays.asList(Prefs.WINDOWS).indexOf(cur));
        Ui.singleChoice(this, docked ? "Resolusi docked" : "Resolusi handheld", Prefs.WINDOW_NAMES, i,
            (d, w) -> { if (docked) Prefs.windowDocked(this, Prefs.WINDOWS[w]); else Prefs.windowHandheld(this, Prefs.WINDOWS[w]); refreshSettings(); d.dismiss(); });
    }
    static String capLabel(int v) { return v < 0 ? "Default" : v == 0 ? "The game's own" : v + " fps"; }

    /** The frame rate cap the next start uses (Prefs.fpsCap, DM_FPS_TARGET); the in-game panel changes it while the game runs */
    private void fpsCap() {
        int cur = Prefs.fpsCap(this), n = Prefs.FPS_CAPS.length;
        String[] labels = new String[n + 1];
        labels[0] = capLabel(-1);
        int checked = 0;
        for (int k = 0; k < n; k++) {
            int v = Prefs.FPS_CAPS[k];
            labels[k + 1] = capLabel(v);
            if (v == cur) checked = k + 1;
        }
        Ui.singleChoice(this, "Frame rate cap", labels, checked, (d, w) -> { Prefs.fpsCap(this, w == 0 ? -1 : Prefs.FPS_CAPS[w - 1]); refreshSettings(); d.dismiss(); });
    }

    /** Frame generation's settings and the Lossless.dll found (or a manual pick when it is in none of the known places) */
    private void frameGen() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        File dll = Lsfg.find(this);
        Lsfg.rows(this, box, Lsfg.note + (dll != null ? "" : ". Put it in Documents/Emulation/bios or Switch2, or pick it."), () -> {});
        Ui.add(box, Ui.small(this, "Frame generation is disabled in SuryaPlay."), 10);
        Ui.sheet(this, "Frame generation", box).setPositiveButton("Done", null).setOnDismissListener(d -> refreshSettings())
                .setNeutralButton("Pick Lossless.dll", (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    startActivityForResult(i, PICK_DLL);
                }).show();
    }

    /** Preset performa: Otomatis (dari RAM) atau override manual; setelan manual user selalu menang atas preset */

    private void presetPick() {

        int checked = Math.max(0, java.util.Arrays.asList(Preset.KEYS).indexOf(Preset.override(this)));

        String[] labels = {"Otomatis (dari RAM: " + Preset.name(Preset.auto(this)) + ")", "Low (648p + FSR)", "Mid (810p + FSR)", "High (1080p)"};

        Ui.singleChoice(this, "Preset performa", labels, checked, (d, w) -> { Preset.override(this, Preset.KEYS[w]); refreshSettings(); d.dismiss(); });

    }

    @Override public void onTrimMemory(int level) {

        super.onTrimMemory(level);

        android.util.Log.i("SuryaPlay", "onTrimMemory " + level + " (launcher: tidak ada cache besar untuk dibebaskan)");

    }

    private void shareLog() { shareLog(null); }

    /** The newest log of a game (titleId), or of any run (null) */
    private void shareLog(String titleId) {
        File log = LogProvider.newest(this, titleId);
        if (log == null) { error(titleId == null ? "No log yet." : "No log of this game yet."); return; }
        Uri uri = LogProvider.uri(log);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, "nxnative log " + log.getName());
        send.setClipData(ClipData.newRawUri(log.getName(), uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "Share " + log.getName()));
    }

    void error(String msg) { new AlertDialog.Builder(this).setMessage(msg).setPositiveButton("OK", null).show(); }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus); if (focus) applyFullscreen23(); /* FULLSCREEN11 */
        if (focus) refreshSettings();   // back from a dialog (GPU driver, Folders, …)
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        fromIntent(i);
    }

    /** adb: am start -n dev.nxnative.android/.MainActivity --es game <game folder> [--es pack <pack folder>] [--es save <save folder>] [--ez run true] adds the game without
     *  the pickers (android/TESTING.md); --es add_game <folder or .nup> takes Add game's own path instead (gamePicked: all of a folder's games added, Prepare asked); save is the save folder Folders would pick for it (test runs of a play or release app keep away from the user's saves/<id>) */
    private void fromIntent(Intent i) {
        if (settingsPage && (i.hasExtra("game") || i.hasExtra("add_game") || i.hasExtra("ondevice_dump") || i.hasExtra("ondevice_pause"))) page(false);   // these act on Home's cards
        Ondevice.fromIntent(this, i);   // --es ondevice_dump <dump folder> [--ez ondevice_start true] (Ondevice)
        GpuDriver.fromIntent(this, i);   // --es gpu_driver_zip <zip> / --es gpu_driver <name | system>
        PackUi.fromIntent(this, i);   // test app: --es pack_title <id> --es pack_export <folder> | --es pack_import <zip or folder>
        String fg = i.getStringExtra("frontend_game");   // FrontendLaunch: a game it could not start at once
        if (fg != null) { fromFrontend(new File(fg)); return; }
        String ag = i.getStringExtra("add_game");   // Add game's own path for a picked folder or .nup (gamePicked), without the picker
        if (ag != null) { if (!needAccess()) gamePicked(new File(ag)); return; }
        String game = i.getStringExtra("game");
        if (game == null) return;
        File dir = new File(game);   // a game folder or a .nup (NUP.md)
        String id;
        try { id = Pack.titleIdOf(dir); } catch (IOException e) { error(e.getMessage()); return; }
        String p = i.getStringExtra("pack");
        File pack = p != null ? new File(p) : Folders.packFor(this, dir, id);
        if (pack == null) { error("No pack found for " + id + " next to " + game + "."); return; }
        if (!addWithPack(dir, id, pack)) return;
        String save = i.getStringExtra("save");
        if (save != null) Prefs.folder(this, "save_" + id, new File(save).getPath());
        if (i.getBooleanExtra("run", false)) for (Game g : games) if (GameList.samePath(g.gameDir, dir.getPath())) { launch(g); break; }
    }

    /** A game a frontend sent that needs the user (FrontendLaunch.ready): its card's Play says what is missing and offers the fix; a new game takes the steps of a picked one */
    private void fromFrontend(File game) {
        if (settingsPage) page(false);
        refresh();   // FrontendLaunch may have added its card
        if (needAccess()) return;
        for (Game g : games) if (GameList.samePath(g.gameDir, game.getPath())) { launch(g); return; }
        gamePicked(game);
    }

    @Override protected void onResume() {
        super.onResume(); applyFullscreen23(); /* FULL19 resume */
        resumed = true;
        if (sunView != null) sunView.setRunning(true);
        if (gameBox != null && Game.load(this).size() != games.size()) refresh();   // a card FrontendLaunch added while Home was in the background
        onResumeViews();
        Ondevice.resume(this);
        Updater.resume(this);

        DeviceInfo.checkVkError(this);   // kegagalan init host terakhir: dialog alasannya, sekali   // back from "Install unknown apps" with an update download waiting
    }

    private void onResumeViews() {
        if (accessCard != null) accessCard.setVisibility((android.os.Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()) ? View.GONE : View.VISIBLE);
        refreshSettings();
    }

    /** The overlay stops while the screen is covered (a game, the self-test, settings) or off */
    @Override protected void onPause() {
        resumed = false;
        if (sunView != null) sunView.setRunning(false);
        Ondevice.pause(this);
        super.onPause();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---- Settings page ----

    /* LEMON21 resolution scale + mode grafik (Emu Native) */
    private void resScalePick() {
        int i = Math.max(0, java.util.Arrays.asList(Prefs.SCALES).indexOf(Prefs.resScale(this)));
        Ui.singleChoice(this, "Resolution scale", Prefs.SCALE_NAMES, i, (d, w) -> { Prefs.resScale(this, Prefs.SCALES[w]); refreshSettings(); d.dismiss(); });
    }
    private void gfxModePick() {
        int i = Math.max(0, java.util.Arrays.asList(Prefs.GFXMODES).indexOf(Prefs.gfxMode(this)));
        Ui.singleChoice(this, "Mode grafik", Prefs.GFXMODE_NAMES, i, (d, w) -> { Prefs.gfxMode(this, Prefs.GFXMODES[w]); refreshSettings(); d.dismiss(); });
    }
    private int settingsTab23; /* TAB23 tab Settings terpilih */

    private void buildSettings(LinearLayout content) {
        accessCard = null;
        gameBox = null;
        chipViews.clear();   // the chips are Home's: a check that lands while Settings shows must not touch them
        content.addView(Ui.header(this, null, "Settings", null));

        View secGrafis23 = Ui.add(content, Ui.section(this, "Grafis"), Ui.SECTION_GAP); /* TAB23 */
        LinearLayout play = settingsCard(content);
        overlayRow = new Ui.Setting(this, "", "Overlay", v -> overlayItems())
                .toggle(this, Prefs.overlay(this), (b, on) -> { Prefs.overlay(this, on); refreshSettings(); });
        play.addView(overlayRow.view);
        Ui.Setting fsRow20 = new Ui.Setting(this, "", "Full screen", v -> {}).value(Prefs.fullscreen(this) ? "On" : "Off"); /* FULL20 */
        play.addView(fsRow20.toggle(this, Prefs.fullscreen(this), (b, on) -> { Prefs.fullscreen(this, on); fsRow20.value(on ? "On" : "Off"); applyFullscreen23(); }).view); /* FULLSCREEN11 */
        resRow = new Ui.Setting(this, "", "Resolution", v -> gameRes()).chevron(this);
        play.addView(resRow.view);
        if (!Profile.anyResolution()) resRow.view.setVisibility(View.GONE);   // no game of this APK has a window_fn or graphics_scale lever: the default would do nothing
        opRow = new Ui.Setting(this, "", "Mode konsol", v -> opModePick()).chevron(this);
        play.addView(opRow.view);
        dockResRow = new Ui.Setting(this, "", "Resolusi docked", v -> resModePick(true)).chevron(this);
        play.addView(dockResRow.view);
        handResRow = new Ui.Setting(this, "", "Resolusi handheld", v -> resModePick(false)).chevron(this);
        play.addView(handResRow.view);
        capRow = new Ui.Setting(this, "", "Frame rate cap", v -> fpsCap()).chevron(this);
        play.addView(capRow.view);

        presetRow = new Ui.Setting(this, "", "Preset performa", v -> presetPick()).chevron(this);
        play.addView(presetRow.view);
        lsfgRow = new Ui.Setting(this, "", "Frame generation", v -> frameGen()).chevron(this);
        play.addView(lsfgRow.view);
        scaleRow = new Ui.Setting(this, "", "Resolution scale", v -> resScalePick()).chevron(this);
        play.addView(scaleRow.view);
        gfxRow = new Ui.Setting(this, "", "Mode grafik", v -> gfxModePick()).chevron(this);
        play.addView(gfxRow.view);
        TextView hint = Ui.ink2Text(this, "A game's own settings (⋯ on its card) override these.", 14, 400);
        hint.setPadding(dp(4), 0, dp(4), 0);
        Ui.add(content, hint, 8);

        View secDriver23 = Ui.add(content, Ui.section(this, "Perangkat"), Ui.SECTION_GAP); /* TAB23 */
        LinearLayout sys = settingsCard(content);
        gpuRow = new Ui.Setting(this, "", "GPU driver", v -> GpuDriver.dialog(this, PICK_DRIVER)).chevron(this);   // custom GPU drivers (GpuDriver.java)
        sys.addView(gpuRow.view);
        sys.addView(new Ui.Setting(this, "", "Folders", v -> Folders.dialog(this)).value("Game, pack and save folders").chevron(this).view);   // the game, pack and save folders, kept across updates (Folders.java)

        View secBantuan23 = Ui.add(content, Ui.section(this, "Bantuan"), Ui.SECTION_GAP); /* TAB23 */
        LinearLayout help = settingsCard(content);
        help.addView(new Ui.Setting(this, "", "Readiness check", v -> startActivityForResult(new Intent(this, ReadinessActivity.class), ReadinessActivity.REQUEST))
                .value("Can this phone run your games?").chevron(this).view);   // (ReadinessActivity.java)
        help.addView(new Ui.Setting(this, "", "Graphics self-test", v -> startActivity(new Intent(this, SelftestActivity.class))).value("Needs no game").chevron(this).view);
        help.addView(new Ui.Setting(this, "", "Share log", v -> shareLog()).value("The newest log").chevron(this).view);

        help.addView(new Ui.Setting(this, "", "Export GPU report", v -> DeviceInfo.shareReport(this)).value("GPU, Vulkan, format, preset (JSON)").chevron(this).view);

        View secLanjutan23 = Ui.add(content, Ui.section(this, "Lanjutan"), Ui.SECTION_GAP); /* TAB23 */
        LinearLayout adv = settingsCard(content);
        adv.addView(new Ui.Setting(this, "", "Reset overlay & frame rate cap", v -> Ui.confirmDanger(this,
                "Reset overlay & frame rate cap?", "Overlay dimatikan dan frame rate cap kembali ke Default. Pengaturan per game, folder, dan save tidak diubah.",
                "Reset", () -> { Prefs.overlay(this, false); Prefs.fpsCap(this, -1); refreshSettings(); }))
                .value("Kembali ke default aman").chevron(this).view);

        View secTentang23 = Ui.add(content, Ui.section(this, "Tentang"), Ui.SECTION_GAP); /* TAB23 */
        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.VERTICAL);
        about.setBackground(Ui.cardBackground(this));
        about.setPadding(dp(8), dp(8), dp(8), dp(8));
        Ui.add(content, about, 8);
        LinearLayout tag = Ui.wordmark(this, 14, BuildConfig.VERSION_NAME);
        tag.setBackground(Ui.round(0x29FF1F3D, 0, 0, 0));
        tag.setPadding(dp(10), dp(6), dp(10), dp(6));
        about.addView(tag, Ui.wrap());
        StringBuilder ids = new StringBuilder();
        for (Profile p : Profile.all()) ids.append(ids.length() == 0 ? "" : ", ").append(p.titleId);
        TextView t = Ui.small(this, "Title IDs: " + ids + "\nSuryaPlay (MIT nxnative core by seedds). LSFG from Eden (GPL-3.0). Fitur Lemon (GPL-3.0), Emu Native/Peanuts Native (GPL-3.0), cheat Mistel (MIT): lihat THIRD_PARTY_NOTICES.md." + (BuildConfig.NX_LSFG ? "" : " Built without LSFG."));
        t.setTextIsSelectable(true);
        Ui.add(about, t, 10);
        updateRow = new Ui.Setting(this, "", "Check for updates", v -> Updater.checkNow(this)).chevron(this);
        about.addView(updateRow.view);

        about.addView(new Ui.Setting(this, "", "Riwayat versi", v -> WhatsNew.showAll(this)).value("Apa yang baru di tiap versi").chevron(this).view);

        about.addView(new Ui.Setting(this, "", "Version history", v -> WhatsNew.showAll(this)).value("What is new in each version").chevron(this).view);
        /* TAB23: tab Settings, satu grup tampil, tidak menumpuk ke bawah */
        {
            final String[] tabNames23 = {"Grafis", "Driver", "Bantuan", "Lanjutan", "Tentang"};
            final View[][] tabGroups23 = {
                    {secGrafis23, play, hint},
                    {secDriver23, sys},
                    {secBantuan23, help},
                    {secLanjutan23, adv},
                    {secTentang23, about}};
            LinearLayout tabRow23 = new LinearLayout(this);
            tabRow23.setOrientation(LinearLayout.HORIZONTAL);
            tabRow23.setPadding(dp(2), dp(4), dp(2), dp(4));
            HorizontalScrollView tabScroll23 = new HorizontalScrollView(this);
            tabScroll23.setHorizontalScrollBarEnabled(false);
            tabScroll23.addView(tabRow23);
            final TextView[] tabChips23 = new TextView[tabNames23.length];
            for (int k = 0; k < tabNames23.length; k++) {
                final int idx23 = k;
                TextView chip23 = new TextView(this);
                chip23.setText(tabNames23[k]);
                chip23.setTextSize(13);
                chip23.setTypeface(Ui.face(600));
                chip23.setGravity(Gravity.CENTER);
                chip23.setMinHeight(dp(48));
                chip23.setPadding(dp(16), dp(8), dp(16), dp(8));
                LinearLayout.LayoutParams clp23 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp23.rightMargin = dp(8);
                chip23.setLayoutParams(clp23);
                chip23.setOnClickListener(v -> {
                    settingsTab23 = idx23;
                    for (int m = 0; m < tabGroups23.length; m++) {
                        for (View gv23 : tabGroups23[m])
                            if (gv23 != null) gv23.setVisibility(m == idx23 ? View.VISIBLE : View.GONE);
                        tabChips23[m].setBackground(Ui.round(m == idx23 ? 0xFFC92A41 : 0xFFFFFFFF, dp(20), 0xFFE3A5AF, dp(1)));
                        tabChips23[m].setTextColor(m == idx23 ? 0xFFFFFFFF : 0xFF1C2030);
                    }
                    if (scrollView != null) scrollView.scrollTo(0, 0);
                });
                tabChips23[k] = chip23;
                tabRow23.addView(chip23);
            }
            content.addView(tabScroll23, 1);
            if (settingsTab23 < 0 || settingsTab23 >= tabNames23.length) settingsTab23 = 0;
            tabChips23[settingsTab23].performClick();
        }
        refreshSettings();
    }

    /** A settings group's card of rows, under its section label */
    private LinearLayout settingsCard(LinearLayout content) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.cardBackground(this));
        l.setPadding(dp(8), dp(8), dp(8), dp(8));
        return Ui.add(content, l, 8);
    }

    /** The settings rows' current values (after a dialog, on resume) */
    private void refreshSettings() {
        if (overlayRow == null) return;
        if (updateRow != null) updateRow.value("SuryaPlay " + Updater.version(this) + (Updater.available(this) ? "" : " · release app only"));
        boolean ov = Prefs.overlay(this);
        if (overlayRow.toggle.isChecked() != ov) overlayRow.toggle.setChecked(ov);
        int n = 0;
        for (String[] it : Overlay.ITEMS) if (Prefs.overlayItem(this, it[0])) n++;
        overlayRow.value(ov ? "On · " + n + " of " + Overlay.ITEMS.length + " items" : "Off");
        resRow.value(resLabel());
        if (opRow != null) opRow.value(Prefs.opModeName(Prefs.opMode(this))); if (dockResRow != null) dockResRow.value(Prefs.windowName(Prefs.windowDocked(this), true)); if (handResRow != null) handResRow.value(Prefs.windowName(Prefs.windowHandheld(this), true)); /* CRASH18 guard null */
        if (capRow != null) capRow.value(capLabel(Prefs.fpsCap(this)));

        if (presetRow != null) presetRow.value(Preset.label(this));
        if (scaleRow != null) scaleRow.value(Prefs.resScale(this) + "x");
        if (gfxRow != null) gfxRow.value(Prefs.gfxModeName(Prefs.gfxMode(this)));
        if (lsfgRow != null) lsfgRow.value(!BuildConfig.NX_LSFG ? "Not in this build" : Lsfg.on(this) ? "On · " + Lsfg.multiplier(this) + "x" + (Lsfg.find(this) == null ? " · Lossless.dll missing" : "") : "Off");
        GpuDriver.Info d = GpuDriver.selected(this);
        if (gpuRow != null) gpuRow.value(d == null ? "Perangkat" : d.label());
    }
}


