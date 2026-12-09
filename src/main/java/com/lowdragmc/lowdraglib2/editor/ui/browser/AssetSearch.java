package com.lowdragmc.lowdraglib2.editor.ui.browser;

import com.lowdragmc.lowdraglib2.utils.FileUtility;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Function;

/**
 * A name search over everything under some folders, walked on a virtual thread. Matches are queued as they
 * are found for the browser to take off per tick; a new query is a new instance and the old one is
 * {@link #cancel() cancelled}.
 * <p>
 * Only the name is matched, the way the grid shows it (a resource file without its extension); the
 * browser's other filters are applied as the matches are taken off. Needs nothing of the game running when
 * it lists the disk, so it can be unit tested.
 */
public final class AssetSearch {
    /**
     * Carries the attributes the walk already read, so the browser never stats the file again. {@code packed}: only in
     * the packs ({@link FileUtility.DirEntry#packed()}).
     */
    public record Hit(File file, boolean directory, long size, long lastModified, boolean packed) {}

    @Nullable
    private final Thread thread;
    private final ConcurrentLinkedQueue<Hit> hits = new ConcurrentLinkedQueue<>();
    private final List<File> roots;
    /** Lower-cased. */
    private final String query;
    private final List<String> resourceExtensions;
    private final int limit;

    private volatile boolean cancelled;
    private volatile boolean finished;
    private volatile boolean truncated;
    private volatile int found;

    private final Function<File, List<FileUtility.DirEntry>> lister;

    private AssetSearch(List<File> roots, String query, List<String> resourceExtensions, int limit,
                        Function<File, List<FileUtility.DirEntry>> lister, boolean async) {
        this.roots = List.copyOf(roots);
        this.query = query.toLowerCase(Locale.ROOT);
        this.resourceExtensions = List.copyOf(resourceExtensions);
        this.limit = limit;
        this.lister = lister;
        this.thread = async ? Thread.ofVirtual().name("ldlib2-asset-search").start(this::run) : null;
    }

    /**
     * @param roots              walked one after another; a root itself is never a match.
     * @param resourceExtensions snapshotted by the caller, the resource view is not thread safe.
     * @param limit              the walk stops at this many matches.
     * @param lister             what a folder holds: {@link FileUtility#listDirectory}, or
     *                           {@link com.lowdragmc.lowdraglib2.utils.AssetFiles#list} to take in what the packs hold.
     */
    public static AssetSearch start(List<File> roots, String query, List<String> resourceExtensions, int limit,
                                    Function<File, List<FileUtility.DirEntry>> lister) {
        return new AssetSearch(roots, query, resourceExtensions, limit, lister, true);
    }

    /** {@link #start}, listing what is on disk. */
    public static AssetSearch start(List<File> roots, String query, List<String> resourceExtensions, int limit) {
        return start(roots, query, resourceExtensions, limit, FileUtility::listDirectory);
    }

    /** Runs on the calling thread and returns finished, for tests. */
    public static AssetSearch runNow(List<File> roots, String query, List<String> resourceExtensions, int limit) {
        var search = new AssetSearch(roots, query, resourceExtensions, limit, FileUtility::listDirectory, false);
        search.run();
        return search;
    }

    public String getQuery() {
        return query;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    /** Done walking: the whole tree seen, the limit hit, or cancelled. */
    public boolean isFinished() {
        return finished;
    }

    /** Stopped at the limit, so there may be more matches. */
    public boolean isTruncated() {
        return truncated;
    }

    public int getFound() {
        return found;
    }

    @Nullable
    public Hit poll() {
        return hits.poll();
    }

    private void run() {
        try {
            for (var root : roots) {
                if (cancelled || truncated) break;
                var seen = new HashSet<Path>();
                enter(root, seen);
                walk(root, seen);
            }
        } catch (RuntimeException ignored) {
        } finally {
            finished = true;
        }
    }

    /** Depth first, a folder offered before what is in it. @return false once the walk is to stop. */
    private boolean walk(File directory, Set<Path> seen) {
        for (var entry : lister.apply(directory)) {
            if (cancelled) return false;
            if (!offer(entry)) return false;
            if (entry.directory() && enter(entry.file(), seen) && !walk(entry.file(), seen)) return false;
        }
        return true;
    }

    /**
     * Whether a folder is yet to be walked: links are followed, so one leading back up the tree would never end. A
     * folder only the packs hold is not on disk and cannot lead anywhere but down.
     */
    private static boolean enter(File directory, Set<Path> seen) {
        try {
            return seen.add(directory.toPath().toRealPath());
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }

    /** @return false once the limit is reached. */
    private boolean offer(FileUtility.DirEntry entry) {
        var file = entry.file();
        if (!matches(file.getName(), entry.directory(), query, resourceExtensions)) return true;
        hits.add(new Hit(file, entry.directory(), entry.size(), entry.lastModified(), entry.packed()));
        found++;
        if (found >= limit) {
            truncated = true;
            return false;
        }
        return true;
    }

    /** @param lowerQuery already lower-cased; an empty one matches everything. */
    public static boolean matches(String fileName, boolean directory, String lowerQuery, List<String> resourceExtensions) {
        if (lowerQuery.isEmpty()) return true;
        var shown = directory ? fileName : displayName(fileName, resourceExtensions);
        return shown.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    /**
     * The name without the longest resource extension it ends with, the rule
     * {@link ResourceBehaviorCache#resourceOf} resolves a file's type by.
     */
    public static String displayName(String fileName, List<String> resourceExtensions) {
        var best = 0;
        for (var extension : resourceExtensions) {
            if (fileName.length() > extension.length() && fileName.endsWith(extension) && extension.length() > best) {
                best = extension.length();
            }
        }
        return fileName.substring(0, fileName.length() - best);
    }
}
