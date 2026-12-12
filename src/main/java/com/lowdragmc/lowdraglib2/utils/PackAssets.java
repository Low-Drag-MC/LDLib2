package com.lowdragmc.lowdraglib2.utils;

import com.lowdragmc.lowdraglib2.LDLib2;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.fml.ModList;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.jetbrains.annotations.Nullable;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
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
 * namespace is worked out once per set of packs.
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

    /**
     * A namespace in one mod's jar: the jar's contents, which hold the namespace's files in
     * {@code assets/<namespace>/}, and the jar's name, which is what NeoForge titles the mod's pack.
     */
    private record Root(JarContents contents, String source) {}

    /**
     * By namespace, the packs holding it, topmost first, worked out from {@code manager}'s packs while {@code top} was
     * the topmost of them.
     */
    private record Packs(ResourceManager manager, @Nullable PackResources top,
                         Map<String, List<PackResources>> byNamespace) {}

    private static final Set<String> SUFFIXES = ConcurrentHashMap.newKeySet();

    @Nullable
    private static volatile Packs packs;
    private static volatile int generation;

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

    /** Moves whenever the packs change: stamp what was read from the packs with it. */
    public static int generation() {
        currentPacks();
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
        if (!isPlain(path)) return null;
        var location = Identifier.tryBuild(namespace, path);
        if (location != null) {
            for (var pack : packsHolding(namespace)) {
                var resource = resourceOf(pack, location);
                if (resource != null) return resource;
            }
        }
        if (AssetMounts.get(namespace) != null) return null;
        var held = jars().get(namespace);
        if (held == null) return null;
        for (var root : held.roots()) {
            if (holds(root.contents(), namespace, path)) return () -> openFile(root.contents(), folderOf(namespace) + path);
        }
        return null;
    }

    @Nullable
    public static IoSupplier<InputStream> open(Identifier location) {
        return open(location.getNamespace(), location.getPath());
    }

    /**
     * What a person would call where the file at {@code path} in {@code namespace} is read from, the resource pack or
     * the mod whose jar holds it; null when nothing does.
     */
    @Nullable
    public static String sourceOf(String namespace, String path) {
        if (!isPlain(path)) return null;
        var location = Identifier.tryBuild(namespace, path);
        var pack = location == null ? null : packOf(location);
        if (pack != null) return pack.location().title().getString();
        var root = rootHolding(namespace, path);
        return root == null ? null : root.source();
    }

    @Nullable
    private static PackResources packOf(Identifier location) {
        for (var pack : packsHolding(location.getNamespace())) {
            if (resourceOf(pack, location) != null) return pack;
        }
        return null;
    }

    @Nullable
    private static IoSupplier<InputStream> resourceOf(PackResources pack, Identifier location) {
        var resource = pack.getResource(PackType.CLIENT_RESOURCES, location);
        return resource != null ? resource : pack.getResource(PackType.SERVER_DATA, location);
    }

    /** The topmost jar holding a file at {@code path} in {@code namespace}. */
    @Nullable
    private static Root rootHolding(String namespace, String path) {
        if (AssetMounts.get(namespace) != null) return null;
        var held = jars().get(namespace);
        if (held == null) return null;
        for (var root : held.roots()) {
            if (holds(root.contents(), namespace, path)) return root;
        }
        return null;
    }

    /**
     * Vanilla's packs refuse, loudly, a path with an empty, {@code .} or {@code ..} name; so does every layer here.
     * A backslash too: a jar's contents take it for a slash.
     */
    private static boolean isPlain(String path) {
        if (path.isEmpty() || path.indexOf('\\') >= 0) return false;
        for (var name : path.split("/", -1)) {
            if (name.isEmpty() || name.equals(".") || name.equals("..")) return false;
        }
        return true;
    }

    /**
     * Whether {@code contents} hold a file at {@code path} in {@code namespace}, by its exact name; never anything
     * outside the namespace, and never a folder.
     */
    static boolean holds(JarContents contents, String namespace, String path) {
        return isPlain(path) && holdsFile(contents, folderOf(namespace) + path);
    }

    private static boolean holdsFile(JarContents contents, String path) {
        try {
            return contents.containsFile(path);
        } catch (IllegalArgumentException e) {
            // a name no path on this disk can hold, in a mod that is a folder in its dev run
            return false;
        }
    }

    static InputStream openFile(JarContents contents, String path) throws IOException {
        var stream = contents.openFile(path);
        if (stream == null) throw new FileNotFoundException(path);
        return stream;
    }

    private static List<PackResources> packsHolding(String namespace) {
        if (AssetMounts.get(namespace) != null) return List.of();
        return currentPacks().getOrDefault(namespace, List.of());
    }

    /**
     * Which packs hold which namespace, for the packs in place now. A reload hands over its packs apart from LDLib2's
     * listener: on a server after it has run, on a client before. So what is known is checked against the packs, not
     * the listener: the manager (a server's is new on every reload) and its topmost pack (a client's is new on every
     * reload). Known from closed packs would read the old files and reopen their zips.
     */
    private static Map<String, List<PackResources>> currentPacks() {
        var manager = ResourceHelper.getResourceManager();
        // nothing loaded yet: asked again once there is
        if (manager == null) return Map.of();
        var known = packs;
        if (known != null && known.manager() == manager && known.top() == topOf(manager)) return known.byNamespace();
        return workOutPacks(manager);
    }

    @Nullable
    private static PackResources topOf(ResourceManager manager) {
        return manager.listPacks().reduce((lower, higher) -> higher).orElse(null);
    }

    private static synchronized Map<String, List<PackResources>> workOutPacks(ResourceManager manager) {
        var topFirst = ResourceHelper.packsTopFirst(manager);
        var top = topFirst.isEmpty() ? null : topFirst.getFirst();
        var known = packs;
        if (known != null && known.manager() == manager && known.top() == top) return known.byNamespace();
        var byNamespace = new HashMap<String, List<PackResources>>();
        for (var pack : topFirst) {
            if (pack instanceof CustomResourcePack || pack instanceof VanillaPackResources) continue;
            var namespaces = new HashSet<>(pack.getNamespaces(PackType.CLIENT_RESOURCES));
            namespaces.addAll(pack.getNamespaces(PackType.SERVER_DATA));
            for (var namespace : namespaces) {
                byNamespace.computeIfAbsent(namespace, key -> new ArrayList<>()).add(pack);
            }
        }
        var frozen = new HashMap<String, List<PackResources>>();
        byNamespace.forEach((namespace, holding) -> frozen.put(namespace, List.copyOf(holding)));
        packs = new Packs(manager, top, Map.copyOf(frozen));
        generation++;
        return packs.byNamespace();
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
        return listings.computeIfAbsent(namespace, key -> list(held.roots(), namespace)).get(path);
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
            new TreeMap<>(listings.computeIfAbsent(namespace, key -> list(held.roots(), namespace))).forEach((path, folder) -> {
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
            var file = info.getFile();
            try {
                scan(file.getContents()).forEach((namespace, held) -> {
                    roots.computeIfAbsent(namespace, key -> new ArrayList<>())
                            .add(new Root(file.getContents(), file.getFileName()));
                    suffixes.computeIfAbsent(namespace, key -> new HashSet<>()).addAll(held);
                });
            } catch (UncheckedIOException | IllegalArgumentException e) {
                LDLib2.LOGGER.error("Failed to list the assets of {}", file.getFilePath(), e);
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

    private static String folderOf(String namespace) {
        return "assets/" + namespace + "/";
    }

    /**
     * The namespaces {@code contents} hold files in, each with what the names of those files end with, from their
     * first dot. Every mod's every asset passes through here at startup, once.
     */
    static Map<String, Set<String>> scan(JarContents contents) {
        var found = new HashMap<String, Set<String>>();
        contents.visitContent("assets/", (path, resource) -> {
            var slash = path.indexOf('/', "assets/".length());
            if (slash < 0) return;
            var namespace = path.substring("assets/".length(), slash);
            if (!Identifier.isValidNamespace(namespace)) return;
            var suffixes = found.computeIfAbsent(namespace, key -> new HashSet<>());
            var name = path.substring(path.lastIndexOf('/') + 1);
            var dot = name.indexOf('.');
            if (dot >= 0) suffixes.add(name.substring(dot));
        });
        return found;
    }

    private static Map<String, Folder> list(List<Root> roots, String namespace) {
        return listJars(roots.stream().map(Root::contents).toList(), namespace);
    }

    /**
     * Every folder of {@code namespace} across {@code jars}, by its path in the namespace. A jar lists its files, not
     * its folders: a folder is there when a file is in it.
     */
    static Map<String, Folder> listJars(List<JarContents> jars, String namespace) {
        var folders = new HashMap<String, TreeSet<String>>();
        var files = new HashMap<String, TreeSet<String>>();
        folders.put("", new TreeSet<>());
        files.put("", new TreeSet<>());
        var prefix = folderOf(namespace);
        for (var jar : jars) {
            try {
                jar.visitContent(prefix, (entry, resource) -> {
                    var path = entry.substring(prefix.length());
                    if (!isFilePath(path)) return;
                    var slash = path.lastIndexOf('/');
                    var parent = slash < 0 ? "" : path.substring(0, slash);
                    files.computeIfAbsent(parent, key -> new TreeSet<>()).add(path.substring(slash + 1));
                    // the folders it is in, each named in the one above; one already named is named all the way up
                    for (var folder = parent; !folder.isEmpty(); ) {
                        var up = folder.lastIndexOf('/');
                        var above = up < 0 ? "" : folder.substring(0, up);
                        folders.computeIfAbsent(folder, key -> new TreeSet<>());
                        if (!folders.computeIfAbsent(above, key -> new TreeSet<>()).add(folder.substring(up + 1))) break;
                        folder = above;
                    }
                });
            } catch (UncheckedIOException | IllegalArgumentException e) {
                LDLib2.LOGGER.error("Failed to list {} in {}", prefix, jar.getPrimaryPath(), e);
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
