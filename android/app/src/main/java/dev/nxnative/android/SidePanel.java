package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The in-game panel: slides in from the right over the running game, which goes on behind it. It holds the frame rate cap (Native.fpsCapSet), frame generation
 * (Lsfg.rows, Native.frameGenSet), FSR 1 upscaling (Fsr.rows), the overlay's items (Overlay.rows), the on-screen controls' rows (TouchControls.controlRows) and Stop. Every change applies at once,
 * without going back to the launcher, and is kept for the next start. Opened by Back (the phone's button or its edge swipe), a long press on the on-screen controls'
 * show / hide button, or a gamepad's Home / guide button (KEYCODE_BUTTON_MODE); closed the same ways, by a tap beside it, or by B on a gamepad, whose D-pad and A move
 * through it meanwhile (GameActivity.dispatchKeyEvent).
 */
final class SidePanel extends FrameLayout {
    private final Activity act;
    private final LinearLayout box;
    private final View sheet;
    private final java.util.function.Consumer<LinearLayout> fill;
    private TextView fpsNow, lsfgNow;
    private RadioGroup caps;
    private boolean open;
    private final Runnable tick = this::refresh;

    SidePanel(Activity a, java.util.function.Consumer<LinearLayout> fill) {
        super(a);
        act = a;
        this.fill = fill;
        float dp = getResources().getDisplayMetrics().density;
        View scrim = new View(a);
        scrim.setBackgroundColor(0x66000000);
        scrim.setOnClickListener(v -> close());
        addView(scrim, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(16 * dp); // ui18 panel ringkas
        box.setPadding(p, p, p, p); /* UIFIX1 */
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(0xF20B0B0E);
        sv.setFillViewport(true);
        sv.addView(box, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        int w = Math.round(Math.min(420 * dp, a.getResources().getDisplayMetrics().widthPixels * 0.52f));
        addView(sv, new LayoutParams(w, LayoutParams.MATCH_PARENT, Gravity.END));
        sheet = sv;
        setVisibility(GONE);
    }


    /* UIFIX1: wrap text, radio rows share width, no right-edge clipping */
    private void fixTree(android.view.View v) {
        float dp = getResources().getDisplayMetrics().density;
        if (v instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) v;
            tv.setSingleLine(false); tv.setEllipsize(null); tv.setMaxLines(4);
            if (tv.getTextSize() / dp > 13) tv.setTextSize(12);
            tv.setPadding(tv.getPaddingLeft(), tv.getPaddingTop(), Math.round(6*dp), tv.getPaddingBottom());
        }
        if (v instanceof android.widget.RadioGroup && ((android.widget.RadioGroup)v).getOrientation() == android.widget.LinearLayout.HORIZONTAL) {
            android.widget.RadioGroup g = (android.widget.RadioGroup) v;
            for (int i=0;i<g.getChildCount();i++) {
                android.view.View c=g.getChildAt(i);
                android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(0,0,Math.round(4*dp),Math.round(4*dp)); c.setLayoutParams(lp);
                if (c instanceof android.widget.TextView) ((android.widget.TextView)c).setTextSize(11);
            }
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for (int i=0;i<g.getChildCount();i++) fixTree(g.getChildAt(i));
        }
    }
    boolean isOpen() { return open; }
    void toggle() { if (open) close(); else open(); }

    void open() {
        if (open) return;
        open = true;
        box.removeAllViews();
        build(); fixTree(box);
        setVisibility(VISIBLE);
        sheet.setTranslationX(sheet.getLayoutParams().width);
        sheet.animate().translationX(0).setDuration(180).start();
        box.post(() -> { View f = box.focusSearch(View.FOCUS_DOWN); if (f != null) f.requestFocus(); else box.requestFocus(); });
        removeCallbacks(tick);
        refresh();
    }

    void close() {
        if (!open) return;
        open = false;
        sheet.animate().translationX(sheet.getLayoutParams().width).setDuration(150).withEndAction(() -> { if (!open) setVisibility(GONE); }).start();
    }

    /** A gamepad key while the panel is open: B closes it, A presses what has focus, the D-pad moves the focus (the view system's own handling) */
    boolean padKey(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_B) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_A) {
            View f = findFocus();
            if (e.getAction() == KeyEvent.ACTION_UP && f != null) f.performClick();
            return true;
        }
        return false;
    }

    private TextView head(String t) {
        // panel gaming: section // Orbitron merah-putih gaya home
        TextView h = new TextView(act);
        android.text.SpannableString ss = new android.text.SpannableString("// " + t.toUpperCase(java.util.Locale.ROOT));
        ss.setSpan(new android.text.style.ForegroundColorSpan(Ui.GOLD), 0, 2, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        h.setText(ss);
        h.setTextColor(0xFFF4F4F7);
        h.setTypeface(Ui.faceDisplay(700));
        h.setLetterSpacing(0.14f);
        h.setTextSize(11);
        h.setPadding(0, Math.round(10 * getResources().getDisplayMetrics().density), 0, 0);
        box.addView(h);
        return h;
    }

    private TextView note(String t) {
        TextView n = new TextView(act);
        n.setText(t);
        n.setTextSize(11);
        n.setTypeface(Ui.face(500));
        n.setTextColor(0xFFB8B8C4);
        box.addView(n);
        return n;
    }

    /** The running game's title ID (GameActivity's intent): the panel's settings are that game's own */
    private String game() { return String.valueOf(act.getIntent().getStringExtra("title_id")); }

    
    /* UIFIXALL1 */
    private void fixAll(android.view.View v){
        /* KONTRAS9 panel gelap: tombol/checkbox latar gelap, teks putih kebaca */
        if(v instanceof android.widget.Button || v instanceof android.widget.CheckBox){ v.setBackground(new ChamferDrawable(0xFF1D1D25, 0xFF3A3A46, Math.round(12*getResources().getDisplayMetrics().density), Math.max(1,Math.round(getResources().getDisplayMetrics().density)))); if(v instanceof android.widget.CheckBox) ((android.widget.CheckBox)v).setTextColor(0xFFF4F4F7); }
        float dp=getResources().getDisplayMetrics().density;
        if(v instanceof android.widget.RadioGroup){
            android.widget.RadioGroup g=(android.widget.RadioGroup)v;
            g.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            g.setBaselineAligned(false);
            for(int i=0;i<g.getChildCount();i++){
                android.view.View c=g.getChildAt(i);
                android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(0,Math.round(48*dp),1f);
                lp.setMargins(Math.round(3*dp),Math.round(4*dp),Math.round(3*dp),Math.round(4*dp));
                c.setLayoutParams(lp);
                if(c instanceof android.widget.RadioButton){
                    android.widget.RadioButton b=(android.widget.RadioButton)c;
                    b.setButtonDrawable((android.graphics.drawable.Drawable)null);
                    b.setGravity(android.view.Gravity.CENTER);
                    b.setMaxLines(1); b.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    b.setLetterSpacing(0f); b.setPadding(Math.round(4*dp),0,Math.round(4*dp),0);
                    b.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                    b.setTextColor(b.isChecked()?0xFFFF4D6D:0xFFFFFFFF);
                }
            }
            try{
                java.lang.reflect.Field f=android.widget.RadioGroup.class.getDeclaredField("mOnCheckedChangeListener");
                f.setAccessible(true);
                final android.widget.RadioGroup.OnCheckedChangeListener old=(android.widget.RadioGroup.OnCheckedChangeListener)f.get(g);
                g.setOnCheckedChangeListener((grp,id)->{
                    for(int i=0;i<grp.getChildCount();i++){ android.view.View c=grp.getChildAt(i); if(c instanceof android.widget.RadioButton){ android.widget.RadioButton b=(android.widget.RadioButton)c; b.setTextColor(b.isChecked()?0xFFFF4D6D:0xFFFFFFFF); } }
                    if(old!=null) old.onCheckedChanged(grp,id);
                });
            }catch(Exception e){}
        }
        if(v instanceof android.widget.LinearLayout){
            android.widget.LinearLayout ll=(android.widget.LinearLayout)v;
            if(ll.getOrientation()==android.widget.LinearLayout.HORIZONTAL) ll.setBaselineAligned(false);
            for(int i=0;i<ll.getChildCount();i++){
                android.view.View c=ll.getChildAt(i);
                if(ll.getOrientation()==android.widget.LinearLayout.VERTICAL && i>0 && c.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams){
                    android.widget.LinearLayout.LayoutParams lp=(android.widget.LinearLayout.LayoutParams)c.getLayoutParams();
                    if(lp.topMargin<Math.round(8*dp)) lp.topMargin=Math.round(8*dp);
                    c.setLayoutParams(lp);
                }
                fixAll(c);
            }
            return;
        }
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup vg=(android.view.ViewGroup)v;
            for(int i=0;i<vg.getChildCount();i++) fixAll(vg.getChildAt(i));
        }
        if(v instanceof android.widget.CheckBox){
            android.widget.CheckBox cb=(android.widget.CheckBox)v;
            cb.setMaxLines(2); cb.setEllipsize(null); cb.setMinHeight(Math.round(48*dp)); cb.setLetterSpacing(0f);
            if(cb.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams){
                android.widget.LinearLayout.LayoutParams lp=(android.widget.LinearLayout.LayoutParams)cb.getLayoutParams();
                lp.width=android.widget.LinearLayout.LayoutParams.MATCH_PARENT;
                CharSequence t=cb.getText();
                if(t==null||!t.toString().toUpperCase().contains("SHOW THE OVERLAY")) lp.leftMargin=Math.round(16*dp);
                lp.rightMargin=0; cb.setLayoutParams(lp);
            }
        } else if(v instanceof android.widget.Button){
            android.widget.Button b=(android.widget.Button)v;
            b.setMaxLines(2); b.setMinHeight(Math.round(48*dp));
            if(b.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams){
                android.widget.LinearLayout.LayoutParams lp=(android.widget.LinearLayout.LayoutParams)b.getLayoutParams();
                lp.width=android.widget.LinearLayout.LayoutParams.MATCH_PARENT; b.setLayoutParams(lp);
            }
        } else if(v instanceof android.widget.TextView){
            android.widget.TextView t=(android.widget.TextView)v;
            t.setMaxLines(4); t.setEllipsize(null); t.setLetterSpacing(0f);
        }
    }

private void build() {
        box.addView(Ui.wordmark(act, 16, BuildConfig.VERSION_NAME));
        note("The game runs on behind this panel; every change applies now and is kept.");

        head("Frame rate cap");   // the game's own frame rate; frame generation (below, its own heading) adds frames on top
        caps = new RadioGroup(act);
        int live = Integer.parseInt(Native.fpsCapStatus().split(" ")[0]), cur = live >= 0 ? live : Prefs.fpsCap(act, game());   // the cap in effect (env.txt or DM_CTL may have set another)
        for (int i = 0; i < Prefs.FPS_CAPS.length; i++) {
            int v = Prefs.FPS_CAPS[i];
            RadioButton b = new RadioButton(act);
            b.setId(2000 + i);
            b.setText(v == 0 ? "The game's own" : v + " fps");
            if (v == cur || v == 0 && cur < 0) b.setChecked(true);   // a cap the launcher does not offer (40, 45 from env.txt or DM_CTL): none checked, the line below says it
            caps.addView(b);
        }
        caps.setOnCheckedChangeListener((g, id) -> {
            int v = Prefs.FPS_CAPS[id - 2000];
            Prefs.fpsCap(act, game(), v);   // the running game's own cap from now on (the main screen's stays the default of the others)
            Native.fpsCapSet(v);
            refresh();
        });
        box.addView(caps);
        fpsNow = note("");

        lsfgNow = Lsfg.rows(act, box, "", () -> { Lsfg.push(act); refresh(); });

        Fsr.rows(act, box);

        head("Overlay");
        Overlay.rows(act, box, null);

        head("On-screen controls");
        fill.accept(box);   // GameActivity: TouchControls.controlRows

        Button pause = new Button(act);   // the game suspended (clock, graphics, threads, audio) until a tap on the screen, or A / Start: GameActivity.pause
        pause.setText("Pause the game");
        pause.setOnClickListener(v -> { close(); if (act instanceof GameActivity) ((GameActivity) act).pause(); });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pl.topMargin = Math.round(12 * getResources().getDisplayMetrics().density);
        box.addView(pause, pl);
        android.widget.CheckBox ret = new android.widget.CheckBox(act);
        ret.setText("Pause when the game comes back from the background");
        ret.setChecked(Prefs.pauseOnReturn(act, game()));
        ret.setOnCheckedChangeListener((b, on) -> Prefs.pauseOnReturn(act, game(), on));
        box.addView(ret);
        Button stop = new Button(act);
        stop.setText("Stop the game");
        stop.setOnClickListener(v -> new AlertDialog.Builder(act).setTitle("Stop the game?").setMessage("The game ends; unsaved progress is lost. The log stays for Share log.")
                .setPositiveButton("Stop", (d, w) -> { Native.note("stopped by the user"); if (act instanceof GameActivity) ((GameActivity) act).backToFrontend(); android.os.Process.killProcess(android.os.Process.myPid()); })
                .setNegativeButton("Keep running", null).show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(12 * getResources().getDisplayMetrics().density);
        box.addView(stop, lp);
        Button done = new Button(act);
        done.setText("Back to the game");
        done.setOnClickListener(v -> close());
        box.addView(done, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        fixAll(box); /* UIFIXALL1 */
        styleTree(box);
    }

    /** Seluruh isi panel gaya home: font Chakra, teks terang, tombol sudut potong, radio/checkbox merah. */
    private void styleTree(View v) {
        float dp = getResources().getDisplayMetrics().density;
        if (v instanceof Button) {
            Button b = (Button) v;
            boolean primary = "Back to the game".equals(String.valueOf(b.getText()));
            b.setTypeface(Ui.faceDisplay(700));
            b.setTextSize(11);
            b.setMinHeight(Math.round(36 * dp));
            b.setPadding(Math.round(10 * dp), Math.round(4 * dp), Math.round(10 * dp), Math.round(4 * dp)); // ui18
            b.setLetterSpacing(0.10f);
            b.setAllCaps(true);
            b.setTextColor(0xFFFFFFFF);
            b.setBackground(primary
                    ? ChamferDrawable.gradient(new int[] {Ui.MAROON_DEEP, Ui.GOLD}, 0, 12 * dp, 0)
                    : new ChamferDrawable(0xFF1D1D25, Ui.cardStroke(act), 12 * dp, Math.max(1, Math.round(dp))));
            b.setStateListAnimator(null);
        } else if (v instanceof android.widget.CompoundButton) {
            android.widget.CompoundButton c = (android.widget.CompoundButton) v;
            c.setTypeface(Ui.face(600));
            c.setTextSize(12);
            c.setMinHeight(Math.round(32 * dp));
            c.setPadding(c.getPaddingLeft(), Math.round(2 * dp), Math.round(6 * dp), Math.round(2 * dp)); // ui18
            c.setTextColor(0xFFF4F4F7);
            c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.GOLD));
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (t.getTypeface() == null || t.getTypeface() == Typeface.DEFAULT || t.getTypeface() == Typeface.DEFAULT_BOLD) {
                t.setTypeface(Ui.face(600));
                t.setTextColor(0xFFF4F4F7);
            }
        } else if (v instanceof android.widget.SeekBar) {
            android.widget.SeekBar s = (android.widget.SeekBar) v;
            s.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.GOLD));
            s.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.GOLD));
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) styleTree(g.getChildAt(i));
        }
    }

    /** Twice a second while open: what the game runs at, which caps it can hold, and the frame generation's state */
    private void refresh() {
        if (!open) return;
        String[] f = Native.fpsCapStatus().split(" ");
        int cap = Integer.parseInt(f[0]), rates = Integer.parseInt(f[1]), now = Integer.parseInt(f[2]);
        for (int i = 0; i < Prefs.FPS_CAPS.length; i++) {
            int v = Prefs.FPS_CAPS[i], bit = v == 15 ? 0 : v == 20 ? 1 : v == 30 ? 2 : 5;   // the host's bits: 15, 20, 30, (40, 45,) 60
            caps.getChildAt(i).setEnabled(v == 0 || cap >= 0 && (rates & 1 << bit) != 0);
        }
        // No cap in this build, or a game that picks its own frame rate: no choices (they would do nothing), one line instead
        // (rates is 0 too until the game's main is loaded: only a game that presents, now > 0, is known to pick its own)
        boolean own = cap >= 0 && rates == 0 && now > 0, none = cap < 0 || own;
        caps.setVisibility(none ? GONE : VISIBLE);
        if (cap >= 0 && now > 0) Prefs.ownRate(act, game(), own);   // its Game settings hide the cap too
        String s = cap < 0 ? "This build has no frame rate cap."
                : now <= 0 ? "Starting…"
                : own ? "This game picks its own frame rate."
                : "Now " + now + " fps" + (cap > 0 ? ", capped at " + cap : ", the game's own") + ".";
        fpsNow.setText(s);
        if (lsfgNow != null) { String st = Native.frameGenStatus(); int sp = st.indexOf(' '); lsfgNow.setText("Now: " + (sp > 0 ? st.substring(sp + 1) : st)); }
        removeCallbacks(tick);   // a change calls refresh too: one loop, not one more per change
        postDelayed(tick, 500);
    }
}


