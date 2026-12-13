package dev.nxnative.android;

import android.app.ActivityManager;

import android.content.Context;

import java.io.File;

import java.util.List;

/**
 * Preset performa otomatis (brief low-end v2): Low / Mid / High dipilih dari RAM perangkat, bukan nama chip.
 * Override manual di Settings selalu menang. Preset hanya mengisi default yang belum dipilih user:
 * resolusi render (Prefs.defaultWindow) dan FSR (Fsr.on). Setelan manual user tidak pernah ditimpa.
 * RAM 12 GB (Poco F6) jatuh ke High: perilaku sama seperti sebelum preset ada.
 */

final class Preset {

    private Preset() {}

    static final String[] KEYS = {"auto", "low", "mid", "high"}, NAMES = {"Otomatis", "Low", "Mid", "High"};

    static String override(Context c) { return Prefs.of(c).getString("preset", "auto"); }

    static void override(Context c, String v) { Prefs.of(c).edit().putString("preset", v).commit(); }

    static long ramBytes(Context c) {

        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);

        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();

        if (am != null) am.getMemoryInfo(mi);

        return mi.totalMem;

    }

    /** Otomatis dari RAM: >= 7 GiB High, >= 4,5 GiB Mid, di bawahnya Low (RAM terlaporkan selalu di bawah angka kemasan) */

    static String auto(Context c) {

        long r = ramBytes(c);

        return r >= (7L << 30) ? "high" : r >= (9L << 29) ? "mid" : "low";

    }

    static String effective(Context c) { String o = override(c); return "auto".equals(o) ? auto(c) : o; }

    static String name(String k) {

        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(k)) return NAMES[i];

        return k;

    }

    static String label(Context c) {

        return "auto".equals(override(c)) ? "Otomatis (" + name(effective(c)) + ")" : name(effective(c));

    }

    /** Default resolusi render preset ini: Low 0,6x, Mid 0,75x, High seperti sekarang (1080p) */

    static String windowDefault(Context c) {

        switch (effective(c)) {

            case "low": return "1152x648";

            case "mid": return "1440x810";

            default: return Prefs.WINDOWS[0];

        }

    }

    /** Default FSR preset ini: Low/Mid menyala (gambar diskalakan naik), High mati seperti sekarang */

    static boolean fsrDefault(Context c) { return !"high".equals(effective(c)); }

    /** Switch host untuk satu run: preset terpilih dan path GPU report (ditulis host saat device Vulkan naik) */

    static void env(Context c, List<String> env) {

        env.add("DM_PRESET=" + effective(c));

        File ext = c.getExternalFilesDir(null);

        if (ext != null) env.add("DM_GPU_REPORT=" + new File(ext, "gpu_report.json").getPath());

    }

}
