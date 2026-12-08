package dev.nxnative.android;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

/**
 * Home's floating dock: a dark surface pill above the bottom navigation with the tools that act on the game list (Find, Sort, View, Build all).
 * It shows only the tools that apply right now (Find and Sort need more than one game; Build all needs a game that wants preparing) and slides away
 * while the list scrolls down, back when it scrolls up. Find turns the dock into a search field that filters the list as you type.
 * The activity owns when the dock is there (a phone in portrait, on Home, with games); this view only owns its own look and motion.
 */
public final class HomeDock extends FrameLayout {
    /** What the dock's buttons do (the activity). */
    interface Listener {
        void onFind();
        void onSort();
        void onView();
        void onBuildAll();
        void onQuery(String q);
        void onSearchClosed();
    }

    private final Listener listener;
    private final LinearLayout bar;        // the buttons
    private final LinearLayout searchRow;  // the search field (in place of the buttons)
    private final EditText search;
    private boolean shown = true;          // on screen (vs slid away)
    private boolean searching;
    private boolean lastFind, lastSort, lastView, lastBuildAll, lastViewIsGrid, haveLast;

    public HomeDock(Context c, Listener listener) {
        super(c);
        Ui.init(c);
        this.listener = listener;
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(Ui.round(Ui.PAPER, Ui.dp(c, 20), Ui.cardStroke(c), Ui.dp(c, 1)));
        bar.setElevation(Ui.dp(c, 6));
        int p = Ui.dp(c, 8);
        bar.setPadding(Ui.dp(c, 18), p, Ui.dp(c, 18), Ui.dp(c, 6));
        addView(bar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        searchRow = new LinearLayout(c);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setBackground(Ui.round(Ui.PAPER, Ui.dp(c, 20), Ui.cardStroke(c), Ui.dp(c, 1)));
        searchRow.setElevation(Ui.dp(c, 6));
        searchRow.setPadding(Ui.dp(c, 18), p, Ui.dp(c, 18), Ui.dp(c, 6));
        searchRow.setVisibility(GONE);
        search = new EditText(c);
        search.setHint("Find a game");
        search.setTextSize(17);
        search.setTextColor(Ui.ink(c));
        search.setHintTextColor(Ui.ink2(c));
        search.setTypeface(Ui.face(400));
        search.setSingleLine(true);
        search.setBackground(Ui.round(Ui.SURFACE_2, Ui.dp(c, 14), Ui.GOLD, Ui.dp(c, 1)));
        int ep = Ui.dp(c, 16);
        search.setPadding(ep, 0, ep, 0);
        search.setMinimumHeight(Ui.dp(c, 52));
        search.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int n, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int n) {}
            @Override public void afterTextChanged(Editable s) { listener.onQuery(s.toString()); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        searchRow.addView(search, sp);
        ImageView close = new ImageView(c);
        close.setImageDrawable(Ui.iconRaw(c, R.drawable.ic_close, Ui.ink2(c)));
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setBackground(Ui.ripple(c, Ui.round(0, Ui.dp(c, 22), 0, 0)));
        close.setContentDescription("Close search");
        close.setClickable(true);
        close.setFocusable(true);
        close.setOnClickListener(v -> hideSearch());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44));
        cp.leftMargin = Ui.dp(c, 8);
        searchRow.addView(close, cp);
        addView(searchRow, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Which buttons show, and which view the View button switches to (its icon is the view it goes to). No-op when nothing changed. */
    public void setActions(boolean find, boolean sort, boolean view, boolean buildAll, boolean viewIsGrid) {
        if (haveLast && find == lastFind && sort == lastSort && view == lastView && buildAll == lastBuildAll && viewIsGrid == lastViewIsGrid) return;
        haveLast = true;
        lastFind = find; lastSort = sort; lastView = view; lastBuildAll = buildAll; lastViewIsGrid = viewIsGrid;
        bar.removeAllViews();
        if (find) bar.addView(Ui.homeAction(getContext(), R.drawable.ic_search, "Find", v -> listener.onFind()));
        if (sort) bar.addView(Ui.homeAction(getContext(), R.drawable.ic_sort, "Sort", v -> listener.onSort()));
        if (view) bar.addView(Ui.homeAction(getContext(), viewIsGrid ? R.drawable.ic_view_list : R.drawable.ic_view_grid, "View", v -> listener.onView()));
        if (buildAll) bar.addView(Ui.homeAction(getContext(), R.drawable.ic_build, "Build all", v -> listener.onBuildAll()));
        bar.setVisibility(bar.getChildCount() == 0 ? GONE : VISIBLE);
    }

    /** Slides the dock in (from below, fading). */
    public void show() {
        if (shown && getVisibility() == VISIBLE) return;
        shown = true;
        setVisibility(VISIBLE);
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            setAlpha(0f);
            setTranslationY(getHeight() + Ui.dp(getContext(), 32));
            animate().alpha(1f).translationY(0f).setDuration(200).start();
        } else {
            setAlpha(1f);
            setTranslationY(0f);
        }
    }

    /** Slides the dock out (down, fading), then hides it. */
    public void hide() {
        if (!shown) return;
        shown = false;
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            animate().alpha(0f).translationY(getHeight() + Ui.dp(getContext(), 32)).setDuration(240)
                    .withEndAction(() -> { if (!shown) setVisibility(GONE); }).start();
        } else {
            setVisibility(GONE);
        }
    }

    /** The search field, in place of the buttons (Find). The keyboard opens on it. */
    public void showSearch(String query) {
        if (searching) return;
        searching = true;
        bar.setVisibility(GONE);
        searchRow.setVisibility(VISIBLE);
        if (query != null && !query.equals(search.getText().toString())) search.setText(query);
        search.requestFocus();
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT);
    }

    /** Back to the buttons (the ×, or the activity). The query is cleared. */
    public void hideSearch() {
        if (!searching) return;
        searching = false;
        if (search.getText().length() > 0) search.setText("");
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        searchRow.setVisibility(GONE);
        bar.setVisibility(bar.getChildCount() == 0 ? GONE : VISIBLE);
        listener.onSearchClosed();
    }

    public boolean isSearching() { return searching; }
}
