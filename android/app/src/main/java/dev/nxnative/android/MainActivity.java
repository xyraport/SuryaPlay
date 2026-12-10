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
    private Ui.Setting overlayRow, resRow, capRow, lsfgRow, gpuRow, updateRow;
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
    private LinearLayout homeContent;   // Home's column (the wide screens' search row goes under its header)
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

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Ui.init(this);
        if (saved != null) settingsPage = saved.getBoolean("settings");
        sortMode = Prefs.of(this).getInt("home_sort", SORT_ADDED);
        viewMode = Prefs.of(this).getInt("home_view", VIEW_GRID);
        filterMode = Prefs.of(this).getInt("home_filter", FILTER_ALL);
        frame = new FrameLayout(this);
        frame.setBackground(Ui.background(this));   // the living gradient (Ui.background), not a flat color
        setContentView(frame);
        build();
        if (saved == null) fromIntent(getIntent());
        Updater.onStart(this);   // the release app: a newer release on GitHub opens the update popup (once per process start: not on a resume or a rotation)
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("settings", settingsPage);
    }

    /** Rotation, a window resize: the same page again */
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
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
        boolean want = !settingsPage;
        if (!want) {
            if (fab != null) { frame.removeView(fab); fab = null; }
            updateScrollMargin();
            return;
        }
        if (fab == null) {
            ImageView b = new ImageView(this);
            b.setImageDrawable(Ui.iconRaw(this, R.drawable.ic_add, 0xFF1A1405));
            b.setScaleType(ImageView.ScaleType.CENTER);
            b.setBackground(Ui.ripple(this, Ui.round(Ui.GOLD, dp(18), 0, 0)));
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
        if (contentW >= 700) return 4;
        if (contentW >= 540) return 3;
        return 2;
    }

    /** Bottom navigation: a floating white pill (Library | Settings) with an icon and a label per item, hovering above the content */
    private void addNavBar() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setBackground(Ui.round(Ui.PAPER, dp(20), Ui.cardStroke(this), dp(1)));
        pill.setPadding(dp(6), dp(6), dp(6), dp(6));
        pill.setElevation(dp(8));
        pill.addView(navItem(R.drawable.ic_play, "Library", !settingsPage, v -> page(false)), Ui.weight());
        pill.addView(navItem(R.drawable.ic_settings, "Settings", settingsPage, v -> page(true)), Ui.weight());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.leftMargin = dp(20);
        lp.rightMargin = dp(20);
        lp.bottomMargin = dp(16);
        frame.addView(pill, lp);
        updateScrollMargin();   // clear of the floating pill (and the dock, when there is one)
    }

    /** One item of the floating pill: icon + label, filled maroon when active, quiet ink when not */
    private View navItem(int drawable, String label, boolean active, View.OnClickListener l) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(16), dp(12), dp(16), dp(12));
        int fg = active ? Ui.GOLD : Ui.ink2(this);
        item.setBackground(Ui.ripple(this, Ui.round(active ? Ui.SURFACE_2 : 0x00000000, dp(14), 0, 0)));
        ImageView ic = new ImageView(this);
        ic.setImageDrawable(Ui.iconRaw(this, drawable, fg));
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(ic, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(14);
        t.setTypeface(Ui.face(700));
        t.setTextColor(fg);
        t.setSingleLine(true);
        LinearLayout.LayoutParams tp = Ui.wrap();
        tp.leftMargin = dp(8);
        item.addView(t, tp);
        item.setClickable(true);
        item.setFocusable(true);
        item.setOnClickListener(l);
        item.setContentDescription(label);
        return item;
    }

    private void buildHome(LinearLayout content) {
        homeContent = content;
        overlayRow = null;
        homeQuery = "";
        content.addView(homeHeader());
        Ui.add(content, toolsRow(), 16);
        accessCard = accessCard();
        Ui.add(content, accessCard, 16);
        Ondevice.attach(this, content, content.getChildCount());   // a game being prepared and its progress (hidden when there is none)
        fixGap(content, Ui.GAP);
        Ui.add(content, chipsRow(), 16);
        homeHint = Ui.ink2Text(this, "Tap a game to play it.", 13, 400);
        homeHint.setPadding(dp(4), 0, dp(4), 0);
        Ui.add(content, homeHint, 6);
        gameBox = new LinearLayout(this);
        gameBox.setOrientation(LinearLayout.VERTICAL);
        Ui.add(content, gameBox, 16);
        refresh();
    }

    /** Home's header, 56 dp: the SuryaPlay mark, the name and the build. No tools here (Peanuts puts them in the header) — they live in the toolbar row under it, Settings lives in the bottom nav, and Add game is a floating button. */
    private View homeHeader() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout h = Ui.row(this);
        h.setMinimumHeight(dp(56));
        h.addView(Ui.badge(this, 40));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(8), 0);
        TextView t = Ui.inkText(this, "SuryaPlay", 22, 800);
        t.setLetterSpacing(-0.01f);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setAccessibilityHeading(true);
        col.addView(t);
        TextView s = Ui.ink2Text(this, "Versi " + BuildConfig.VERSION_NAME, 11, 600);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(s);
        h.addView(col, Ui.weight());
        wrap.addView(h);
        return wrap;   // v2: no accent bar under the brand header; the sun glow carries the identity
    }

    /** The toolbar row under the header: Find, Sort, View, FAQ, and Build all when a game wants preparing. One row, left-aligned, scrollable if it ever outgrows the screen — not Peanuts' header tools, not a floating dock. Settings is not here; it lives in the bottom nav. */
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
            chip.setTextColor(sel ? 0xFF1A1405 : Ui.INK_2);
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
        faq(box, "Tentang rilis ini", "SuryaPlay untuk MotoGP 19, 20, dan 24. Berikut cara menambahkan game, perbaikan yang sudah masuk, dan masalah yang masih ada pada rilis ini.");
        faq(box, "Bagaimana cara menambahkan game?", "Gunakan Add game, lalu pilih folder dump (yang berisi base/, dan updates/ bila ada) atau file .nup game Anda. Jalur rilis yang dianjurkan adalah Import pack: pack yang sudah dibangun di PC diimpor ke HP. Prepare langsung di HP belum dianjurkan karena belum berjalan andal.");
        faq(box, "Sudah diperbaiki", "\u2022 MotoGP 19: livery mode Career sudah diperbaiki \u2014 setelan pembalap dan motor tampil berwarna.\n\u2022 Aspal lintasan tampil terang dan normal saat balapan.\n\u2022 Efek pelangi pada livery mode Career sudah tidak muncul.\n\u2022 Batas 30 fps sudah dibuka.\n\u2022 Profil grafis ringan tersedia (resolusi, bayangan, dan anti-aliasing dapat diatur).");
        faq(box, "Masalah yang masih ada (MotoGP 20 dan 24)", "\u2022 Setelan pembalap (suit) masih tampil hitam pada mode Career.\n\u2022 Muka pembalap tampak putih pucat pada scene pre-race; saat balapan tampil normal.\n\u2022 Performa masih berat \u2014 fps berkisar 20\u201327 saat balapan, dapat turun hingga 7 di scene pit, dan dapat drop parah saat pembalap jatuh.\n\u2022 Mode fullscreen 1600x720 belum tersedia \u2014 tampilan tetap 1280x720.\n\u2022 Nama game dapat tampil dengan karakter yang rusak. MotoGP 24: custom suit Career noise, sebagian livery mod abu-abu.");
        faq(box, "Di mana save saya?", "Settings \u203a Perangkat \u203a Folders menunjukkan folder save. Menu \u22ef pada kartu game dapat membackup dan memulihkan save.");
        faq(box, "Terjadi error, apa yang harus dilakukan?", "Buka Settings \u203a Bantuan \u203a Share log untuk mengirim log terbaru, atau menu \u22ef pada kartu game \u203a Share log untuk log game tersebut.");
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
        return c;
    }

    /** Home's games: a heading with the count over the grid of square tiles (or compact rows, on the View button); with none, a single card that says what to do */
    void refresh() {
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
            gameBox.addView(emptyCard());
            if (homeHint != null) homeHint.setVisibility(View.GONE);
            refreshChips();
            updateDock();
            return;
        }
        if (homeHint != null) homeHint.setVisibility(View.VISIBLE);
        List<Game> shown = new ArrayList<>(games);
        sortGames(shown);
        gameBox.addView(Ui.section(this, "Your games · " + games.size()));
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
                View tile = gameTile(shown.get(k));
                LinearLayout.LayoutParams lp = Ui.weight();
                if (k % cols != 0) lp.leftMargin = dp(Ui.GAP);
                row.addView(tile, lp);
                rowList.add(tile);
            }
            // An incomplete last row: invisible placeholders keep its tiles at their column width.
            int rem = shown.size() % cols;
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
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170));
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
        TextView name = Ui.inkText(this, g.name, 15, 700);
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
        TextView name = Ui.inkText(this, g.name, 16, 700);
        name.setSingleLine(true);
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
            String p = PathUtil.documentToPath(data.getData());
            if (p == null) { error("That file is not on this phone's storage by a path the app can read (" + data.getData() + "). Pick it from the phone's storage (☰ › the phone's name), not from Recent or Downloads."); return; }
            gamePicked(new File(p));
            return;
        }
        if (request == PICK_DLL) {
            String err = Lsfg.install(this, data.getData());
            Toast.makeText(this, err == null ? "Lossless.dll installed" : "Lossless.dll not installed: " + err, Toast.LENGTH_LONG).show();
            return;
        }
        String path = PathUtil.treeToPath(data.getData());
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
        super.onWindowFocusChanged(focus);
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
        super.onResume();
        resumed = true;
        if (sunView != null) sunView.setRunning(true);
        if (gameBox != null && Game.load(this).size() != games.size()) refresh();   // a card FrontendLaunch added while Home was in the background
        onResumeViews();
        Ondevice.resume(this);
        Updater.resume(this);   // back from "Install unknown apps" with an update download waiting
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

    private void buildSettings(LinearLayout content) {
        accessCard = null;
        gameBox = null;
        chipViews.clear();   // the chips are Home's: a check that lands while Settings shows must not touch them
        content.addView(Ui.header(this, null, "Settings", null));

        Ui.add(content, Ui.section(this, "Grafis & Performa"), Ui.SECTION_GAP);
        LinearLayout play = settingsCard(content);
        overlayRow = new Ui.Setting(this, "", "Overlay", v -> overlayItems())
                .toggle(this, Prefs.overlay(this), (b, on) -> { Prefs.overlay(this, on); refreshSettings(); });
        play.addView(overlayRow.view);
        resRow = new Ui.Setting(this, "", "Resolution", v -> gameRes()).chevron(this);
        play.addView(resRow.view);
        if (!Profile.anyResolution()) resRow.view.setVisibility(View.GONE);   // no game of this APK has a window_fn or graphics_scale lever: the default would do nothing
        capRow = new Ui.Setting(this, "", "Frame rate cap", v -> fpsCap()).chevron(this);
        play.addView(capRow.view);
        lsfgRow = new Ui.Setting(this, "", "Frame generation", v -> frameGen()).chevron(this);
        play.addView(lsfgRow.view);
        TextView hint = Ui.ink2Text(this, "A game's own settings (⋯ on its card) override these.", 14, 400);
        hint.setPadding(dp(4), 0, dp(4), 0);
        Ui.add(content, hint, 8);

        Ui.add(content, Ui.section(this, "Perangkat"), Ui.SECTION_GAP);
        LinearLayout sys = settingsCard(content);
        gpuRow = new Ui.Setting(this, "", "GPU driver", v -> GpuDriver.dialog(this, PICK_DRIVER)).chevron(this);   // custom GPU drivers (GpuDriver.java)
        sys.addView(gpuRow.view);
        sys.addView(new Ui.Setting(this, "", "Folders", v -> Folders.dialog(this)).value("Game, pack and save folders").chevron(this).view);   // the game, pack and save folders, kept across updates (Folders.java)

        Ui.add(content, Ui.section(this, "Bantuan"), Ui.SECTION_GAP);
        LinearLayout help = settingsCard(content);
        help.addView(new Ui.Setting(this, "", "Readiness check", v -> startActivityForResult(new Intent(this, ReadinessActivity.class), ReadinessActivity.REQUEST))
                .value("Can this phone run your games?").chevron(this).view);   // (ReadinessActivity.java)
        help.addView(new Ui.Setting(this, "", "Graphics self-test", v -> startActivity(new Intent(this, SelftestActivity.class))).value("Needs no game").chevron(this).view);
        help.addView(new Ui.Setting(this, "", "Share log", v -> shareLog()).value("The newest log").chevron(this).view);

        Ui.add(content, Ui.section(this, "Lanjutan"), Ui.SECTION_GAP);
        LinearLayout adv = settingsCard(content);
        adv.addView(new Ui.Setting(this, "", "Reset overlay & frame rate cap", v -> Ui.confirmDanger(this,
                "Reset overlay & frame rate cap?", "Overlay dimatikan dan frame rate cap kembali ke Default. Pengaturan per game, folder, dan save tidak diubah.",
                "Reset", () -> { Prefs.overlay(this, false); Prefs.fpsCap(this, -1); refreshSettings(); }))
                .value("Kembali ke default aman").chevron(this).view);

        Ui.add(content, Ui.section(this, "Tentang"), Ui.SECTION_GAP);
        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.VERTICAL);
        about.setBackground(Ui.cardBackground(this));
        about.setPadding(dp(8), dp(8), dp(8), dp(8));
        Ui.add(content, about, 8);
        TextView tag = Ui.cardChip(this, Prefs.buildTag(this).replace("SuryaPlay test", "SuryaPlay"));   // the app is SuryaPlay, not "SuryaPlay test" (the launcher label still needs its own change: AndroidManifest / build.gradle, see CATATAN.txt)
        tag.setTextIsSelectable(true);
        about.addView(tag, Ui.wrap());
        StringBuilder ids = new StringBuilder();
        for (Profile p : Profile.all()) ids.append(ids.length() == 0 ? "" : ", ").append(p.titleId);
        TextView t = Ui.small(this, "Title IDs: " + ids + "\nSuryaPlay (MIT nxnative core by seedds). LSFG from Eden (GPL-3.0)." + (BuildConfig.NX_LSFG ? "" : " Built without LSFG."));
        t.setTextIsSelectable(true);
        Ui.add(about, t, 10);
        updateRow = new Ui.Setting(this, "", "Check for updates", v -> Updater.checkNow(this)).chevron(this);
        about.addView(updateRow.view);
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
        updateRow.value("SuryaPlay " + Updater.version(this) + (Updater.available(this) ? "" : " · release app only"));
        boolean ov = Prefs.overlay(this);
        if (overlayRow.toggle.isChecked() != ov) overlayRow.toggle.setChecked(ov);
        int n = 0;
        for (String[] it : Overlay.ITEMS) if (Prefs.overlayItem(this, it[0])) n++;
        overlayRow.value(ov ? "On · " + n + " of " + Overlay.ITEMS.length + " items" : "Off");
        resRow.value(resLabel());
        capRow.value(capLabel(Prefs.fpsCap(this)));
        lsfgRow.value(!BuildConfig.NX_LSFG ? "Not in this build" : Lsfg.on(this) ? "On · " + Lsfg.multiplier(this) + "x" + (Lsfg.find(this) == null ? " · Lossless.dll missing" : "") : "Off");
        GpuDriver.Info d = GpuDriver.selected(this);
        gpuRow.value(d == null ? "Perangkat" : d.label());
    }
}

