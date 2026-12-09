package com.lowdragmc.lowdraglib2.utils;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * A namespace's files as everything reads them, in layers: its own folder on top — the game directory's
 * {@code ldlib2/assets/<namespace>/}, or the folder it is mounted on ({@link AssetMounts}) — and under it what the packs
 * hold for it ({@link PackAssets}): the resource packs, then the mods' jars. A path is read from the topmost layer
 * holding it, as Minecraft reads a texture. Nothing has to be declared: a mod's jar is a layer like any other.
 * <p>
 * Only the top layer is ever written. What the packs hold and the folder does not is read-only
 * ({@link #isReadOnly}): it can be opened, referenced and copied. A file of the same path saved into the folder lies
 * over it, the way a resource pack lies over a mod.
 * <p>
 * A file only in the packs is still named by the {@link File} it would be in the folder, so references and the code
 * that handles files by path treat it as any other; the questions only the layers can answer — is it there, read it,
 * list the folder — go through here.
 */
public final class AssetFiles {

    /** Where a file in the assets folder is in its namespace: {@code path} is {@code ""} for the namespace's folder. */
    private record Spot(String namespace, String path) {}

    @Nullable
    private static volatile Path assets;

    private AssetFiles() {}

    /**
     * The assets folder, absolute; null outside a game (no game directory, as in a unit test), where a folder is what
     * is on disk and nothing else.
     */
    @Nullable
    private static Path assets() {
        var known = assets;
        if (known == null && Platform.getGamePath() != null) {
            known = LDLib2.getAssetsDir().toPath().toAbsolutePath().normalize();
            assets = known;
        }
        return known;
    }

    /**
     * Where a file in the assets folder is in its namespace, or null when it is not in a namespace the packs can hold
     * a part of: outside the assets folder, or a mounted namespace's (its own folder is all of it). Any name: a mod's
     * jar holds the names a model's import makes, capitals and all ({@link PackAssets}).
     */
    @Nullable
    private static Spot spotOf(File file) {
        var assets = assets();
        var path = pathOf(file);
        if (assets == null || path == null || !path.startsWith(assets) || path.equals(assets)) return null;
        var relative = assets.relativize(path).toString().replace('\\', '/');
        var slash = relative.indexOf('/');
        var namespace = slash < 0 ? relative : relative.substring(0, slash);
        var rest = slash < 0 ? "" : relative.substring(slash + 1);
        if (!ResourceLocation.isValidNamespace(namespace) || AssetMounts.get(namespace) != null) return null;
        return new Spot(namespace, rest);
    }

    private static boolean isAssetsFolder(File file) {
        var assets = assets();
        return assets != null && assets.equals(pathOf(file));
    }

    /** Null for a name no path can hold, as one typed into a file dialog may be. */
    @Nullable
    private static Path pathOf(File file) {
        try {
            return file.toPath().toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * What a folder holds, its own entries first; then, in a namespace's folder, what only the packs hold there, as
     * entries marked {@linkplain FileUtility.DirEntry#packed() packed}. In the assets folder itself, the namespaces the
     * mods' jars hold assets in ({@link PackAssets#namespaces}) are among its folders.
     */
    public static List<FileUtility.DirEntry> list(File directory) {
        var entries = FileUtility.listDirectory(directory);
        List<String> folders;
        List<String> files;
        if (isAssetsFolder(directory)) {
            folders = PackAssets.namespaces();
            files = List.of();
        } else {
            var spot = spotOf(directory);
            var held = spot == null ? null : PackAssets.folder(spot.namespace(), spot.path());
            if (held == null) return entries;
            folders = held.folders();
            files = held.files();
        }
        if (folders.isEmpty() && files.isEmpty()) return entries;
        var own = new HashSet<String>();
        for (var entry : entries) {
            own.add(entry.file().getName());
        }
        var merged = new ArrayList<>(entries);
        var stamp = packedStamp();
        for (var name : folders) {
            if (own.add(name)) merged.add(new FileUtility.DirEntry(new File(directory, name), true, false, 0, stamp, true));
        }
        for (var name : files) {
            if (own.add(name)) merged.add(new FileUtility.DirEntry(new File(directory, name), false, true, 0, stamp, true));
        }
        return merged;
    }

    /**
     * Whether {@code file} is only in the packs: not in its namespace's folder, but held by a pack under the same path.
     * Read-only, see {@link #isReadOnly}.
     */
    public static boolean isPacked(File file) {
        if (file.exists()) return false;
        var spot = spotOf(file);
        if (spot == null) return false;
        if (spot.path().isEmpty()) {
            return PackAssets.folder(spot.namespace(), "") != null;
        }
        return PackAssets.folder(spot.namespace(), spot.path()) != null || isPackedFile(spot);
    }

    /**
     * Whether a pack holds a file at the spot: the jars' listing first, which asks nothing of the packs, then the packs
     * themselves, for what only a resource pack adds, or a jar whose namespace is not listed.
     */
    private static boolean isPackedFile(Spot spot) {
        var path = spot.path();
        var slash = path.lastIndexOf('/');
        var held = PackAssets.folder(spot.namespace(), slash < 0 ? "" : path.substring(0, slash));
        if (held != null && Collections.binarySearch(held.files(), path.substring(slash + 1)) >= 0) return true;
        return PackAssets.open(spot.namespace(), path) != null;
    }

    /** Whether nothing may write to {@code file} where it is: it is only in the packs. Copying it out is fine. */
    public static boolean isReadOnly(File file) {
        return isPacked(file);
    }

    /**
     * Whether moving or deleting {@code file} would leave something behind: it is a folder some of whose contents
     * only the packs hold, or is such a thing itself. Those can be copied, not moved, renamed or deleted.
     */
    public static boolean holdsPacked(File file) {
        if (isPacked(file)) return true;
        if (isAssetsFolder(file)) return !PackAssets.namespaces().isEmpty();
        var spot = spotOf(file);
        return spot != null && PackAssets.folder(spot.namespace(), spot.path()) != null;
    }

    public static boolean exists(File file) {
        return file.exists() || isPacked(file);
    }

    public static boolean isFile(File file) {
        if (file.exists()) return file.isFile();
        var spot = spotOf(file);
        if (spot == null || spot.path().isEmpty()) return false;
        return PackAssets.folder(spot.namespace(), spot.path()) == null && isPackedFile(spot);
    }

    public static boolean isDirectory(File file) {
        if (file.exists()) return file.isDirectory();
        var spot = spotOf(file);
        return spot != null && PackAssets.folder(spot.namespace(), spot.path()) != null;
    }

    /**
     * {@link File#lastModified()} of a file in its folder; for one only in the packs, a stamp that moves on every
     * reload of the packs and is never a file's, so a file saved over it, or the packs changing under it, both read as
     * a change. 0 when it is nowhere.
     */
    public static long lastModified(File file) {
        var modified = file.lastModified();
        if (modified != 0) return modified;
        return isPacked(file) ? packedStamp() : 0;
    }

    /** Never a file's time, nor the -1 or 0 callers keep for no file. */
    private static long packedStamp() {
        return Long.MIN_VALUE + PackAssets.generation();
    }

    /** {@link File#length()}, or 0 for a file only in the packs (they do not say without reading it). */
    public static long length(File file) {
        return file.length();
    }

    /** Reads {@code file}: from its folder, or else from the topmost pack holding it. */
    public static InputStream open(File file) throws IOException {
        if (file.isFile()) {
            return Files.newInputStream(file.toPath());
        }
        var spot = spotOf(file);
        var resource = spot == null || spot.path().isEmpty() ? null : PackAssets.open(spot.namespace(), spot.path());
        if (resource == null) {
            throw new FileNotFoundException(file.getPath());
        }
        return resource.get();
    }

    /**
     * {@link FileUtility#readNbt}, through the layers: the folder's file, else the topmost pack's.
     *
     * @return the file's compound, or null when no layer holds it
     */
    @Nullable
    public static CompoundTag readNbt(File file) throws IOException {
        if (file.isFile()) {
            return FileUtility.readNbt(file.toPath());
        }
        if (!isFile(file)) return null;
        try (var in = new DataInputStream(new BufferedInputStream(open(file)))) {
            return NbtIo.read(in, NbtAccounter.unlimitedHeap());
        }
    }

    /**
     * What {@code file} is read from when it is only in the packs, as a person would name it — the mod's file or the
     * resource pack — or null when it is in its folder or nowhere.
     */
    @Nullable
    public static String sourceOf(File file) {
        if (file.exists()) return null;
        var spot = spotOf(file);
        if (spot == null) return null;
        var source = spot.path().isEmpty() ? null : PackAssets.sourceOf(spot.namespace(), spot.path());
        if (source != null) return source;
        return spot.path().isEmpty() || PackAssets.folder(spot.namespace(), spot.path()) != null
                ? spot.namespace() : null;
    }
}
