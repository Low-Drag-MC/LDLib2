package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.neoforged.fml.ModList;

import java.nio.file.Files;

/**
 * Batched UI drawing must match immediate drawing while an Iris shader pack is on, in screens and on the HUD. With a
 * pack on, Iris points {@code VertexFormat#setupBufferState} at wider layouts of its own for the text, block and
 * entity formats everywhere except inside a buffer source flush, and replay happens outside one.
 *
 * <p>Needs Iris and the shader pack selected in its config, and is skipped without them, which includes the parallel
 * shards: their game directories hold no packs. Turns shaders on for the run and puts the setting back afterwards.
 */
@LDLRegisterClient(name = "ui_batching_shader_pack", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingShaderPackScenario implements UIScenario {
    private static final String WAS_ENABLED = "shader_pack_was_enabled";
    private static final String HID_GUI = "hid_gui";

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("rendering", "visual")
                .defaultSettleMs(0)
                .defaultTimeoutMs(60_000)
                .skipUnless(ModList.get().isLoaded("iris") && ShaderPacks.selectedPackPresent(),
                        "needs Iris, with the shader pack selected in its config present under shaderpacks/");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("turn the shader pack on", ctx -> {
                    ctx.put(WAS_ENABLED, ShaderPacks.enabled());
                    ShaderPacks.setEnabled(true);
                })
                .waitUntil("the pack is in use", ctx -> ShaderPacks.inUse())
                // the next replay makes them again, so their vertex layouts are set up with the pack on
                .step("drop the replay buffers", ctx -> UIDrawBatcher.releaseBuffers());
        UIBatchingEquivalenceScenario.scene(s, "shader_pack_widgets", UIRenderBenchScenario::widgetScene, ctx -> {});
        UIBatchingEquivalenceScenario.scene(s, "shader_pack_code", UIRenderBenchScenario::codeScene, ctx -> {});
        s.group("shader_pack_hud", g -> {
            g.step("show the widgets on the HUD", ctx -> {
                        ctx.require("no screen covers the HUD", ctx.screen() == null);
                        ctx.put(HID_GUI, ctx.mc().options.hideGui);
                        ctx.mc().options.hideGui = false;
                        var ui = UIRenderBenchScenario.widgetScene(ctx);
                        UIBatchingEquivalenceScenario.opaqueBackdrop(ui);
                        TestHudLayer.show(ui);
                    })
                    .frames(30);
            UIBatchingEquivalenceScenario.compare(g, "shader_pack_hud");
        });
        s.teardown("take the HUD down", ctx -> {
            TestHudLayer.hide();
            if (ctx.state().get(HID_GUI) instanceof Boolean hid) ctx.mc().options.hideGui = hid;
        });
        s.teardown("put the shader pack setting back", ctx -> {
            if (ctx.state().get(WAS_ENABLED) instanceof Boolean was && was != ShaderPacks.enabled()) {
                ShaderPacks.setEnabled(was);
            }
        });
    }

    /** Every reference to Iris, so that this scenario's own class loads without it. */
    private static final class ShaderPacks {
        static boolean selectedPackPresent() {
            var name = Iris.getIrisConfig().getShaderPackName();
            return name.isPresent() && Files.exists(Iris.getShaderpacksDirectory().resolve(name.get()));
        }

        static boolean enabled() {
            return IrisApi.getInstance().getConfig().areShadersEnabled();
        }

        static void setEnabled(boolean enabled) {
            IrisApi.getInstance().getConfig().setShadersEnabledAndApply(enabled);
        }

        static boolean inUse() {
            return IrisApi.getInstance().isShaderPackInUse();
        }
    }
}
