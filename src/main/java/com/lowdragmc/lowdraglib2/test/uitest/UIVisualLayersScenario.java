package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.window.OsWindowManager;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Clip;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.window.ModularUIWindow;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

import static com.lowdragmc.lowdraglib2.test.uitest.UIBatchingComparison.*;

/**
 * Translucent and masked elements, which are drawn off-screen first, where the pixels do not fall into place by
 * themselves: the window is not a whole number of gui units wide, and other windows have a gui scale of their own.
 * What is inside has to batch without changing a pixel, and going off-screen has to leave every pixel where it was.
 */
@LDLRegisterClient(name = "ui_visual_layers", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIVisualLayersScenario implements UIScenario {
    private static final String WINDOW = "visual_layers_window", PANEL = "visual_layers_panel";

    @Override
    public void configure(ScenarioOptions options) {
        UIBatchingComparison.configure(options);
        options.guiScale(7);
    }

    @Override
    public void define(ScenarioBuilder s) {
        scene(s, "layers", UIVisualLayersScenario::layers, ctx -> {});
        for (int scale : new int[]{1, 3}) {
            window(s, "layers_window_scale_" + scale, scale, UIVisualLayersScenario::layers,
                    (g, name) -> compare(g, name, UIVisualLayersScenario::surface));
        }

        s.group("see-through layer", g -> {
            g.openModularUI("panel", UIVisualLayersScenario::panel)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(10);
            compareWithLayer(g, "panel", null);
            g.closeScreen();
        });
        s.group("a 3D scene in a layer", g -> {
            g.openModularUI("scene", UIVisualLayersScenario::scenePanel)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(60)
                    .screenshot("scene");
            compareWithLayer(g, "scene", null);
            g.closeScreen();
        });
        s.group("an enchanted item in a layer", g -> g
                .openModularUI("glint", UIVisualLayersScenario::enchantedItem)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .frames(20)
                .step("grab", ctx -> ctx.put("glint", UIFrameEquivalence.grab()))
                .waitMs(300)
                .step("it keeps glinting", ctx -> {
                    int changed = UIFrameEquivalence.differing(ctx.get("glint"), UIFrameEquivalence.grab());
                    ctx.state().remove("glint");
                    ctx.check("pixels changed", changed > 0, "> 0", changed);
                })
                .closeScreen());
        for (int scale : new int[]{1, 3}) {
            window(s, "panel_window_scale_" + scale, scale, UIVisualLayersScenario::panel,
                    (g, name) -> compareWithLayer(g, name, UIVisualLayersScenario::surface));
        }

        s.teardown("default batching, live clock, no window", ctx -> {
            UIBatchingComparison.restore();
            for (var host : OsWindowManager.hosts()) {
                OsWindowManager.close(host);
            }
        });
    }

    private interface Comparison {
        void add(ScenarioBuilder g, String name);
    }

    private static void window(ScenarioBuilder s, String name, int guiScale, Function<TestContext, ModularUI> factory,
                               Comparison comparison) {
        s.group(name, g -> {
            g.step("open the window", ctx -> {
                        var ui = factory.apply(ctx);
                        UIFrameEquivalence.opaqueBackdrop(ui);
                        var window = new ModularUIWindow(ui, name);
                        window.setGuiScale(guiScale);
                        ctx.require("the window opened",
                                window.open(Integer.MIN_VALUE, Integer.MIN_VALUE, 1103, 701, false));
                        ctx.put(WINDOW, window);
                    })
                    .waitUntil("it has a surface", ctx -> surface(ctx) != null)
                    .frames(30);
            comparison.add(g, name);
            g.step("close the window", ctx -> OsWindowManager.close(ctx.<ModularUIWindow>get(WINDOW))).frames(5);
        });
    }

    private static UISurface surface(TestContext ctx) {
        return ctx.<ModularUIWindow>get(WINDOW).surface();
    }

    /** Draws the panel directly, then through a mask that keeps all of it. */
    private static void compareWithLayer(ScenarioBuilder g, String name,
                                         @Nullable Function<TestContext, UISurface> surface) {
        Function<TestContext, int[]> frame = ctx -> surface == null
                ? UIFrameEquivalence.grab() : UIFrameEquivalence.grab(surface.apply(ctx).target());
        g.step("freeze the clock", ctx -> UIFrameEquivalence.freezeClock())
                .frames(3)
                .step("grab", ctx -> ctx.put(name, frame.apply(ctx)))
                .step("through a layer", ctx -> ctx.<UIElement>get(PANEL).style(style ->
                        style.clip(Clip.MASK).mask(new ColorRectTexture(-1))))
                .frames(3)
                .step("the same pixels", ctx -> {
                    UIFrameEquivalence.expectSame(ctx, ctx.scenarioName(), name + "_direct_vs_layer", ctx.get(name),
                            frame.apply(ctx));
                    ctx.state().remove(name);
                    UIFrameEquivalence.thawClock();
                });
    }

    private static ModularUI layers(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW));
        var translucent = half().addChild(new RandomShapes(61, 150));
        translucent.style(style -> style.opacity(0.7f));
        var masked = half().addChild(new RandomShapes(62, 150));
        masked.style(style -> style.clip(Clip.MASK).mask(new ColorRectTexture(0xC0FFFFFF)));
        return UIRenderBenchScenario.themed(ctx, root.addChildren(translucent, masked));
    }

    private static UIElement half() {
        var half = new UIElement();
        half.layout(layout -> layout.widthPercent(50).heightPercent(100));
        return half;
    }

    private static ModularUI panel(TestContext ctx) {
        return panel(ctx, new RandomShapes(63, 300));
    }

    private static ModularUI panel(TestContext ctx, UIElement content) {
        var panel = new UIElement();
        panel.layout(layout -> layout.widthPercent(100).heightPercent(100));
        panel.style(style -> style.backgroundTexture(new ColorRectTexture(0xFF303840)));
        ctx.put(PANEL, panel);
        return UIRenderBenchScenario.themed(ctx, new UIElement().addChild(panel.addChild(content)));
    }

    private static ModularUI scenePanel(TestContext ctx) {
        var level = new TrackedDummyWorld();
        level.setBlockAndUpdate(BlockPos.ZERO, Blocks.DIAMOND_BLOCK.defaultBlockState());
        var scene = new Scene();
        scene.layout(layout -> layout.width(160).height(160));
        scene.createScene(level).setRenderedCore(List.of(BlockPos.ZERO));
        return panel(ctx, scene);
    }

    private static ModularUI enchantedItem(TestContext ctx) {
        var item = new UIElement();
        item.layout(layout -> layout.width(64).height(64));
        item.style(style -> style.opacity(0.5f).backgroundTexture(new ItemStackTexture(Items.ENCHANTED_GOLDEN_APPLE)));
        var root = new UIElement().style(style -> style.backgroundTexture(new ColorRectTexture(0xFF303840)));
        return UIRenderBenchScenario.themed(ctx, root.addChild(item));
    }
}
