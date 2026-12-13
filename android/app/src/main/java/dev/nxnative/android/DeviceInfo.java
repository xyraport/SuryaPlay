package dev.nxnative.android;

import android.app.Activity;

import android.app.AlertDialog;

import android.content.ClipData;

import android.content.ClipboardManager;

import android.content.Context;

import android.content.Intent;

import android.content.pm.FeatureInfo;

import android.content.pm.PackageManager;

import android.net.Uri;

import android.os.Build;

import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;

import java.nio.charset.StandardCharsets;

import java.nio.file.Files;

/**
 * Gerbang versi Vulkan dan GPU report (brief low-end v2).
 * Minimum Vulkan satu konstanta: NX_MIN_VULKAN_MAJOR/MINOR di dm/gfx/vk_android/vka.h, dibaca build.gradle
 * menjadi BuildConfig; dialog ini dan host memakai angka yang sama.
 * GPU report lengkap ditulis host (gpu_report.json di folder files aplikasi) saat device Vulkan naik;
 * sebelum game pernah jalan, menu Export membuat laporan dasar dari sisi launcher supaya tetap ada file-nya.
 */

final class DeviceInfo {

    private DeviceInfo() {}

    /** Versi Vulkan perangkat dari fitur sistem: {major, minor}, null kalau tidak dilaporkan */

    static int[] vulkanVersion(Context c) {

        FeatureInfo[] fs = c.getPackageManager().getSystemAvailableFeatures();

        if (fs == null) return null;

        for (FeatureInfo f : fs) {

            if (PackageManager.FEATURE_VULKAN_HARDWARE_VERSION.equals(f.name) && f.version != 0)

                return new int[] {(f.version >> 22) & 0x7F, (f.version >> 12) & 0x3FF};

        }

        return null;

    }

    static String minText() { return BuildConfig.NX_MIN_VULKAN_MAJOR + "." + BuildConfig.NX_MIN_VULKAN_MINOR; }

    /**
     * Sebelum game dijalankan: di bawah minimum = dialog jelas dan game tidak dijalankan (return false).
     * Versi tidak dilaporkan = tetap jalan; host yang menentukan, kegagalannya muncul lewat vk_error.txt.
     */

    static boolean gate(Activity a) {

        int[] v = vulkanVersion(a);

        if (v == null) return true;

        if (v[0] > BuildConfig.NX_MIN_VULKAN_MAJOR
                || (v[0] == BuildConfig.NX_MIN_VULKAN_MAJOR && v[1] >= BuildConfig.NX_MIN_VULKAN_MINOR)) return true;

        String gpu = gpuName(a);

        String msg = "GPU perangkat ini belum didukung. Dibutuhkan Vulkan " + minText()
                + ", perangkat kamu: " + v[0] + "." + v[1] + "."
                + (gpu != null ? "\n\nGPU: " + gpu : "")
                + "\nPerangkat: " + Build.MANUFACTURER + " " + Build.MODEL;

        new AlertDialog.Builder(a).setTitle("Belum didukung").setView(dialogBody(a, msg))
                .setPositiveButton("Tutup", null)
                .setNeutralButton("Salin info", (d, w) -> copy(a, msg))
                .show();

        return false;

    }

    /** Kegagalan init host (vk_error.txt ditulis host): tampilkan sekali per kegagalan baru, bukan game diam tidak jalan */

    static void checkVkError(Activity a) {

        File ext = a.getExternalFilesDir(null);

        if (ext == null) return;

        File f = new File(ext, "vk_error.txt");

        if (!f.isFile()) return;

        long mtime = f.lastModified();

        if (mtime <= Prefs.of(a).getLong("vk_error_shown", 0)) return;

        Prefs.of(a).edit().putLong("vk_error_shown", mtime).commit();

        String msg;

        try { msg = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim(); }

        catch (Exception e) { return; }

        if (msg.isEmpty()) return;

        new AlertDialog.Builder(a).setTitle("Game tidak bisa dijalankan").setView(dialogBody(a, msg))
                .setPositiveButton("Tutup", null)
                .setNeutralButton("Salin info", (d, w) -> copy(a, msg))
                .show();

    }

    /** Isi dialog dengan warna teks terang (tema dialog bawaan membuat teks pesan gelap di atas gelap) */

    static android.widget.TextView dialogBody(Activity a, String msg) {

        int p = Math.round(20 * a.getResources().getDisplayMetrics().density);

        android.widget.TextView t = new android.widget.TextView(a);

        t.setText(msg);

        t.setTextSize(15);

        t.setTextColor(Ui.INK);

        Ui.init(a);

        t.setTypeface(Ui.face(500));

        t.setPadding(p, p / 2, p, p / 2);

        return t;

    }

    static File reportFile(Context c) {

        File ext = c.getExternalFilesDir(null);

        return ext == null ? null : new File(ext, "gpu_report.json");

    }

    /** Nama GPU dari laporan host terakhir, null kalau belum ada */

    static String gpuName(Context c) {

        File f = reportFile(c);

        if (f == null || !f.isFile()) return null;

        try {

            String name = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8))
                    .optString("deviceName", "");

            return name.isEmpty() ? null : name;

        } catch (Exception e) { return null; }

    }

    /** Menu Export GPU report: bagikan gpu_report.json lewat share sheet (laporan dasar dibuat dulu kalau host belum pernah menulis) */

    static void shareReport(Activity a) {

        File f = reportFile(a);

        if (f == null) { Toast.makeText(a, "Folder aplikasi tidak tersedia.", Toast.LENGTH_LONG).show(); return; }

        if (!f.isFile() && !writeBasic(a, f)) {

            Toast.makeText(a, "GPU report tidak bisa dibuat.", Toast.LENGTH_LONG).show();

            return;

        }

        Uri uri = LogProvider.uri(f);

        Intent send = new Intent(Intent.ACTION_SEND).setType("application/json")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "SuryaPlay GPU report");

        send.setClipData(ClipData.newRawUri(f.getName(), uri));

        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        a.startActivity(Intent.createChooser(send, "Bagikan GPU report"));

    }

    /** Laporan dasar sisi launcher (host menimpanya dengan laporan lengkap setelah game jalan sekali) */

    private static boolean writeBasic(Context c, File f) {

        try {

            int[] v = vulkanVersion(c);

            JSONObject o = new JSONObject();

            o.put("source", "launcher-basic");

            o.put("device", Build.MANUFACTURER + " " + Build.MODEL);

            o.put("android", Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");

            o.put("ramBytes", Preset.ramBytes(c));

            o.put("vulkanFeatureVersion", v == null ? JSONObject.NULL : v[0] + "." + v[1]);

            o.put("minVulkan", minText());

            o.put("preset", Preset.effective(c));

            o.put("note", "Laporan dasar. Jalankan game sekali untuk laporan lengkap dari host (GPU, ekstensi, fitur, format).");

            Files.write(f.toPath(), o.toString(2).getBytes(StandardCharsets.UTF_8));

            return true;

        } catch (Exception e) { return false; }

    }

    private static void copy(Context c, String text) {

        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);

        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("SuryaPlay", text));

        Toast.makeText(c, "Info disalin.", Toast.LENGTH_SHORT).show();

    }

}
