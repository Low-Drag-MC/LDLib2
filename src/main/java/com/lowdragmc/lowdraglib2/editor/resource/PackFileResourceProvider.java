package com.lowdragmc.lowdraglib2.editor.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.utils.ResourceHelper;
import lombok.Getter;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;

import org.jetbrains.annotations.Nullable;
import java.io.DataInputStream;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class PackFileResourceProvider<T>  {
    @Getter
    public final ResourceInstance<T> resourceInstance;
    @Getter
    public final Map<IResourcePath, T> contents = new LinkedHashMap<>();
    /** What was read and then {@linkplain #release released}; guarded by {@link #contents}. */
    private final Map<IResourcePath, WeakReference<T>> released = new HashMap<>();
    private int clears;

    public PackFileResourceProvider(ResourceInstance<T> resourceInstance) {
        this.resourceInstance = resourceInstance;
        PackResourceManager.INSTANCE.registerProvider(this);
    }

    @Nullable
    private T getResourceByLocation(ResourceLocation location) {
        for (PackResources pack : ResourceHelper.packsTopFirst(ResourceHelper.getResourceManager())) {
            var resource = pack.getResource(PackType.CLIENT_RESOURCES, location);
            if (resource == null) {
                resource = pack.getResource(PackType.SERVER_DATA, location);
            }
            if (resource != null) {
                try {
                    try (var stream = resource.get()) {
                        try (var inputStream = new DataInputStream(stream)) {
                            var tag = NbtIo.read(inputStream);
                            return deserializeNBT(tag, Platform.getFrozenRegistry());
                        }
                    }
                } catch (Exception e) {
                    LDLib2.LOGGER.warn("Failed to read resource {} from {}: ", location, resource, e);
                }
            }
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

    public boolean supportResourcePath(IResourcePath path) {
        return path instanceof FilePath filePath &&
                filePath.location != null &&
                filePath.file.getName().endsWith(resourceInstance.resource.getFileExtension());
    }

    public T getResource(IResourcePath path) {
        if (supportResourcePath(path)) {
            int cleared;
            synchronized (contents) {
                if (contents.containsKey(path)) {
                    return contents.get(path);
                }
                var let = released.get(path);
                var held = let == null ? null : let.get();
                if (held != null) {
                    return held;
                }
                released.remove(path);
                cleared = clears;
            }
            // read outside the lock, so one slow read holds up nobody else
            var read = getResourceByLocation(((FilePath)path).location);
            synchronized (contents) {
                if (contents.containsKey(path)) {
                    return contents.get(path);
                }
                // a reload between the two may have changed the packs: what was read is not kept
                if (clears == cleared) {
                    contents.put(path, read);
                }
                return read;
            }
        }
        return null;
    }

    void clear() {
        synchronized (contents) {
            clears++;
            contents.clear();
            released.clear();
        }
    }

    /** @see IResourceProvider#release */
    public void release(IResourcePath path) {
        synchronized (contents) {
            var value = contents.remove(path);
            if (value != null) {
                released.put(path, new WeakReference<>(value));
            }
        }
    }

    /** @see IResourceProvider#keep */
    public void keep(IResourcePath path) {
        synchronized (contents) {
            var let = released.remove(path);
            var value = let == null ? null : let.get();
            if (value != null) {
                contents.putIfAbsent(path, value);
            }
        }
    }

    /** @see IResourceProvider#isReleased */
    public boolean isReleased(IResourcePath path) {
        synchronized (contents) {
            var let = released.get(path);
            return let != null && let.get() != null;
        }
    }
}
