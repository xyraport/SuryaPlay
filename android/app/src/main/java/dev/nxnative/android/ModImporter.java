package dev.nxnative.android;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Import a mod for a game: a .zip mod (a romfs/ folder, optionally with a
 * mod.json at its top) or a single .pak, which is wrapped as
 * romfs/&lt;game&gt;/Content/Paks/&lt;file&gt;. The source file is copied,
 * never moved. Files mods only: a mod replaces or adds files in the RomFS at
 * play time through the host's DM_ROMFS_OVERLAY; it applies at the next
 * game start.
 */
public final class ModImporter {
    private ModImporter() {}

    /** The request code for the file picker (MainActivity's PICK_* are 1-5, ReadinessActivity.REQUEST is 7). */
    public static final int REQUEST = 6;

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static Game pendingGame;

    /** The game an import in flight is for (set by importPick, cleared when its result is handled). */
    public static Game pendingGame() { return pendingGame; }

    /** Open the system picker for a .zip mod or a .pak. */
    public static void importPick(Activity a, Game g) {
        pendingGame = g;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        a.startActivityForResult(i, REQUEST);
    }

    /**
     * MainActivity.onActivityResult's handler for the picker: true when this
     * request code is ours (the result is consumed either way).
     */
    public static boolean activityResult(Activity a, int request, int result, Intent data, Game g) {
        if (request != REQUEST) return false;
        Game game = g != null ? g : pendingGame;
        pendingGame = null;
        if (game == null) return true;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;   // cancelled: nothing to do
        Uri uri = data.getData();
        new Thread(() -> {
            String err = null;
            try { importFile(a, game, uri); }
            catch (Throwable e) { err = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(); }
            final String fail = err;
            UI.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                Toast.makeText(a, fail == null ? "Mod imported" : "Mod not imported: " + fail, Toast.LENGTH_LONG).show();
                ModsUi.dialog(a, game);
            });
        }, "mod-import").start();
        return true;
    }

    private static void importFile(Activity a, Game game, Uri uri) throws IOException {
        String display = displayName(a, uri);
        if (display == null || display.isEmpty()) display = "mod";
        String lower = display.toLowerCase(Locale.ROOT);
        File home = ModRuntime.gameHome(new File(game.gameDir));
        if (home == null) throw new IOException("cannot find the game's folder");
        File root = ModRuntime.modsRoot(home);
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("cannot create " + root);
        List<ModStore.Mod> mods = ModStore.list(root);
        int order = ModStore.nextOrder(mods);
        File src = readableFile(a, uri, display);
        boolean temp = src.getParentFile() != null && src.getParentFile().equals(a.getCacheDir());
        try {
            if (lower.endsWith(".zip")) {
                importZip(src, root, baseName(display), order);
            } else if (lower.endsWith(".pak")) {
                importPak(src, root, game, baseName(display), fileName(display), order);
            } else {
                throw new IOException("pick a .zip mod or a .pak (got " + display + ")");
            }
        } finally {
            if (temp) src.delete();   // a copy made from the provider's stream; the source file is never touched
        }
    }

    private static String baseName(String display) {
        int dot = display.lastIndexOf('.');
        String b = dot > 0 ? display.substring(0, dot) : display;
        return b.isEmpty() ? "mod" : b;
    }

    private static String fileName(String display) {
        String n = new File(display.replace('\\', '/')).getName();
        return n.isEmpty() ? "mod.pak" : n;
    }

    private static String safeName(String s) {
        String t = s.replaceAll("[^A-Za-z0-9._-]+", "_");
        return t.isEmpty() ? "mod" : t;
    }

    /** The picked file's display name (OpenableColumns), or its last path segment. */
    private static String displayName(Activity a, Uri uri) {
        ContentResolver cr = a.getContentResolver();
        try (Cursor c = cr.query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (RuntimeException e) {
            // fall through to the Uri's own name
        }
        String p = uri.getLastPathSegment();
        return p == null ? null : p.replaceAll(".*[/:]", "");
    }

    /**
     * A readable File for the picked document: the file itself when the
     * provider gives a path the app can read, else a copy in the cache.
     * The source is copied, never moved.
     */
    private static File readableFile(Activity a, Uri uri, String display) throws IOException {
        String p = PathUtil.documentToPath(uri);
        if (p != null) {
            File f = new File(p);
            if (f.isFile() && f.canRead()) return f;
        }
        File tmp = File.createTempFile("mod-", "-" + safeName(display), a.getCacheDir());
        try (InputStream in = a.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(tmp)) {
            if (in == null) throw new IOException("cannot read " + display);
            byte[] b = new byte[1 << 16];
            int k;
            while ((k = in.read(b)) > 0) out.write(b, 0, k);
        }
        return tmp;
    }

    /** Unpack a .zip mod into &lt;mods&gt;/&lt;name&gt;/ (unwrap one level when the zip has a single top folder holding romfs/). */
    private static void importZip(File src, File root, String name, int order) throws IOException {
        File dest = new File(root, safeName(name));
        if (dest.exists()) throw new IOException("a mod named " + dest.getName() + " already exists — remove it first");
        File tmp = new File(root, ".tmp-" + dest.getName() + "-" + System.currentTimeMillis());
        if (!tmp.mkdirs()) throw new IOException("cannot create " + tmp);
        try {
            try (ZipInputStream z = new ZipInputStream(new FileInputStream(src))) {
                ZipEntry e;
                byte[] b = new byte[1 << 16];
                while ((e = z.getNextEntry()) != null) {
                    if (e.isDirectory()) continue;
                    String n = e.getName().replace('\\', '/');
                    if (n.startsWith("/") || n.contains("..")) continue;   // zip-slip: never write outside the mod
                    File out = new File(tmp, n);
                    File parent = out.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("cannot create " + parent);
                    try (OutputStream o = new FileOutputStream(out)) {
                        int k;
                        while ((k = z.read(b)) > 0) o.write(b, 0, k);
                    }
                }
            }
            File modDir = unwrap(tmp);
            if (!modDir.renameTo(dest)) throw new IOException("cannot install " + dest.getName());
            if (!modDir.equals(tmp)) ModStore.deleteTree(tmp);   // the wrapper folder is empty now
            ModStore.Mod m = ModStore.readOrFresh(dest, name, order);
            ModStore.write(m);
        } catch (IOException | RuntimeException e) {
            ModStore.deleteTree(tmp);
            if (dest.exists()) ModStore.deleteTree(dest);
            throw e instanceof IOException ? (IOException) e : new IOException(e.getMessage(), e);
        }
    }

    /** The mod folder inside an extracted zip: its single top folder when that folder holds romfs/ (or the manifest), else the extraction itself. */
    private static File unwrap(File tmp) {
        File[] all = tmp.listFiles();
        File[] kids = tmp.listFiles(File::isDirectory);
        if (all != null && kids != null && all.length == 1 && kids.length == 1) {
            File only = kids[0];
            if (new File(only, "romfs").isDirectory() || new File(only, "mod.json").isFile()) return only;
        }
        return tmp;
    }

    /** Wrap a single .pak as a mod: romfs/&lt;game&gt;/Content/Paks/&lt;file&gt; + a manifest. */
    private static void importPak(File src, File root, Game game, String name, String pakName, int order) throws IOException {
        File dest = new File(root, safeName(name));
        if (dest.exists()) throw new IOException("a mod named " + dest.getName() + " already exists — remove it first");
        String content = contentFolder(game.name);
        File paks = new File(new File(new File(new File(dest, "romfs"), content), "Content"), "Paks");
        if (!paks.mkdirs()) throw new IOException("cannot create " + paks);
        try {
            File dst = new File(paks, pakName);
            try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
                byte[] b = new byte[1 << 16];
                int k;
                while ((k = in.read(b)) > 0) out.write(b, 0, k);
            }
            ModStore.Mod m = ModStore.fresh(dest, name, "", true, order, ModStore.KIND_FILES);
            ModStore.write(m);
        } catch (IOException | RuntimeException e) {
            ModStore.deleteTree(dest);
            throw e instanceof IOException ? (IOException) e : new IOException(e.getMessage(), e);
        }
    }

    /** The game's content folder, guessed from its title: lowercase, letters and digits only ("MotoGP 20" -> "motogp20"). */
    private static String contentFolder(String title) {
        String t = title == null ? "" : title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return t.isEmpty() ? "game" : t;
    }
}
