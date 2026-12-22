package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIBatching;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Function;

import static com.lowdragmc.lowdraglib2.test.uitest.UIFrameEquivalence.*;

/**
 * Checks that sorting a frame into layers ({@link UIBatching}) does not change a pixel. A scene is drawn with every
 * element on top of the last, in the order it was submitted, then batched, then both again, under a frozen clock; the
 * two frames drawn in order prove the scene holds still, and each batched one has to equal them. It is then drawn once
 * more with the layer of every element checked against all the elements below it.
 */
final class UIBatchingComparison {
    private static final int SETTLE_FRAMES = 3;

    private UIBatchingComparison() {
    }

    static void configure(ScenarioOptions options) {
        options.tags("rendering", "visual")
                .defaultSettleMs(0)
                .defaultTimeoutMs(60_000)
                .scenarioTimeoutMs(15 * 60_000);
    }

    static void restore() {
        UIRenderProfiler.stop();
        UIBatching.setOverride(null);
        thawClock();
    }

    static void scene(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory,
                      Consumer<TestContext> setup) {
        s.group(name, g -> {
            g.openModularUI(name, factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(5)
                    .step("set up " + name, setup)
                    .step("opaque backdrop", UIFrameEquivalence::opaqueBackdrop)
                    .frames(20);
            compare(g, name, null);
            g.closeScreen();
        });
    }

    /**
     * @param surface what to compare the frames of, or {@code null} for the game window
     */
    static void compare(ScenarioBuilder g, String name, @Nullable Function<TestContext, UISurface> surface) {
        String inOrder1 = name + "_in_order1", batched1 = name + "_batched1", inOrder2 = name + "_in_order2";
        Function<TestContext, int[]> frame = ctx -> surface == null ? grab() : grab(surface.apply(ctx).target());
        g.step(name + ": in order", ctx -> {
                    freezeClock();
                    use(ctx, name, UIBatching.Mode.IN_ORDER);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": capture in order", ctx -> ctx.put(inOrder1, frame.apply(ctx)))
                .step(name + ": batched", ctx -> use(ctx, name, UIBatching.Mode.ON))
                .frames(SETTLE_FRAMES)
                .step(name + ": capture batched", ctx -> ctx.put(batched1, frame.apply(ctx)))
                .step(name + ": in order again", ctx -> use(ctx, name, UIBatching.Mode.IN_ORDER))
                .frames(SETTLE_FRAMES)
                .step(name + ": capture in order again", ctx -> ctx.put(inOrder2, frame.apply(ctx)))
                .step(name + ": Minecraft's layers", ctx -> use(ctx, name, UIBatching.Mode.OFF))
                .frames(SETTLE_FRAMES)
                .step(name + ": measure Minecraft's layers", ctx -> ctx.log("%s: %d pixels differ with Minecraft's layers"
                        .formatted(name, differing(ctx.get(inOrder2), frame.apply(ctx)))))
                .step(name + ": batched again", ctx -> use(ctx, name, UIBatching.Mode.ON))
                .frames(SETTLE_FRAMES)
                .step(name + ": batched frames equal the ones drawn in order", ctx -> {
                    int[] a1 = ctx.get(inOrder1), b1 = ctx.get(batched1), a2 = ctx.get(inOrder2), b2 = frame.apply(ctx);
                    ctx.state().remove(inOrder1);
                    ctx.state().remove(batched1);
                    ctx.state().remove(inOrder2);
                    expectSame(ctx, ctx.scenarioName(), name + "_still", a1, a2);
                    expectSame(ctx, ctx.scenarioName(), name + "_first", a1, b1);
                    expectSame(ctx, ctx.scenarioName(), name + "_second", a2, b2);
                    ctx.put(name + "_violations", UIBatching.violations());
                    use(ctx, name, UIBatching.Mode.VERIFY);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": every element is above what it covers", ctx -> {
                    int found = UIBatching.violations() - ctx.<Integer>get(name + "_violations");
                    ctx.state().remove(name + "_violations");
                    use(ctx, name, null);
                    thawClock();
                    ctx.check(name + ": elements in a wrong layer", found == 0, 0, found);
                });
    }

    /** Switches the mode, logging the draws the last one took. */
    private static void use(TestContext ctx, String name, UIBatching.@Nullable Mode mode) {
        var draws = UIRenderProfiler.stop().guiDraws();
        if (UIBatching.mode() != UIBatching.Mode.VERIFY && draws.length > 0) {
            ctx.log("%s: %d draws %s".formatted(name, draws[draws.length - 1], UIBatching.mode()));
        }
        UIBatching.setOverride(mode);
        if (mode != null) UIRenderProfiler.start();
    }
}
