package com.lowdragmc.lowdraglib2.client.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.Optional;

/**
 * A scene's water mask, sized to the scene: the depth of whatever keeps water out (a boat's hull), which translucent
 * terrain is tested against, as {@code LevelRenderer.executeWaterMask} draws the level's. Render thread only.
 */
final class SceneWaterMask implements AutoCloseable {
    private static final Vector4fc CLEAR = new Vector4f(-1.0F);

    private final int width;
    private final int height;
    private final GpuTexture texture;
    private final GpuTextureView view;

    private SceneWaterMask(int width, int height) {
        this.width = width;
        this.height = height;
        var device = RenderSystem.getDevice();
        texture = device.createTexture(() -> "Scene water mask",
                GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.R32_FLOAT, width, height, 1, 1);
        view = device.createTextureView(texture);
    }

    /** {@code current} when it is {@code width} x {@code height}, otherwise a new mask of that size (closing it). */
    static SceneWaterMask ensure(@Nullable SceneWaterMask current, int width, int height) {
        if (current != null && current.width == width && current.height == height) {
            return current;
        }
        var mask = new SceneWaterMask(width, height);
        if (current != null) {
            current.close();
        }
        return mask;
    }

    /** Draws the frame's water mask phase into the mask, cleared first. No pass may be open. */
    void draw(FeatureRenderDispatcher.PreparedFrame frame) {
        try (var pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "LDLib2 scene water mask", RenderPassLayouts.WATER_MASK, view, Optional.of(CLEAR))) {
            RenderSystem.bindDefaultUniforms(pass);
            frame.executeWaterMask(pass);
        }
    }

    void bind(RenderPass pass) {
        pass.setUniform("WaterMaskSampler", view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    @Override
    public void close() {
        view.close();
        texture.close();
    }
}
