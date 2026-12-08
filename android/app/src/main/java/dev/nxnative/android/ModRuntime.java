package dev.nxnative.android;

import java.io.File;
import java.util.List;

/**
 * Play-time wiring for {@link ModStore}: called from GameActivity.start()'s
 * env assembly, once per launch, to turn the enabled "files" mods into the
 * one env line the host already understands — no new host mechanism:
 * <p>
 * {@code DM_ROMFS_OVERLAY=<dir1>:<dir2>:...} — hle_fs.c reads it once per
 * "rom" mount; rom_overlay_path checks the roots in that order and the FIRST
 * one that has the file wins; dir_snapshot unions every root's directory
 * listing, so files the mods don't touch still show from the base RomFS.
 * No copying: the directories are read live, so this is cheap even for a
 * big mod.
 * <p>
 * Only "files"-kind mods are ever wired here.
 */
public final class ModRuntime {
    private ModRuntime() {}

    /** A game's home: the .nup's folder, or a dump folder itself. */
    public static File gameHome(File game) {
        if (game == null) return null;
        return game.isFile() ? game.getParentFile() : game;
    }

    /** A game's mods folder: {@code <game home>/mods}, beside its .nup or dump folder. */
    public static File modsRoot(File gameHome) {
        return gameHome == null ? null : new File(gameHome, "mods");
    }

    /**
     * The DM_ROMFS_OVERLAY line to add to the launch env, or null when no
     * enabled "files" mod ships a romfs/ — the caller then adds nothing.
     * Order is priority: the first enabled mod in list order wins a file.
     */
    public static String romfsOverlayEnv(File game) {
        File home = gameHome(game);
        if (home == null) return null;
        List<ModStore.Mod> mods = ModStore.list(modsRoot(home));
        List<File> dirs = ModStore.enabledRomfsDirs(mods);
        if (dirs.isEmpty()) return null;
        StringBuilder sb = new StringBuilder("DM_ROMFS_OVERLAY=");
        for (int i = 0; i < dirs.size(); i++) {
            if (i > 0) sb.append(':');
            sb.append(dirs.get(i).getAbsolutePath());
        }
        return sb.toString();
    }
}
