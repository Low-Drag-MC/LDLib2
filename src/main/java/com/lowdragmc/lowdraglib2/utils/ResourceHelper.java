package com.lowdragmc.lowdraglib2.utils;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ResourceManager;

import javax.annotation.Nonnull;
import java.net.URL;
import java.util.List;

/**
 * @author KilaBash
 * @date 2023/2/20
 * @implNote ResourceHelper
 */
@UtilityClass
public final class ResourceHelper {
    public static boolean isResourceExistRaw(ResourceLocation rs) {
        URL url = ResourceHelper.class.getResource(String.format("/assets/%s/%s", rs.getNamespace(), rs.getPath()));
        return url != null;
    }

    public static boolean isResourceExist(ResourceLocation rs) {
        return getResourceManager().getResource(rs).isPresent();
    }

    public static boolean isTextureExist(@Nonnull ResourceLocation location) {
        var textureLocation = ResourceLocation.fromNamespaceAndPath(location.getNamespace(), "textures/%s.png".formatted(location.getPath()));
        return isResourceExist(textureLocation) || isResourceExistRaw(textureLocation);
    }

    public static boolean isModelExist(@Nonnull ResourceLocation location) {
        var modelLocation = ResourceLocation.fromNamespaceAndPath(location.getNamespace(), "models/%s.json".formatted(location.getPath()));
        return isResourceExist(modelLocation) || isResourceExistRaw(modelLocation);
    }

    public static ResourceManager getResourceManager() {
        if (LDLib2.isClient()) {
            return Minecraft.getInstance().getResourceManager();
        } else {
            var server = Platform.getMinecraftServer();
            if (server == null) return Platform.RESOURCE_MANAGER;
            return server.getResourceManager();
        }
    }

    /**
     * {@code manager}'s packs, topmost first: the order its own lookup tries them in, so a pack placed over another
     * overrides it. ({@link ResourceManager#listPacks} runs the other way, lowest first.)
     */
    public static List<PackResources> packsTopFirst(ResourceManager manager) {
        return manager.listPacks().toList().reversed();
    }
}
