package dev.nxnative.android;

import android.app.Activity;

import android.app.AlertDialog;

import android.content.Context;

import android.widget.ScrollView;

import android.widget.TextView;

import org.json.JSONArray;

import org.json.JSONObject;

import java.io.InputStream;

import java.nio.charset.StandardCharsets;

/**
 * Dialog "Apa yang baru" (brief low-end v2): muncul sekali per update (lastSeenVersionCode di SharedPreferences,
 * instalasi pertama ikut muncul), isinya dari assets/changelog.json supaya per rilis cukup edit file itu.
 * Menu Settings > Tentang > Riwayat versi membuka lagi seluruh isinya.
 */

final class WhatsNew {

    private WhatsNew() {}

    /** Dipanggil saat aplikasi dibuka: versi berubah dari yang terakhir dilihat = tampilkan sekali */

    static void maybeShow(Activity a) {

        int seen = Prefs.of(a).getInt("last_seen_version_code", 0);

        if (seen == BuildConfig.VERSION_CODE) return;

        String text = entryText(a, BuildConfig.VERSION_NAME);

        Prefs.of(a).edit().putInt("last_seen_version_code", BuildConfig.VERSION_CODE).commit();

        if (text == null) return;   // changelog tidak terbaca: jangan tahan startup, dan jangan tampilkan lagi

        show(a, "What's new in SuryaPlay " + BuildConfig.VERSION_NAME, text);

    }

    /** Seluruh riwayat versi (menu Tentang) */

    static void showAll(Activity a) {

        String text = allText(a);

        show(a, "Version history", text == null ? "Changelog could not be read." : text);

    }

    private static void show(Activity a, String title, String text) {

        int p = Math.round(20 * a.getResources().getDisplayMetrics().density);

        TextView t = new TextView(a);

        t.setText(text);

        t.setTextSize(15);

        t.setTextColor(Ui.INK);

        Ui.init(a);

        t.setTypeface(Ui.face(500));

        t.setPadding(p, p / 2, p, p / 2);

        ScrollView sv = new ScrollView(a);

        sv.addView(t);

        new AlertDialog.Builder(a).setTitle(title).setView(sv).setPositiveButton("OK", null).show();

    }

    private static JSONArray versions(Context c) {

        try (InputStream in = c.getAssets().open("changelog.json")) {

            return new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)).optJSONArray("versions");

        } catch (Exception e) { return null; }

    }

    private static String entry(JSONObject v) {

        StringBuilder s = new StringBuilder();

        s.append("Version ").append(v.optString("version", "?"));

        String date = v.optString("date", "");

        if (!date.isEmpty()) s.append(" (").append(date).append(")");

        JSONArray changes = v.optJSONArray("changes");

        for (int i = 0; changes != null && i < changes.length(); i++) s.append("\n- ").append(changes.optString(i));

        return s.toString();

    }

    /** Entri versi ini; kalau tidak ada, entri terbaru (pertama di file) */

    private static String entryText(Context c, String versionName) {

        JSONArray vs = versions(c);

        if (vs == null || vs.length() == 0) return null;

        for (int i = 0; i < vs.length(); i++) {

            JSONObject v = vs.optJSONObject(i);

            if (v != null && versionName.equals(v.optString("version"))) return entry(v);

        }

        JSONObject first = vs.optJSONObject(0);

        return first == null ? null : entry(first);

    }

    private static String allText(Context c) {

        JSONArray vs = versions(c);

        if (vs == null || vs.length() == 0) return null;

        StringBuilder s = new StringBuilder();

        for (int i = 0; i < vs.length(); i++) {

            JSONObject v = vs.optJSONObject(i);

            if (v == null) continue;

            if (s.length() > 0) s.append("\n\n");

            s.append(entry(v));

        }

        return s.length() == 0 ? null : s.toString();

    }

}
