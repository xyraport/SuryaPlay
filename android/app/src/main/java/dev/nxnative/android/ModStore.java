package dev.nxnative.android;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A game's mods: {@code <game home>/mods/<modName>/} with a {@code romfs/}
 * folder and a {@code mod.json} of five flat fields —
 * {@code {"name":...,"version":...,"enabled":bool,"order":int,"kind":"files"}}.
 * A "files" mod only replaces or adds files in the RomFS at play time, through
 * the host's DM_ROMFS_OVERLAY (the first enabled mod in list order wins a
 * file). There is no code mod here: no exefs, no patches, no cheats.
 * <p>
 * Plain Java (no {@code android.*}, no {@code org.json}) so it compiles alone.
 * The mod.json reader/writer below covers exactly the five flat fields a
 * mod.json ever has — never a general-purpose parser, never used for
 * anything else.
 */
public final class ModStore {
    private ModStore() {}

    public static final String KIND_FILES = "files";

    /** One installed mod: its manifest fields plus the folder it lives in. */
    public static final class Mod {
        public final File dir;      // <game home>/mods/<modName>/
        public String name;
        public String version;
        public boolean enabled;
        public int order;           // lower = checked first = wins first
        public String kind;         // KIND_FILES (only kind wired at play time)

        Mod(File dir) { this.dir = dir; }

        public File romfs() { return new File(dir, "romfs"); }
        public boolean hasRomfs() { return nonEmpty(romfs()); }
    }

    private static boolean nonEmpty(File d) {
        if (d == null || !d.isDirectory()) return false;
        String[] kids = d.list();
        return kids != null && kids.length > 0;
    }

    /**
     * All mods under a mods root, lowest order first (that order is priority),
     * then by name. A folder without a mod.json is still a mod, with its
     * folder name, enabled, and an order that sorts it last.
     */
    public static List<Mod> list(File modsRoot) {
        List<Mod> out = new ArrayList<>();
        if (modsRoot == null || !modsRoot.isDirectory()) return out;
        File[] kids = modsRoot.listFiles(File::isDirectory);
        if (kids == null) return out;
        for (File d : kids) {
            if (d.getName().startsWith(".")) continue;   // skip temp/hidden folders
            out.add(read(d));
        }
        out.sort(Comparator.comparingInt((Mod m) -> m.order)
                .thenComparing(m -> m.name, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** The order a new mod takes: one past the highest order in use. */
    public static int nextOrder(List<Mod> mods) {
        int max = -1;
        for (Mod m : mods) if (m.order != Integer.MAX_VALUE && m.order > max) max = m.order;
        return max + 1;
    }

    /** The romfs/ folders of the enabled "files" mods, in priority order. */
    public static List<File> enabledRomfsDirs(List<Mod> mods) {
        List<File> out = new ArrayList<>();
        for (Mod m : mods) {
            if (m.enabled && KIND_FILES.equals(m.kind) && m.hasRomfs()) out.add(m.romfs());
        }
        return out;
    }

    /** A fresh record for a folder the importer just made (not yet written). */
    public static Mod fresh(File dir, String name, String version, boolean enabled, int order, String kind) {
        Mod m = new Mod(dir);
        m.name = name;
        m.version = version;
        m.enabled = enabled;
        m.order = order;
        m.kind = kind;
        return m;
    }

    /**
     * A mod for a folder just made: its mod.json when it has one (missing
     * fields filled in from the given name and order), else a fresh record.
     */
    public static Mod readOrFresh(File dir, String name, int order) {
        if (!new File(dir, "mod.json").isFile()) return fresh(dir, name, "", true, order, KIND_FILES);
        Mod m = read(dir);
        if (m.order == Integer.MAX_VALUE) m.order = order;
        if (m.name == null || m.name.isEmpty()) m.name = name;
        if (m.kind == null || m.kind.isEmpty()) m.kind = KIND_FILES;
        return m;
    }

    /** Write a mod's manifest (creates or replaces mod.json). */
    public static void write(Mod m) throws IOException {
        Files.write(new File(m.dir, "mod.json").toPath(), writeJson(m).getBytes(StandardCharsets.UTF_8));
    }

    /** Flip a mod on/off and persist it. */
    public static void setEnabled(Mod m, boolean on) throws IOException {
        m.enabled = on;
        write(m);
    }

    /** Delete a mod's whole folder tree. */
    public static void remove(Mod m) throws IOException {
        deleteTree(m.dir);
    }

    /** Delete a file or a folder tree; used by the importer for its temp folders too. */
    static void deleteTree(File f) throws IOException {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        if (!f.delete() && f.exists()) throw new IOException("cannot delete " + f);
    }

    // --- mod.json: exactly five flat fields, hand-rolled ---

    private static Mod read(File dir) {
        Mod m = new Mod(dir);
        m.name = dir.getName();
        m.version = "";
        m.enabled = true;
        m.order = Integer.MAX_VALUE;
        m.kind = KIND_FILES;
        File f = new File(dir, "mod.json");
        if (!f.isFile()) return m;
        try {
            String json = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            m.name = str(json, "name", m.name);
            m.version = str(json, "version", m.version);
            m.enabled = bool(json, "enabled", m.enabled);
            m.order = num(json, "order", m.order);
            m.kind = str(json, "kind", m.kind);
        } catch (IOException | RuntimeException e) {
            // a broken manifest is still a mod (defaults above); never fail the list
        }
        return m;
    }

    private static String writeJson(Mod m) {
        return "{\"name\":\"" + esc(m.name) + "\",\"version\":\"" + esc(m.version) + "\",\"enabled\":" + m.enabled
                + ",\"order\":" + m.order + ",\"kind\":\"" + esc(m.kind) + "\"}\n";
    }

    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    /** The index of a key's value, or -1 when the key is absent or malformed. */
    private static int valueAt(String json, String key) {
        String q = "\"" + key + "\"";
        int from = 0;
        while (true) {
            int i = json.indexOf(q, from);
            if (i < 0) return -1;
            int j = i + q.length();
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            if (j < json.length() && json.charAt(j) == ':') {
                j++;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                return j < json.length() ? j : -1;
            }
            from = i + q.length();
        }
    }

    private static String str(String json, String key, String def) {
        int v = valueAt(json, key);
        if (v < 0 || v >= json.length() || json.charAt(v) != '"') return def;
        StringBuilder sb = new StringBuilder();
        for (int i = v + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') return sb.toString();
            if (c == '\\' && i + 1 < json.length()) {
                char e = json.charAt(++i);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (i + 4 < json.length()) {
                            try { sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16)); i += 4; }
                            catch (NumberFormatException x) { sb.append('u'); }
                        } else sb.append('u');
                        break;
                    default: sb.append(e); break;
                }
            } else sb.append(c);
        }
        return def;   // unterminated string: fall back
    }

    private static boolean bool(String json, String key, boolean def) {
        int v = valueAt(json, key);
        if (v < 0) return def;
        if (json.startsWith("true", v)) return true;
        if (json.startsWith("false", v)) return false;
        return def;
    }

    private static int num(String json, String key, int def) {
        int v = valueAt(json, key);
        if (v < 0) return def;
        int e = v;
        if (e < json.length() && json.charAt(e) == '-') e++;
        while (e < json.length() && Character.isDigit(json.charAt(e))) e++;
        if (e == v || (e == v + 1 && json.charAt(v) == '-')) return def;
        try { return Integer.parseInt(json.substring(v, e)); } catch (NumberFormatException x) { return def; }
    }
}
