package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * The per-game Mods sheet (MainActivity.manage's "Mods" row): the game's
 * installed mods, each with a switch to turn it on or off, tap a row for its
 * details (its romfs path, remove), and an Import button for a .zip mod or
 * a .pak. "files" mods only: a mod replaces or adds files in the RomFS at
 * play time through the host's DM_ROMFS_OVERLAY (the first enabled mod wins
 * a file); a change applies at the next game start.
 */
public final class ModsUi {
    private ModsUi() {}

    /** One line for the manage sheet: "2 mods, 1 on" or "No mods yet". */
    public static String summary(Activity a, Game g) {
        List<ModStore.Mod> mods = ModStore.list(ModRuntime.modsRoot(ModRuntime.gameHome(new File(g.gameDir))));
        if (mods.isEmpty()) return "No mods yet";
        int on = 0;
        for (ModStore.Mod m : mods) if (m.enabled) on++;
        return mods.size() + (mods.size() == 1 ? " mod, " : " mods, ") + on + " on";
    }

    /** The Mods sheet for a game. */
    public static void dialog(Activity a, Game g) {
        File home = ModRuntime.gameHome(new File(g.gameDir));
        File root = ModRuntime.modsRoot(home);
        List<ModStore.Mod> mods = ModStore.list(root);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] d = new AlertDialog[1];
        if (mods.isEmpty()) {
            TextView note = Ui.small(a, "No mods yet. Import a .zip mod (a romfs/ folder, optionally with a mod.json) or a .pak — a .pak is wrapped as romfs/<game>/Content/Paks/<file>. Mods live in " + (root == null ? "mods/" : root.getPath()) + " and apply at the next game start; the first enabled mod wins a file.");
            Ui.add(box, note, 0);
        }
        for (ModStore.Mod m : mods) {
            final ModStore.Mod mod = m;
            String title = mod.name + (mod.version == null || mod.version.isEmpty() ? "" : "  " + mod.version);
            String sub = (ModStore.KIND_FILES.equals(mod.kind) ? "files" : mod.kind)
                    + (mod.hasRomfs() ? "  ·  romfs/" : "  ·  no romfs/")
                    + "  ·  order " + mod.order;
            Ui.add(box, new Ui.Setting(a, "🧩", title, v -> { d[0].dismiss(); details(a, g, mod); })
                    .value(sub)
                    .toggle(a, mod.enabled, (btn, on) -> {
                        try { ModStore.setEnabled(mod, on); }
                        catch (IOException e) { Toast.makeText(a, "Could not save " + mod.name + ": " + e.getMessage(), Toast.LENGTH_LONG).show(); }
                    }).view, 0);
        }
        d[0] = Ui.sheet(a, "Mods — " + g.name, box)
                .setPositiveButton("Import…", (dd, w) -> ModImporter.importPick(a, g))
                .setNegativeButton("Done", null).show();
    }

    /** One mod's details: what it is, where its files are, and remove. */
    private static void details(Activity a, Game g, ModStore.Mod mod) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        String info = "Name: " + mod.name + "\nVersion: " + (mod.version == null || mod.version.isEmpty() ? "—" : mod.version)
                + "\nKind: " + mod.kind + "\nOrder: " + mod.order + " (lower wins a file)"
                + "\nEnabled: " + (mod.enabled ? "yes" : "no")
                + "\nFolder: " + mod.dir.getPath()
                + "\nRomFS: " + (mod.hasRomfs() ? mod.romfs().getPath() : "none — this mod adds no files");
        TextView t = Ui.small(a, info);
        t.setTextIsSelectable(true);
        Ui.add(box, t, 0);
        final AlertDialog[] d = new AlertDialog[1];
        d[0] = Ui.sheet(a, mod.name, box)
                .setPositiveButton("Remove mod", (dd, w) -> {
                    Ui.confirmDanger(a, "Remove " + mod.name + "?",
                            "Deleted: the mod's whole folder (" + mod.dir.getPath() + ").\n\nKept: the game, its pack and saves.",
                            "Remove mod", () -> {
                                try {
                                    ModStore.remove(mod);
                                    Toast.makeText(a, "Removed " + mod.name, Toast.LENGTH_LONG).show();
                                } catch (IOException e) {
                                    Toast.makeText(a, "Could not remove " + mod.name + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
                                }
                                dialog(a, g);
                            });
                })
                .setNegativeButton("Close", (dd, w) -> dialog(a, g)).show();
    }
}
