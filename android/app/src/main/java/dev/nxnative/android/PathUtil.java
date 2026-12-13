package dev.nxnative.android;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Environment;
import android.provider.DocumentsContract;

import java.io.File;

/** A Storage Access Framework tree (or document) URI → the /storage path the host can open (All files access lets it read there). */
final class PathUtil {
    private PathUtil() {}

    /** null when the tree is not on a local volume (a cloud provider, say). */
    static String treeToPath(Uri tree) {
        String id;
        try {
            id = DocumentsContract.getTreeDocumentId(tree);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return idToPath(id);
    }

    /** A picked document (ACTION_OPEN_DOCUMENT: a .nup) → its path; null when it is not on a local volume or its provider gives no path (Recent, a MediaStore number) */
    static String documentToPath(Uri doc) {
        String id;
        try {
            id = DocumentsContract.getDocumentId(doc);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return idToPath(id);
    }

    /* SAVE24: Downloads/Recent give msf:<number> (a MediaStore id), which idToPath cannot turn into a path: resolve it through MediaStore */
    static String treeToPath(Context c, Uri tree) {
        String p = treeToPath(tree);
        return p != null ? p : mediaPath(c, tree, true);
    }

    static String documentToPath(Context c, Uri doc) {
        String p = documentToPath(doc);
        return p != null ? p : mediaPath(c, doc, false);
    }

    private static String mediaPath(Context c, Uri uri, boolean tree) {
        if (c == null || uri == null) return null;
        String id;
        try {
            id = tree ? DocumentsContract.getTreeDocumentId(uri) : DocumentsContract.getDocumentId(uri);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (id == null || !(id.startsWith("msf:") || id.startsWith("document:"))) return null;
        String num = id.substring(id.indexOf(':') + 1);
        if (!num.matches("\\d+")) return null;
        String[] cols = { MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.RELATIVE_PATH, MediaStore.Files.FileColumns.DISPLAY_NAME };
        try (Cursor cur = c.getContentResolver().query(MediaStore.Files.getContentUri("external"), cols,
                MediaStore.Files.FileColumns._ID + "=?", new String[] { num }, null)) {
            if (cur != null && cur.moveToFirst()) {
                String data = cur.getString(0);
                if (data != null && !data.isEmpty()) return data;
                String rel = cur.getString(1), name = cur.getString(2);
                if (rel != null && name != null) return new File(Environment.getExternalStorageDirectory(), rel + "/" + name).getPath();
            }
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }

    private static String idToPath(String id) {
        if (id == null) return null;
        if (id.startsWith("raw:")) return id.substring(4);   // the Downloads provider's direct paths
        if (id.startsWith("msf:")) {   // MediaStore ids: some devices put a path after the prefix
            String rest = id.substring(4);
            return rest.startsWith("/") ? rest : null;
        }
        int colon = id.indexOf(':');
        if (colon < 0) return null;
        String volume = id.substring(0, colon), rel = id.substring(colon + 1);
        String root;
        if (volume.equals("primary")) root = Environment.getExternalStorageDirectory().getAbsolutePath();
        else {   // an SD card or USB drive: its volume ID names its mount
            root = null;
            for (String p : new String[] {"/storage/" + volume, "/mnt/media_rw/" + volume}) if (new File(p).isDirectory()) { root = p; break; }
            if (root == null) return null;
        }
        return Frontend.volumePath(root, rel);   // relative to the volume, or (some pickers) the whole path
    }
}
