package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.window.OsWindowManager;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.window.ModularUIWindow;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import static com.lowdragmc.lowdraglib2.test.uitest.UIBatchingComparison.*;

/**
 * Batching ({@link UIBatchingComparison}) shapes of every kind that overlap, touch and are cut by clips, under zooms and
 * rotations: in the game window, inside a scroller, and in windows of their own whose gui scale is not the game's.
 */
@LDLRegisterClient(name = "ui_batching_random", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingRandomScenario implements UIScenario {
    private static final String WINDOW = "batching_window";

    @Override
    public void configure(ScenarioOptions options) {
        UIBatchingComparison.configure(options);
    }

    @Override
    public void define(ScenarioBuilder s) {
        for (int seed = 1; seed <= 6; seed++) {
            int current = seed;
            scene(s, "random_" + seed, ctx -> randomScene(ctx, current, 400), ctx -> {});
        }
        scene(s, "random_scrolled", UIBatchingRandomScenario::scrolledScene, ctx -> {});
        window(s, "window_scale_1", 1);
        window(s, "window_scale_3", 3);

        s.teardown("default batching, live clock, no window", ctx -> {
            UIBatchingComparison.restore();
            for (var host : OsWindowManager.hosts()) {
                OsWindowManager.close(host);
            }
        });
    }

    /** The same shapes in a window of its own; its width is odd, so its gui units are not whole pixels at scale 3. */
    private static void window(ScenarioBuilder s, String name, int guiScale) {
        s.group(name, g -> {
            g.step("open the window", ctx -> {
                        var ui = randomScene(ctx, 40 + guiScale, 300);
                        UIFrameEquivalence.opaqueBackdrop(ui);
                        var window = new ModularUIWindow(ui, name);
                        window.setGuiScale(guiScale);
                        ctx.require("the window opened",
                                window.open(Integer.MIN_VALUE, Integer.MIN_VALUE, 1103, 701, false));
                        ctx.put(WINDOW, window);
                    })
                    .waitUntil("it has a surface", ctx -> ctx.<ModularUIWindow>get(WINDOW).surface() != null)
                    .frames(30);
            compare(g, name, ctx -> ctx.<ModularUIWindow>get(WINDOW).surface());
            g.step("close the window", ctx -> OsWindowManager.close(ctx.<ModularUIWindow>get(WINDOW))).frames(5);
        });
    }

    private static ModularUI randomScene(TestContext ctx, long seed, int count) {
        var root = new UIElement();
        root.addChild(new RandomShapes(seed, count));
        return UIRenderBenchScenario.themed(ctx, root);
    }

    /** Random shapes cut by the view they scroll in, between labels. */
    private static ModularUI scrolledScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.paddingAll(11));
        var scroller = new ScrollerView();
        scroller.layout(layout -> layout.width(231).height(147));
        for (int i = 0; i < 6; i++) {
            var shapes = new RandomShapes(20 + i, 40);
            shapes.layout(layout -> layout.height(60));
            scroller.addScrollViewChild(shapes);
            scroller.addScrollViewChild(new Label().setText("below shapes " + i));
        }
        root.addChild(scroller);
        return UIRenderBenchScenario.themed(ctx, root);
    }
}
