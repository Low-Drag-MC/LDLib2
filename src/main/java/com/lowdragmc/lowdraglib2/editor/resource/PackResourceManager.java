package com.lowdragmc.lowdraglib2.editor.resource;

import com.lowdragmc.lowdraglib2.utils.PackAssets;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class PackResourceManager implements ResourceManagerReloadListener {
    public static PackResourceManager INSTANCE = new PackResourceManager();
    private final List<PackFileResourceProvider<?>> providers = Collections.synchronizedList(new ArrayList<>());

    private PackResourceManager() {
    }

    public void registerProvider(PackFileResourceProvider<?> provider) {
        providers.add(provider);
    }

    public void unregisterProvider(PackFileResourceProvider<?> provider) {
        providers.remove(provider);
    }

    @Override
    @ParametersAreNonnullByDefault
    public void onResourceManagerReload(ResourceManager resourceManager) {
        PackAssets.clear();
        for (var provider : providers) {
            provider.clear();
            provider.resourceInstance.clearCache();
        }
    }
}
