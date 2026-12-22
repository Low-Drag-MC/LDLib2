package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIBatching;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The order a {@link GuiRenderState} hands its elements out in, however they were put there. */
@LDLRegisterClient(name = "ui_batching_layers", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingLayersScenario implements UIScenario {
    private static final RenderPipeline A = RenderPipelines.GUI_TEXTURED, B = RenderPipelines.GUI_OPAQUE_TEXTURED_BACKGROUND;

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("rendering").defaultSettleMs(0);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("batching on", ctx -> UIBatching.setOverride(UIBatching.Mode.ON));

        s.step("one layer holds what does not overlap", ctx -> {
            var state = new GuiRenderState();
            var a1 = add(state, A, 0);
            var b1 = add(state, B, 20);
            var a2 = add(state, A, 40);
            var b2 = add(state, B, 60);
            expect(ctx, state, b1, b2, a1, a2);
        });

        s.step("what overlaps goes above", ctx -> {
            var state = new GuiRenderState();
            var a = add(state, A, 0);
            var b = add(state, B, 5);
            expect(ctx, state, a, b);
        });

        s.step("a blit put on the current layer is covered by what comes later", ctx -> {
            var state = new GuiRenderState();
            var first = add(state, A, 0);
            var blit = blit(A, 40);
            state.addBlitToCurrentLayer(blit);
            var over = add(state, B, 45);
            expect(ctx, state, first, blit, over);
        });

        s.step("a blit put on a stratum or a layer nothing else is on yet is covered too", ctx -> {
            var state = new GuiRenderState();
            var first = add(state, A, 0);
            state.nextStratum();
            var alone = blit(A, 40);
            state.addBlitToCurrentLayer(alone);
            var overAlone = add(state, B, 45);
            state.up();
            state.up();
            var higher = blit(A, 80);
            state.addBlitToCurrentLayer(higher);
            var overHigher = add(state, B, 85);
            expect(ctx, state, first, alone, overAlone, higher, overHigher);
        });

        s.step("what has no bounds goes with the element before it", ctx -> {
            var state = new GuiRenderState();
            var panel = add(state, B, 0);
            var glyph = unbounded(A, 2);
            state.addGlyphToCurrentLayer(glyph);
            var blit = unbounded(A, 4);
            state.addBlitToCurrentLayer(blit);
            var over = add(state, B, 5);
            expect(ctx, state, panel, blit, glyph, over);
        });

        s.step("a stratum is above all of the last one", ctx -> {
            var state = new GuiRenderState();
            var below = add(state, A, 0);
            state.nextStratum();
            var beside = add(state, B, 40);
            expect(ctx, state, below, beside);
        });

        s.step("a layer asked for by hand does not get in the way", ctx -> {
            var state = new GuiRenderState();
            var a = add(state, A, 0);
            state.up();
            state.up();
            var b = add(state, B, 5);
            var top = add(state, A, 8);
            expect(ctx, state, a, b, top);
        });

        s.step("a reset state starts over, in the mode of the moment", ctx -> {
            var state = new GuiRenderState();
            add(state, A, 0);
            add(state, B, 5);
            state.reset();
            var a = add(state, A, 5);
            var b = add(state, B, 20);
            expect(ctx, state, b, a);
            state.reset();
            UIBatching.setOverride(UIBatching.Mode.IN_ORDER);
            a = add(state, A, 5);
            b = add(state, B, 20);
            expect(ctx, state, a, b);
        });

        s.teardown("default batching", ctx -> UIBatching.setOverride(null));
    }

    private static BlitRenderState blit(RenderPipeline pipeline, int x) {
        return new BlitRenderState(pipeline, TextureSetup.noTexture(), new Matrix3x2f(), x, 0, x + 10, 10,
                0, 1, 0, 1, -1, null);
    }

    private static BlitRenderState unbounded(RenderPipeline pipeline, int x) {
        return new BlitRenderState(pipeline, TextureSetup.noTexture(), new Matrix3x2f(), x, 0, x + 10, 10,
                0, 1, 0, 1, -1, null, null);
    }

    private static BlitRenderState add(GuiRenderState state, RenderPipeline pipeline, int x) {
        var blit = blit(pipeline, x);
        state.addGuiElement(blit);
        return blit;
    }

    /** Sorts {@link #B} before {@link #A} wherever that is allowed, then checks the order. */
    private static void expect(TestContext ctx, GuiRenderState state, GuiElementRenderState... expected) {
        state.sortElements(Comparator.comparing(element -> element.pipeline() == A));
        var drawn = new ArrayList<GuiElementRenderState>();
        state.forEachElement(drawn::add, GuiRenderState.TraverseRange.ALL);
        ctx.check("drawn in order", same(drawn, expected), describe(List.of(expected)), describe(drawn));
    }

    private static boolean same(List<GuiElementRenderState> drawn, GuiElementRenderState[] expected) {
        if (drawn.size() != expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (drawn.get(i) != expected[i]) return false;
        }
        return true;
    }

    private static String describe(List<GuiElementRenderState> elements) {
        var text = new StringBuilder();
        for (var element : elements) {
            text.append(element.pipeline() == A ? 'A' : 'B').append(((BlitRenderState) element).x0()).append(' ');
        }
        return text.toString();
    }
}
