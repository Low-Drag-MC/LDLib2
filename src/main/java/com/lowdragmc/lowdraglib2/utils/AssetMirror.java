package com.lowdragmc.lowdraglib2.utils;

import com.lowdragmc.lowdraglib2.LDLib2;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Set;

/**
 * The read-only copies of what mods ship: {@code assets/<modid>/} out of each declaring mod's jar into
 * {@code ldlib2/mods/<modid>/}, mounted as the namespace's home ({@link AssetMounts}).
 * <p>
 * A copy is made again only when the mod file it came from changed: {@code ldlib2/mods/<modid>.stamp} records the
 * mod's version and the file's path, size and time. A mod loaded from a folder (a dev run) matches no stamp and is
 * copied every time, which is cheap and never stale. A copy is written beside the old one and swapped in whole, so a
 * crash half way leaves the old copy, not half a new one. A copy whose mod is gone is deleted with its stamp; a
 * folder without a stamp was not made here and is left alone.
 */
public final class AssetMirror {
    private static final String STAMP_SUFFIX = ".stamp";

    private AssetMirror() {}

    /** {@code <game>/ldlib2/mods}, spelled as the asset browser's root is. */
    public static File modsDir() {
        return new File(LDLib2.getAssetsDir().getParentFile(), "mods");
    }

    public static File mirrorDir(String modId) {
        return new File(modsDir(), modId);
    }

    /**
     * Copies and mounts every declaring mod, except those whose namespace is in {@code mounted} already. A copy left
     * from an earlier start for one of those is removed, or it would sit in the browser beside the real home.
     */
    static void mirrorDeclaredMods(Set<String> mounted) {
        var kept = new HashSet<String>();
        for (var mod : ModList.get().getMods()) {
            if (!declares(mod)) continue;
            var modId = mod.getModId();
            if (mounted.contains(modId)) {
                LDLib2.LOGGER.info("Not copying the assets of {}: the namespace is mounted already", modId);
                continue;
            }
            var file = mod.getOwningFile().getFile();
            var source = file.findResource("assets", modId);
            if (!Files.isDirectory(source)) {
                LDLib2.LOGGER.warn("{} declares {} but has no assets/{}/", modId, AssetMounts.MOD_PROPERTY, modId);
                continue;
            }
            var target = mirrorDir(modId);
            try {
                mirror(source, target, stampOf(mod, file.getFilePath()));
                kept.add(modId);
                AssetMounts.mount(modId, target, false, AssetMounts.Kind.MOD, mod.getDisplayName());
            } catch (IOException | UncheckedIOException e) {
                LDLib2.LOGGER.error("Failed to copy the assets of {} to {}", modId, target, e);
            }
        }
        removeStale(modsDir(), kept);
    }

    private static boolean declares(IModInfo mod) {
        var value = mod.getModProperties().get(AssetMounts.MOD_PROPERTY);
        return Boolean.TRUE.equals(value) || "true".equals(value);
    }

    /** What tells one build of a mod file from another, or null for a folder, which is copied every time. */
    @Nullable
    private static String stampOf(IModInfo mod, Path modFile) {
        try {
            if (!Files.isRegularFile(modFile)) return null;
            return mod.getVersion() + "\n" + modFile.toAbsolutePath() + "\n" + Files.size(modFile) + "\n"
                    + Files.getLastModifiedTime(modFile).toMillis();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Makes {@code target} a copy of the folder {@code source} (any file system: a jar's, or the default one) unless
     * the stamp beside it says it already is one.
     *
     * @param stamp what identifies this version of {@code source}; null to copy regardless.
     * @return whether it copied.
     */
    public static boolean mirror(Path source, File target, @Nullable String stamp) throws IOException {
        var stampFile = new File(target.getParentFile(), target.getName() + STAMP_SUFFIX);
        if (stamp != null && target.isDirectory() && stampFile.isFile()
                && stamp.equals(Files.readString(stampFile.toPath(), StandardCharsets.UTF_8))) {
            return false;
        }
        var targetPath = target.toPath();
        var parent = targetPath.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        var copying = parent.resolve(target.getName() + ".copying");
        deleteTree(copying);
        Files.createDirectories(copying);
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                // a jar's file system separates with '/', which the default one takes too
                var copy = copying.resolve(source.relativize(file).toString());
                Files.createDirectories(copy.getParent());
                Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
        // the stamp goes first: a stamp without a matching folder only means the next start copies again
        Files.deleteIfExists(stampFile.toPath());
        deleteTree(targetPath);
        try {
            Files.move(copying, targetPath, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(copying, targetPath);
        }
        // written for a folder too (empty, matching nothing), so the copy is still known to be ours when it goes stale
        Files.writeString(stampFile.toPath(), stamp == null ? "" : stamp, StandardCharsets.UTF_8);
        return true;
    }

    /** Deletes every copy in {@code directory} that has a stamp beside it and is not in {@code kept}. */
    public static void removeStale(File directory, Set<String> kept) {
        var stamps = directory.listFiles((dir, name) -> name.endsWith(STAMP_SUFFIX));
        if (stamps == null) return;
        for (var stampFile : stamps) {
            var modId = stampFile.getName().substring(0, stampFile.getName().length() - STAMP_SUFFIX.length());
            if (kept.contains(modId)) continue;
            try {
                deleteTree(new File(directory, modId).toPath());
                Files.deleteIfExists(stampFile.toPath());
                LDLib2.LOGGER.info("Removed the stale copy of the assets of {}", modId);
            } catch (IOException e) {
                LDLib2.LOGGER.warn("Failed to remove the copied assets of {}", modId, e);
            }
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) throw exc;
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
