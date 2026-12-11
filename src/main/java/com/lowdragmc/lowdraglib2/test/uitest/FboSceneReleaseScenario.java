package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.RenderTargetScope;
import com.lowdragmc.lowdraglib2.client.scene.FBOWorldSceneRenderer;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;

/**
 * Releasing an {@link FBOWorldSceneRenderer} mid-frame leaves the framebuffer that was being drawn into bound. Vanilla's
 * {@code RenderTarget.destroyBuffers()} binds framebuffer 0, and a thumbnail released while a resource panel scrolled
 * sent the rest of the UI's frame to the window: the panels drawn after it went missing.
 */
@LDLRegisterClient(name = "fbo_scene_release", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class FboSceneReleaseScenario implements UIScenario {

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("render").requiresWorld(true);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.check("a scene released while another target is drawn into leaves that target bound", ctx -> {
                    try (var ignored = RenderTargetScope.capture()) {
                        var drawingInto = new TextureTarget(16, 16, true, Minecraft.ON_OSX);
                        var scene = new FBOWorldSceneRenderer(ctx.mc().level,
                                new TextureTarget(16, 16, true, Minecraft.ON_OSX));
                        drawingInto.bindWrite(false);
                        scene.releaseFBO();
                        var kept = RenderTargetScope.currentFramebuffer() == drawingInto.frameBufferId;
                        drawingInto.destroyBuffers();
                        return kept;
                    }
                })
                .check("one released while its own target is bound does not bind the deleted one again", ctx -> {
                    try (var ignored = RenderTargetScope.capture()) {
                        var own = new TextureTarget(16, 16, true, Minecraft.ON_OSX);
                        var scene = new FBOWorldSceneRenderer(ctx.mc().level, own);
                        own.bindWrite(false);
                        var id = own.frameBufferId;
                        scene.releaseFBO();
                        return RenderTargetScope.currentFramebuffer() != id;
                    }
                });
    }
}
