package com.lowdragmc.lowdraglib2.uitest.live;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * The files of the mods that run from folders, compared by content with what they were when the client last took
 * them over. A build touches files it does not change, so a timestamp only says where to look.
 */
final class ModFiles {

    /** @param before the content taken over last, {@code null} for a file that is new and for anything but a class */
    record Change(String path, byte[] before, byte[] now) {
        boolean isNew() {
            return before == null;
        }
    }

    record Changes(List<Change> classes, List<String> resources) {
        boolean isEmpty() {
            return classes.isEmpty() && resources.isEmpty();
        }
    }

    private static final class Known {
        long modified;
        long size;
        long crc;
        /** Kept for classes only: what changed in one decides whether a running client can take it over. */
        byte[] content;
    }

    private final List<Path> roots;
    private final Map<Path, Known> known = new HashMap<>();
    /** What the last {@link #scan} read, moved to {@link #known} once it is taken over. */
    private final Map<Path, Known> pending = new HashMap<>();
    private final Map<String, Path> pendingPaths = new HashMap<>();

    ModFiles(Collection<Path> roots) throws IOException {
        this.roots = roots.stream().map(path -> path.toAbsolutePath().normalize()).distinct().filter(Files::isDirectory).toList();
        scan();
        pending.keySet().forEach(file -> known.put(file, pending.get(file)));
        pending.clear();
        pendingPaths.clear();
    }

    List<Path> roots() {
        return roots;
    }

    /** Everything that differs from what was taken over last. Changes nothing until {@link #accept}. */
    Changes scan() throws IOException {
        pending.clear();
        pendingPaths.clear();
        var classes = new ArrayList<Change>();
        var resources = new ArrayList<String>();
        for (var root : roots) {
            var seen = new HashSet<Path>();
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    seen.add(file);
                    var before = known.get(file);
                    long modified = attributes.lastModifiedTime().toMillis();
                    if (before != null && before.modified == modified && before.size == attributes.size()) return FileVisitResult.CONTINUE;
                    var content = Files.readAllBytes(file);
                    var path = root.relativize(file).toString().replace('\\', '/');
                    boolean isClass = path.endsWith(".class");
                    var now = new Known();
                    now.modified = modified;
                    now.size = content.length;
                    now.crc = crc(content);
                    now.content = isClass ? content : null;
                    if (before != null && before.crc == now.crc && before.size == now.size
                            && (!isClass || Arrays.equals(before.content, content))) {
                        before.modified = modified;
                        return FileVisitResult.CONTINUE;
                    }
                    pending.put(file, now);
                    pendingPaths.put(path, file);
                    if (isClass) {
                        classes.add(new Change(path, before == null ? null : before.content, content));
                    } else {
                        resources.add(path);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
            for (var file : List.copyOf(known.keySet())) {
                if (!file.startsWith(root) || seen.contains(file)) continue;
                // A class that is gone still runs where it is loaded, and nothing asks for it once its users are new.
                // It stays known: in the middle of a build a class is gone for a moment and comes back different.
                if (known.get(file).content != null) continue;
                var path = root.relativize(file).toString().replace('\\', '/');
                resources.add(path);
                pendingPaths.put(path, file);
            }
        }
        return new Changes(classes, resources);
    }

    /** The client now runs with what the last {@link #scan} found at {@code path}. */
    void accept(String path) {
        var file = pendingPaths.get(path);
        if (file == null) return;
        var now = pending.get(file);
        if (now == null) {
            known.remove(file);
        } else {
            known.put(file, now);
        }
    }

    private static long crc(byte[] content) {
        var crc = new CRC32();
        crc.update(content);
        return crc.getValue();
    }
}
