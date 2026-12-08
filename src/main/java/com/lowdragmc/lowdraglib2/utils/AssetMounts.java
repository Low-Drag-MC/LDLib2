package com.lowdragmc.lowdraglib2.utils;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where a namespace's resource files live, when that is not the game directory's {@code ldlib2/assets/<namespace>/}.
 * <p>
 * A reference names a namespace and a path ({@code file(./ldlib2/assets/<namespace>/<path>)}), not where the
 * namespace is on disk. {@link com.lowdragmc.lowdraglib2.editor.resource.FilePath} asks this table when it turns a
 * reference into a file and a file back into a reference, so the assets a mod ships are found by the same references
 * they were made with, in its dev run and in a player's game alike. Unreal's plugin mount points: {@code /PluginName/}
 * is the plugin's {@code Content} folder, wherever the plugin is.
 * <p>
 * Not in the editor's package: a dedicated server reads a mod's assets through it too.
 * <p>
 * One home per namespace: a mounted namespace is looked up in its mount only, never also in the game directory. An
 * overlay of several folders would cost a file check per folder on every reference resolved, and references are
 * resolved on hot paths.
 * <p>
 * The mounts made at startup ({@link #init}):
 * <ul>
 *     <li>development, writable: {@code -Dldlib2.assets.<namespace>=<folder>}, a mod's own source folder in its dev
 *     run, so what the editor saves there is what gets committed;</li>
 *     <li>mod, read-only: a mod that sets {@code ldlib2_assets = true} under {@code [modproperties.<modid>]} in its
 *     {@code neoforge.mods.toml} has its {@code assets/<modid>/} copied out of its jar into
 *     {@code ldlib2/mods/<modid>/} ({@link AssetMirror}). A copy rather than reading the jar, because everything
 *     that handles a resource file — the asset browser, the providers, {@code FilePath#file} — works on files.</li>
 * </ul>
 */
public final class AssetMounts {
    /** {@code -Dldlib2.assets.<namespace>=<folder>} mounts a namespace on a folder, writable. */
    public static final String DEVELOPMENT_PROPERTY_PREFIX = "ldlib2.assets.";
    /** The key under {@code [modproperties.<modid>]} by which a mod declares its assets folder holds resources. */
    public static final String MOD_PROPERTY = "ldlib2_assets";
    private static final String ASSETS_PREFIX = "./ldlib2/assets/";

    public enum Kind {
        /** A mod's source folder in its dev run. */
        DEVELOPMENT,
        /** What a mod ships, copied out of its jar. */
        MOD,
        /** Mounted from code. */
        CUSTOM
    }

    /** One namespace's home. */
    public static final class Mount {
        @Getter
        private final String namespace;
        @Getter
        private final File directory;
        @Getter
        private final boolean writable;
        @Getter
        private final Kind kind;
        /** What to call it where people see it: the mod's name, or the namespace. */
        @Getter
        private final String displayName;
        private final Path absolute;

        private Mount(String namespace, File directory, boolean writable, Kind kind, String displayName) {
            this.namespace = namespace;
            this.directory = directory;
            this.writable = writable;
            this.kind = kind;
            this.displayName = displayName;
            this.absolute = directory.toPath().toAbsolutePath().normalize();
        }

        /** Whether {@code file} is this mount's folder or inside it, however it is spelled. */
        public boolean contains(File file) {
            return contains(file.toPath());
        }

        private boolean contains(Path path) {
            return path.toAbsolutePath().normalize().startsWith(absolute);
        }

        /** Whether {@code file} is this mount's folder itself, however it is spelled. */
        public boolean isFolder(File file) {
            return file.toPath().toAbsolutePath().normalize().equals(absolute);
        }

        /** The game-relative path of a file inside this mount, as a reference spells it. */
        private String assetPathOf(Path absolutePath) {
            var relative = absolute.relativize(absolutePath).toString().replace('\\', '/');
            return relative.isEmpty() ? ASSETS_PREFIX + namespace : ASSETS_PREFIX + namespace + "/" + relative;
        }

        @Override
        public String toString() {
            return namespace + " -> " + directory + (writable ? "" : " (read-only)");
        }
    }

    /** A folder in a mount, with the names of the files directly in it. */
    public record Folder(Mount mount, File directory, String name, List<String> files) {}

    private static volatile Map<String, Mount> mounts = Map.of();
    /** Bumped on every change, so what was worked out from the mounts can tell it is stale. */
    @Getter
    private static volatile int version;
    private static boolean initialized;
    /** {@link #foldersHolding}'s walk of the mounts, made at {@link #walkedVersion}. */
    private static List<Folder> walked = List.of();
    private static int walkedVersion = -1;

    private AssetMounts() {}

    /**
     * Makes the startup mounts: the development ones from the system properties, then a read-only copy of each
     * declaring mod's assets whose namespace has none ({@link AssetMirror#mirrorDeclaredMods}). Once; the mods are
     * all known by the time LDLib2 is constructed.
     */
    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        for (var entry : System.getProperties().entrySet()) {
            if (!(entry.getKey() instanceof String key) || !key.startsWith(DEVELOPMENT_PROPERTY_PREFIX)) continue;
            var namespace = key.substring(DEVELOPMENT_PROPERTY_PREFIX.length());
            var folder = String.valueOf(entry.getValue());
            if (!ResourceLocation.isValidNamespace(namespace) || folder.isBlank()) {
                LDLib2.LOGGER.error("Ignoring {}={}: not a namespace and a folder", key, folder);
                continue;
            }
            var directory = new File(folder);
            if (!directory.isDirectory() && !directory.mkdirs()) {
                LDLib2.LOGGER.error("Ignoring {}={}: the folder cannot be created", key, folder);
                continue;
            }
            try {
                mount(namespace, directory, true, Kind.DEVELOPMENT, namespace);
            } catch (IllegalArgumentException e) {
                LDLib2.LOGGER.error("Ignoring {}={}: {}", key, folder, e.getMessage());
            }
        }
        AssetMirror.mirrorDeclaredMods(Set.copyOf(mounts.keySet()));
        for (var mount : mounts.values()) {
            warnIfShadowed(mount);
        }
    }

    /**
     * Makes {@code directory} the home of {@code namespace}, replacing whatever was its home before. From then on,
     * every reference into the namespace resolves there, and a file there is referenced as part of the namespace.
     */
    public static synchronized Mount mount(String namespace, File directory, boolean writable, Kind kind,
                                           String displayName) {
        var mount = new Mount(namespace, directory, writable, kind, displayName);
        if (mount.absolute.startsWith(LDLib2.getAssetsDir().toPath().toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("A mount cannot be under ldlib2/assets: " + directory);
        }
        var grown = new LinkedHashMap<>(mounts);
        grown.put(namespace, mount);
        mounts = Map.copyOf(grown);
        version++;
        LDLib2.LOGGER.info("Mounted {}", mount);
        return mount;
    }

    /** Sends the namespace back to the game directory. */
    public static synchronized boolean unmount(String namespace) {
        if (!mounts.containsKey(namespace)) return false;
        var shrunk = new LinkedHashMap<>(mounts);
        shrunk.remove(namespace);
        mounts = Map.copyOf(shrunk);
        version++;
        return true;
    }

    @Nullable
    public static Mount get(String namespace) {
        return mounts.get(namespace);
    }

    public static Collection<Mount> all() {
        return List.copyOf(mounts.values());
    }

    /** The folder a namespace's files are in: its mount's, or {@code ldlib2/assets/<namespace>/}. */
    public static File directoryOf(String namespace) {
        var mount = mounts.get(namespace);
        return mount != null ? mount.directory : new File(LDLib2.getAssetsDir(), namespace);
    }

    /** The mount {@code file} is in, if any. */
    @Nullable
    public static Mount containing(File file) {
        var current = mounts;
        if (current.isEmpty()) return null;
        var path = file.toPath().toAbsolutePath().normalize();
        for (var mount : current.values()) {
            if (mount.contains(path)) return mount;
        }
        return null;
    }

    /** Whether {@code file} is in a mount nothing may write to: a mod's copy. */
    public static boolean isReadOnly(File file) {
        var mount = containing(file);
        return mount != null && !mount.writable;
    }

    /** Whether {@code file} is a mount's folder or holds one: moved or deleted, it would take a namespace with it. */
    public static boolean holdsMount(File file) {
        var current = mounts;
        if (current.isEmpty()) return false;
        var path = file.toPath().toAbsolutePath().normalize();
        for (var mount : current.values()) {
            if (mount.absolute.startsWith(path)) return true;
        }
        return false;
    }

    /**
     * Every folder in a mount that holds a file whose name ends with {@code suffix}: a resource type lists each as a
     * provider of its own, as it does the global folder ({@code ResourceInstance#buildBuiltin()}), so a mod's resources
     * are offered wherever that type is picked. One provider per folder rather than one over the whole mount: a
     * provider makes, renames and copies into its own folder, and the asset browser shares the provider of the exact
     * folder it shows. The mounts are walked once, on the first ask after they change.
     */
    public static List<Folder> foldersHolding(String suffix) {
        var held = new ArrayList<Folder>();
        for (var folder : walk()) {
            for (var file : folder.files) {
                if (file.length() > suffix.length() && file.endsWith(suffix)) {
                    held.add(folder);
                    break;
                }
            }
        }
        return held;
    }

    private static synchronized List<Folder> walk() {
        if (walkedVersion == version) return walked;
        var found = new ArrayList<Folder>();
        for (var mount : mounts.values()) {
            walk(mount, mount.directory, "", found);
        }
        walked = List.copyOf(found);
        walkedVersion = version;
        return walked;
    }

    private static void walk(Mount mount, File directory, String relative, List<Folder> into) {
        var files = new ArrayList<String>();
        var subfolders = new ArrayList<File>();
        for (var entry : FileUtility.listDirectory(directory)) {
            if (entry.directory()) {
                subfolders.add(entry.file());
            } else if (entry.regularFile()) {
                files.add(entry.file().getName());
            }
        }
        if (!files.isEmpty()) {
            var name = relative.isEmpty() ? mount.displayName : mount.displayName + "/" + relative;
            into.add(new Folder(mount, directory, name, List.copyOf(files)));
        }
        for (var subfolder : subfolders) {
            walk(mount, subfolder, relative.isEmpty() ? subfolder.getName() : relative + "/" + subfolder.getName(), into);
        }
    }

    /**
     * The file a game-relative {@code ./ldlib2/assets/<namespace>/<path>} names when the namespace is mounted, or null
     * when it is not (and for any other shape), which leaves it to the game directory.
     */
    @Nullable
    public static File resolve(String gameRelative) {
        var current = mounts;
        if (current.isEmpty() || !gameRelative.startsWith(ASSETS_PREFIX)) return null;
        var rest = gameRelative.substring(ASSETS_PREFIX.length());
        var slash = rest.indexOf('/');
        var mount = current.get(slash < 0 ? rest : rest.substring(0, slash));
        if (mount == null) return null;
        return slash < 0 || slash == rest.length() - 1 ? mount.directory : new File(mount.directory, rest.substring(slash + 1));
    }

    /**
     * {@code ./ldlib2/assets/<namespace>/<path>} for a path inside a mount, given game-relative ({@code ./...}) or
     * absolute; null for a path in no mount.
     */
    @Nullable
    public static String toAssetPath(String normalized) {
        var current = mounts;
        // already a reference's spelling, the common case: a mount is never under ldlib2/assets
        if (current.isEmpty() || normalized.startsWith(ASSETS_PREFIX)) return null;
        Path path;
        try {
            path = normalized.startsWith("./")
                    ? Platform.getGamePath().resolve(normalized.substring(2))
                    : Path.of(normalized);
            path = path.toAbsolutePath().normalize();
        } catch (Exception e) {
            return null;
        }
        for (var mount : current.values()) {
            if (mount.contains(path)) return mount.assetPathOf(path);
        }
        return null;
    }

    private static void warnIfShadowed(Mount mount) {
        var shadowed = new File(LDLib2.getAssetsDir(), mount.namespace);
        var files = shadowed.list();
        if (files != null && files.length > 0) {
            LDLib2.LOGGER.warn("{} is not read: the namespace {} is mounted on {}", shadowed, mount.namespace,
                    mount.directory);
        }
    }
}
