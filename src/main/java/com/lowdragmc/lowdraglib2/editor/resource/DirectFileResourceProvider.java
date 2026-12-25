package com.lowdragmc.lowdraglib2.editor.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import lombok.Getter;
import net.minecraft.FileUtil;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import com.lowdragmc.lowdraglib2.utils.AssetFiles;
import com.lowdragmc.lowdraglib2.utils.AssetMounts;
import com.lowdragmc.lowdraglib2.utils.FileUtility;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;
import java.io.File;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The last-resort file tier of {@link ResourceInstance#getResource(IResourcePath)}: reads a resource
 * file straight off the disk when NO registered {@link FileResourceProvider} owns it.
 * <p>
 * {@link FileResourceProvider#supportResourcePath} only matches files whose DIRECT parent is the
 * provider's directory, so any resource stored in a folder the user created themselves (e.g. through
 * the asset browser) would otherwise be unreachable. This provider closes that gap.
 * <p>
 * Like {@link PackFileResourceProvider}, it is deliberately NOT an {@link IResourceProvider}: it never
 * appears in the resource panel's provider list, never contributes to
 * {@link ResourceInstance#listAllResources()} and is never serialized into the resource meta file.
 */
public final class DirectFileResourceProvider<T> {
    /**
     * @param value        the loaded resource, or null when the file is missing/unreadable (negative caching).
     * @param lastModified the file mtime the value was read at, 0 when the file did not exist.
     * @param checkedAt    when the filesystem was last consulted, to throttle {@code stat} calls.
     */
    private record Entry<T>(@Nullable T value, long lastModified, long checkedAt) {}

    /** A value read at {@code lastModified} and then {@linkplain #release released}. */
    private record Released<T>(WeakReference<T> value, long lastModified, long checkedAt) {}

    /** How long a cache entry is trusted before the file mtime is checked again. */
    private static final long REVALIDATE_MS = 500L;

    @Getter
    public final ResourceInstance<T> resourceInstance;
    private final Map<IResourcePath, Entry<T>> cache = new ConcurrentHashMap<>();
    private final Map<IResourcePath, Released<T>> released = new ConcurrentHashMap<>();
    private final AtomicInteger clears = new AtomicInteger();

    public DirectFileResourceProvider(ResourceInstance<T> resourceInstance) {
        this.resourceInstance = resourceInstance;
    }

    /**
     * Only canonical game-relative paths, see {@link FilePath#toGameRelative(String)}, and resource locations,
     * see {@link FilePath#FilePath(ResourceLocation)}, are handled. That is exactly "inside the game directory",
     * or a mounted namespace's folder: it excludes absolute paths outside of them (which belong to an explicitly
     * registered custom provider). Resource paths are decoded from project data that may come from another
     * machine, so this keeps the existing trust boundary.
     */
    public boolean supportResourcePath(IResourcePath path) {
        return path instanceof FilePath filePath &&
                (filePath.path.startsWith("./") || filePath.path.startsWith("assets/")) &&
                filePath.file.getName().endsWith(resourceInstance.resource.getFileExtension());
    }

    /**
     * The file {@code path} is read from and written to. A resource location, spelled {@code assets/<namespace>/...}
     * or {@code ./assets/<namespace>/...} once parsed back, names the one in its namespace's own folder.
     */
    private static File fileOf(FilePath path) {
        var location = path.location;
        if (location == null || path.file.exists()
                || !path.path.startsWith("assets/") && !path.path.startsWith("./assets/")) return path.file;
        // a location may hold . and .., which would lead out of its namespace
        if (FileUtil.decomposePath(location.getNamespace() + "/" + location.getPath()).isError()) return path.file;
        return new File(AssetMounts.directoryOf(location.getNamespace()), location.getPath());
    }

    @Nullable
    public T getResource(IResourcePath path) {
        if (!supportResourcePath(path)) return null;
        var now = System.currentTimeMillis();
        var cleared = clears.get();
        var entry = cache.get(path);
        if (entry != null && now - entry.checkedAt() < REVALIDATE_MS) {
            return entry.value();
        }
        var let = entry == null ? released.get(path) : null;
        var held = let == null ? null : let.value().get();
        if (held != null && now - let.checkedAt() < REVALIDATE_MS) {
            return held;
        }
        var file = fileOf((FilePath) path);
        // 0 when the file does not exist, so creation and deletion both show up as an mtime change.
        var lastModified = file.lastModified();
        if (entry != null && entry.lastModified() == lastModified) {
            cache.put(path, new Entry<>(entry.value(), lastModified, now));
            return entry.value();
        }
        if (held != null && let.lastModified() == lastModified) {
            released.replace(path, let, new Released<>(let.value(), lastModified, now));
            return held;
        }
        if (let != null) {
            released.remove(path, let);
        }
        var value = lastModified == 0 ? null : readResourceFromFile(file);
        var read = new Entry<>(value, lastModified, now);
        // another thread that read the same version first keeps its value, so both are handed the same one
        var kept = cache.compute(path, (key, was) -> was != null && was.lastModified() == lastModified ? was : read);
        // cleared while it was being read: what was read may be what was just dropped
        if (kept == read && clears.get() != cleared) {
            cache.remove(path, read);
        }
        return kept.value();
    }

    public void clearCache() {
        clears.incrementAndGet();
        cache.clear();
    }

    /** @see IResourceProvider#release */
    public void release(IResourcePath path) {
        // published before it leaves the cache, so a read in between finds it rather than reading the file again
        var entry = cache.get(path);
        if (entry != null && entry.value() != null) {
            released.put(
                    path, new Released<>(new WeakReference<>(entry.value()), entry.lastModified(), entry.checkedAt()));
        }
        cache.remove(path);
    }

    /** @see IResourceProvider#keep */
    public void keep(IResourcePath path) {
        var let = released.get(path);
        var value = let == null ? null : let.value().get();
        if (value != null) {
            cache.putIfAbsent(path, new Entry<>(value, let.lastModified(), 0L));
        }
        released.remove(path);
    }

    /** @see IResourceProvider#isReleased */
    public boolean isReleased(IResourcePath path) {
        var let = released.get(path);
        return let != null && let.value().get() != null;
    }

    /**
     * Writes {@code value} to its file, in the form {@link FileResourceProvider} writes, and remembers it as the value
     * read at the file's new stamp, so the next lookup does not read back what was just written.
     *
     * @return whether it was written.
     */
    public boolean writeResource(IResourcePath path, T value) {
        if (value == null || !supportResourcePath(path)) return false;
        var file = fileOf((FilePath) path);
        // only in the packs: a file of the same path lies over it once copied there on purpose, not by a save
        if (AssetFiles.isReadOnly(file)) return false;
        var tag = resourceInstance.resource.serializeResource(value, Platform.getFrozenRegistry());
        if (tag == null) return false;
        var nbt = new CompoundTag();
        nbt.put("data", tag);
        nbt.putString("type", resourceInstance.resource.getName());
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            NbtIo.write(nbt, file.toPath());
        } catch (Exception e) {
            LDLib2.LOGGER.error("Failed to write resource file {} as {}: ", file, resourceInstance.resource.getName(), e);
            return false;
        }
        released.remove(path);
        cache.put(path, new Entry<>(value, file.lastModified(), System.currentTimeMillis()));
        return true;
    }

    @Nullable
    private T readResourceFromFile(File file) {
        if (!file.isFile()) return null;
        try {
            var fileData = FileUtility.readNbt(file.toPath());
            if (fileData != null) {
                var data = deserializeNBT(fileData, Platform.getFrozenRegistry());
                if (data != null) return data;
            }
            // reads are gated on the file mtime, so this logs once per actual change, not once per frame.
            LDLib2.LOGGER.error("Failed to load resource file {} as {}", file, resourceInstance.resource.getName());
        } catch (Exception e) {
            LDLib2.LOGGER.error("Failed to load resource file {} as {}: ", file, resourceInstance.resource.getName(), e);
        }
        return null;
    }

    @Nullable
    private T deserializeNBT(CompoundTag nbt, HolderLookup.Provider provider) {
        if (nbt.getString("type").equals(resourceInstance.resource.getName())) {
            return resourceInstance.resource.deserializeResource(nbt.get("data"), provider);
        }
        return null;
    }
}
