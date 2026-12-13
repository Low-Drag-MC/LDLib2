package com.lowdragmc.lowdraglib2.client.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.jetbrains.annotations.Nullable;

/**
 * A scene's targets for improved (order-independent) transparency, sized to the scene, and the one
 * {@link RenderPassLayouts#OIT} pass {@code LevelRenderer.executeOit} draws the three phases and their composite in.
 * The targets only live inside that pass: it clears them as it opens and drops them as it closes.
 * Render thread only.
 */
public final class SceneOitTargets implements AutoCloseable {
    /** Attachments the pass reads back as input attachments, which takes both. */
    private static final int USAGE = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING;

    private final int width;
    private final int height;
    private final GpuTexture depthBounds;
    private final GpuTexture depthBoundsCulled;
    private final GpuTexture accumulate;
    private final GpuTexture[] transmittance = new GpuTexture[LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT];
    private final GpuTextureView depthBoundsView;
    private final GpuTextureView depthBoundsCulledView;
    private final GpuTextureView accumulateView;
    private final GpuTextureView[] transmittanceViews = new GpuTextureView[LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT];

    private SceneOitTargets(int width, int height) {
        this.width = width;
        this.height = height;
        var device = RenderSystem.getDevice();
        depthBounds = device.createTexture(() -> "Scene OIT depth bounds", USAGE, GpuFormat.RGBA32_FLOAT, width, height, 1, 1);
        depthBoundsCulled = device.createTexture(() -> "Scene OIT depth bounds culled", USAGE, GpuFormat.RGBA32_FLOAT,
                width, height, 1, 1);
        accumulate = device.createTexture(() -> "Scene OIT accumulate", USAGE, GpuFormat.RGBA16_FLOAT, width, height, 1, 1);
        for (int i = 0; i < transmittance.length; i++) {
            transmittance[i] = device.createTexture(() -> "Scene OIT transmittance", USAGE, GpuFormat.RGBA16_FLOAT,
                    width, height, 1, 1);
            transmittanceViews[i] = device.createTextureView(transmittance[i]);
        }
        depthBoundsView = device.createTextureView(depthBounds);
        depthBoundsCulledView = device.createTextureView(depthBoundsCulled);
        accumulateView = device.createTextureView(accumulate);
    }

    /** {@code current} when it is {@code width} x {@code height}, otherwise new targets of that size (closing it). */
    public static SceneOitTargets ensure(@Nullable SceneOitTargets current, int width, int height) {
        if (current != null && current.width == width && current.height == height) {
            return current;
        }
        var targets = new SceneOitTargets(width, height);
        if (current != null) {
            current.close();
        }
        return targets;
    }

    /**
     * Opens the pass the phases draw in over the scene's {@code color} and {@code depth}, its uniforms bound, in the
     * depth-bounds phase. The phases then go through {@link #endStage} in their order, and {@link #composite} last.
     */
    public RenderPass openPass(GpuTextureView color, GpuTextureView depth) {
        var builder = RenderPassDescriptor.builder(() -> "LDLib2 scene OIT", RenderPassLayouts.OIT);
        builder.withAttachment(color);
        builder.withAttachment(depth);
        builder.withAttachmentDontStore(depthBoundsView, LevelRenderer.DEPTH_BOUNDS_CLEAR_COLOR);
        builder.withAttachmentDontLoadDontStore(depthBoundsCulledView);
        for (GpuTextureView view : transmittanceViews) {
            builder.withAttachmentDontStore(view, LevelRenderer.ZERO_CLEAR_COLOR);
        }
        builder.withAttachmentDontStore(accumulateView, LevelRenderer.ZERO_CLEAR_COLOR);
        var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(builder.build());
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DepthBoundsSampler", depthBoundsView);
        bindBins(pass);
        return pass;
    }

    /**
     * Ends {@code stage}, moving {@code pass} to the next phase. After the depth bounds, the bounds the opaque scene
     * hides are culled first, and the later phases read what is left.
     */
    public void endStage(RenderPass pass, OitStage stage) {
        if (stage == OitStage.DEPTH_BOUNDS) {
            pass.nextSubpass();
            pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.BLIT_DEPTH_BOUNDS, pass.activeSubpass()));
            pass.draw(3, 1, 0, 0);
            pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_DEPTH_BOUNDS_CULL, pass.activeSubpass()));
            pass.draw(3, 1, 0, 0);
            pass.setUniform("DepthBoundsSampler", depthBoundsCulledView);
        }
        pass.nextSubpass();
    }

    /** Resolves the phases onto the scene, in the last subpass of {@code pass}, once every stage has ended. */
    public void composite(RenderPass pass) {
        pass.setUniform("AccumulateSampler", accumulateView);
        bindBins(pass);
        pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_COMPOSITE, pass.activeSubpass()));
        pass.draw(3, 1, 0, 0);
    }

    private void bindBins(RenderPass pass) {
        for (int i = 0; i < transmittanceViews.length; i++) {
            pass.setUniform("Bins" + i, transmittanceViews[i]);
        }
    }

    @Override
    public void close() {
        depthBoundsView.close();
        depthBoundsCulledView.close();
        accumulateView.close();
        for (GpuTextureView view : transmittanceViews) {
            view.close();
        }
        depthBounds.close();
        depthBoundsCulled.close();
        accumulate.close();
        for (GpuTexture texture : transmittance) {
            texture.close();
        }
    }
}
