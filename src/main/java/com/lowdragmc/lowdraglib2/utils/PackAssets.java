package com.lowdragmc.lowdraglib2.utils;

import com.lowdragmc.lowdraglib2.LDLib2;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the packs hold under {@code assets/<namespace>/}: the lower layers of a namespace's files ({@link AssetFiles}),
 * the mods' jars at the bottom and the resource packs above them, in their order. The namespace's own folder lies over
 * all of them.
 * <p>
 * A file is looked up in the packs holding its namespace, topmost first, as vanilla looks one up; which packs hold which
 * namespace is worked out once per resource reload ({@link #clear}).
 * <p>
 * What is <em>listed</em> (what an editor browses, what a loader collects) is what the mods' jars hold, in the
 * namespaces holding a file some registered suffix ends ({@link #registerSuffix}): every mod has textures and lang
 * files, and namespaces of only those are nobody's assets. The jars are walked once, the first time a listing is asked
 * for; they do not change while the game runs. A file only a resource pack adds is still found by its reference, but
 * not listed.
 * <p>
 * A name need not be a resource path: a model's import names its files after what is in the model, capitals, spaces
 * and all. The packs only hand out resource paths, so such a file is read from its jar by its own name, and a resource
 * pack cannot lie over it; a file of the same path in the namespace's own folder still does.
 * <p>
 * Left out: LDLib2's own pack of the game directory's {@code ldlib2/} (that is the top layer, read as files), vanilla's
 * (it holds nothing made in an editor), and a namespace mounted on a folder of its own ({@link AssetMounts}): in a
 * mod's dev run its source folder is all of it, and the build's copy of that folder is never read.
 */
public final class PackAssets {
    /** What the jars hold in one folder of a namespace: the names of its folders and of its files, each sorted. */
    public record Folder(List<String> folders, List<String> files) {}

    /**
     * One namespace in the jars: where it is in each, the topmost first — the last mod in load order, as NeoForge stacks
     * the mods' packs, so a name read from the jars comes from the mod the packs would have given — and the suffixes its
     * files have.
     */
    private record Namespace(List<Root> roots, Set<String> suffixes) {}

    /** A namespace's folder in one mod's jar, and the jar's name, which is what NeoForge titles the mod's pack. */
    private record Root(Path path, String source) {}

    private static final Set<String> SUFFIXES = ConcurrentHashMap.newKeySet();

    /** By namespace, the packs holding it, topmost first; null until worked out after a reload. */
    @Nullable
    private static volatile Map<String, List<PackResources>> packs;
    /** Moves on every reload, so what was read from the packs can tell it is from before. */
    private static volatile int generation = 1;

    @Nullable
    private static volatile Map<String, Namespace> jars;
    private static final Map<String, Map<String, Folder>> listings = new ConcurrentHashMap<>();

    private PackAssets() {}

    /**
     * A file name ending that marks a namespace as holding assets: a resource type's file extension, a project type's
     * suffix. LDLib2 registers its own resource and project types'; a mod whose files are read by neither registers
     * its own.
     */
    public static void registerSuffix(String suffix) {
        if (suffix != null && !suffix.isEmpty()) {
            SUFFIXES.add(suffix);
        }
    }

    /** Forgets which packs hold what: the packs were reloaded. */
    public static void clear() {
        synchronized (PackAssets.class) {
            packs = null;
            generation++;
        }
    }

    /** Moves on every reload: stamp what was read from the packs with it. */
    public static int generation() {
        return generation;
    }

    // ------------------------------------------------------------------------------------- lookup

    /**
     * The file at {@code path} in {@code namespace} in the topmost pack holding it: its {@code assets/}, else its
     * {@code data/}. Failing that, the mods' jars themselves, the lowest layer, by the file's own name: a pack only
     * hands out resource paths; before the packs are first loaded (a mod reading its tables during its setup) there are
     * no packs to ask; and a side may leave a mod's pack out.
     */
    @Nullable
    public static IoSupplier<InputStream> open(String namespace, String path) {
        var location = ResourceLocation.tryBuild(namespace, path);
        if (location != null) {
            for (var pack : packsHolding(namespace)) {
                var resource = resourceOf(pack, location);
                if (resource != null) return resource;
            }
        }
        if (path.isEmpty() || AssetMounts.get(namespace) != null) return null;
        var held = jars().get(namespace);
        if (held == null) return null;
        for (var root : held.roots()) {
            var file = find(root.path(), path);
            if (file != null) return () -> Files.newInputStream(file);
        }
        return null;
    }

    @Nullable
    public static IoSupplier<InputStream> open(ResourceLocation location) {
        return open(location.getNamespace(), location.getPath());
    }

    /**
     * What a person would call where the file at {@code path} in {@code namespace} is read from, the resource pack or
     * the mod whose jar holds it; null when nothing does.
     */
    @Nullable
    public static String sourceOf(String namespace, String path) {
        var location = ResourceLocation.tryBuild(namespace, path);
        var pack = location == null ? null : packOf(location);
        if (pack != null) return pack.location().title().getString();
        var root = rootHolding(namespace, path);
        return root == null ? null : root.source();
    }

    @Nullable
    private static PackResources packOf(ResourceLocation location) {
        for (var pack : packsHolding(location.getNamespace())) {
            if (resourceOf(pack, location) != null) return pack;
        }
        return null;
    }

    @Nullable
    private static IoSupplier<InputStream> resourceOf(PackResources pack, ResourceLocation location) {
        var resource = pack.getResource(PackType.CLIENT_RESOURCES, location);
        return resource != null ? resource : pack.getResource(PackType.SERVER_DATA, location);
    }

    /** The topmost jar holding a file at {@code path} in {@code namespace}. */
    @Nullable
    private static Root rootHolding(String namespace, String path) {
        if (path.isEmpty() || AssetMounts.get(namespace) != null) return null;
        var held = jars().get(namespace);
        if (held == null) return null;
        for (var root : held.roots()) {
            if (find(root.path(), path) != null) return root;
        }
        return null;
    }

    /** The file at {@code path} under {@code root}, or null when there is none; never anything outside it. */
    @Nullable
    static Path find(Path root, String path) {
        var file = root.resolve(path).normalize();
        return file.startsWith(root) && Files.isRegularFile(file) ? file : null;
    }

    private static List<PackResources> packsHolding(String namespace) {
        if (AssetMounts.get(namespace) != null) return List.of();
        var known = packs;
        if (known == null) {
            known = workOutPacks();
        }
        return known.getOrDefault(namespace, List.of());
    }

    private static synchronized Map<String, List<PackResources>> workOutPacks() {
        var known = packs;
        if (known != null) return known;
        var manager = ResourceHelper.getResourceManager();
        // nothing loaded yet: asked again once there is
        if (manager == null) return Map.of();
        var byNamespace = new HashMap<String, List<PackResources>>();
        for (var pack : ResourceHelper.packsTopFirst(manager)) {
            if (pack instanceof CustomResourcePack || pack instanceof VanillaPackResources) continue;
            var namespaces = new HashSet<>(pack.getNamespaces(PackType.CLIENT_RESOURCES));
            namespaces.addAll(pack.getNamespaces(PackType.SERVER_DATA));
            for (var namespace : namespaces) {
                byNamespace.computeIfAbsent(namespace, key -> new ArrayList<>()).add(pack);
            }
        }
        var frozen = new HashMap<String, List<PackResources>>();
        byNamespace.forEach((namespace, holding) -> frozen.put(namespace, List.copyOf(holding)));
        known = Map.copyOf(frozen);
        packs = known;
        return known;
    }

    // ------------------------------------------------------------------------------------- listing

    /** The namespaces the mods' jars hold a file of a {@linkplain #registerSuffix registered} suffix in, sorted. */
    public static List<String> namespaces() {
        var found = new ArrayList<String>();
        jars().forEach((namespace, held) -> {
            if (isListed(namespace, held)) found.add(namespace);
        });
        return found;
    }

    /**
     * What the mods' jars hold at {@code path} in {@code namespace} ({@code ""} for the namespace's own folder), or
     * null when they hold no such folder, or the namespace holds no assets ({@link #namespaces}).
     */
    @Nullable
    public static Folder folder(String namespace, String path) {
        var held = jars().get(namespace);
        if (held == null || !isListed(namespace, held)) return null;
        return listings.computeIfAbsent(namespace, key -> list(held)).get(path);
    }

    /** A namespace mounted on a folder of its own is that folder only; one holding no assets is nobody's. */
    private static boolean isListed(String namespace, Namespace held) {
        return AssetMounts.get(namespace) == null && holdsAssets(held);
    }

    /** A folder in a namespace: {@code path} is {@code ""} for the namespace's own. */
    public record Place(String namespace, String path) {}

    /**
     * Every folder in the mods' jars that holds a file whose name ends with {@code suffix}, in namespace and path
     * order: a resource type offers each as a provider of its own, as it does a mount's folders.
     */
    public static List<Place> foldersHolding(String suffix) {
        var found = new ArrayList<Place>();
        jars().forEach((namespace, held) -> {
            if (AssetMounts.get(namespace) != null || !holds(held, suffix)) return;
            new TreeMap<>(listings.computeIfAbsent(namespace, key -> list(held))).forEach((path, folder) -> {
                for (var file : folder.files()) {
                    if (file.length() > suffix.length() && file.endsWith(suffix)) {
                        found.add(new Place(namespace, path));
                        return;
                    }
                }
            });
        });
        return found;
    }

    private static boolean holdsAssets(Namespace held) {
        for (var suffix : SUFFIXES) {
            if (holds(held, suffix)) return true;
        }
        return false;
    }

    private static boolean holds(Namespace held, String suffix) {
        for (var own : held.suffixes()) {
            if (own.endsWith(suffix)) return true;
        }
        return false;
    }

    /**
     * The namespaces in the mods' jars, each with what its files' names end with — everything from the first dot of a
     * name, so whether a suffix is among them is a question about a handful of strings, and one registered late is
     * answered without walking the jars again. Walked once: the jars do not change while the game runs, and which
     * namespaces are mounted is asked of each question instead.
     */
    private static Map<String, Namespace> jars() {
        var known = jars;
        return known != null ? known : walkJars();
    }

    private static synchronized Map<String, Namespace> walkJars() {
        var known = jars;
        if (known != null) return known;
        var modList = ModList.get();
        // the mods are not known yet: asked again once they are
        if (modList == null) return Map.of();
        var started = System.nanoTime();
        var roots = new TreeMap<String, List<Root>>();
        var suffixes = new HashMap<String, Set<String>>();
        for (var info : modList.getModFiles()) {
            if (isMinecraft(info)) continue;
            var assets = info.getFile().findResource("assets");
            if (!Files.isDirectory(assets)) continue;
            var source = info.getFile().getFileName();
            try (var namespaces = Files.list(assets)) {
                for (var folder : namespaces.toList()) {
                    var namespace = folder.getFileName().toString().replace("/", "");
                    if (!Files.isDirectory(folder) || !ResourceLocation.isValidNamespace(namespace)) continue;
                    roots.computeIfAbsent(namespace, key -> new ArrayList<>()).add(new Root(folder, source));
                    addSuffixes(folder, suffixes.computeIfAbsent(namespace, key -> new HashSet<>()));
                }
            } catch (IOException | UncheckedIOException e) {
                LDLib2.LOGGER.error("Failed to list the assets of {}", info.getFile().getFilePath(), e);
            }
        }
        var walked = new LinkedHashMap<String, Namespace>();
        roots.forEach((namespace, where) -> walked.put(namespace,
                new Namespace(List.copyOf(where.reversed()), Set.copyOf(suffixes.get(namespace)))));
        known = Collections.unmodifiableMap(walked);
        jars = known;
        LDLib2.LOGGER.info("Listed the assets of {} namespaces in the mods' jars in {} ms", walked.size(),
                (System.nanoTime() - started) / 1_000_000);
        return known;
    }

    private static boolean isMinecraft(IModFileInfo info) {
        for (var mod : info.getMods()) {
            if ("minecraft".equals(mod.getModId())) return true;
        }
        return false;
    }

    /**
     * Adds what the names of the files under {@code folder} end with, from their first dot. Every mod's every asset
     * passes through here at startup: the attributes come with the walk rather than asked for again per file.
     */
    static void addSuffixes(Path folder, Set<String> into) throws IOException {
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (attributes.isRegularFile()) {
                    var name = file.getFileName().toString();
                    var dot = name.indexOf('.');
                    if (dot >= 0) into.add(name.substring(dot));
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static Map<String, Folder> list(Namespace held) {
        return list(held.roots().stream().map(Root::path).toList());
    }

    /** Every folder of one namespace across the jars, by its path in the namespace. */
    static Map<String, Folder> list(List<Path> roots) {
        var folders = new HashMap<String, TreeSet<String>>();
        var files = new HashMap<String, TreeSet<String>>();
        folders.put("", new TreeSet<>());
        files.put("", new TreeSet<>());
        for (var root : roots) {
            try (var walk = Files.walk(root)) {
                walk.forEach(entry -> {
                    if (entry.equals(root)) return;
                    var path = root.relativize(entry).toString().replace('\\', '/');
                    if (!isFilePath(path)) return;
                    var slash = path.lastIndexOf('/');
                    var parent = slash < 0 ? "" : path.substring(0, slash);
                    var name = path.substring(slash + 1);
                    if (Files.isDirectory(entry)) {
                        folders.computeIfAbsent(parent, key -> new TreeSet<>()).add(name);
                        folders.computeIfAbsent(path, key -> new TreeSet<>());
                        files.computeIfAbsent(path, key -> new TreeSet<>());
                    } else {
                        files.computeIfAbsent(parent, key -> new TreeSet<>()).add(name);
                    }
                });
            } catch (IOException | UncheckedIOException e) {
                LDLib2.LOGGER.error("Failed to list {}", root, e);
            }
        }
        var listed = new HashMap<String, Folder>();
        folders.forEach((path, names) -> listed.put(path, new Folder(List.copyOf(names),
                List.copyOf(files.getOrDefault(path, new TreeSet<>())))));
        return Map.copyOf(listed);
    }

    /**
     * Whether a path in a jar could be a path on any disk too. A jar takes any name, but what is listed is handed out
     * as a {@link java.io.File} in the namespace's folder, and on Windows such a name cannot even be made into one.
     */
    static boolean isFilePath(String path) {
        for (var name : path.split("/", -1)) {
            if (name.isEmpty() || name.endsWith(".") || name.endsWith(" ")) return false;
            for (int i = 0; i < name.length(); i++) {
                var c = name.charAt(i);
                if (c < 0x20 || "\\:*?\"<>|".indexOf(c) >= 0) return false;
            }
        }
        return true;
    }
}
