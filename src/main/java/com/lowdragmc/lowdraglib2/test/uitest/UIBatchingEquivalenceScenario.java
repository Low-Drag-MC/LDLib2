package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SDFRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ProgressBar;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.capture.FrameCapture;
import com.mojang.blaze3d.platform.NativeImage;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.Util;
import net.minecraft.util.TimeSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector4f;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Batched UI drawing must produce exactly the pixels immediate drawing does. Every scene is captured with the
 * pipeline off, on, off and on again: the two "off" frames prove the scene holds still, and each "on" frame must
 * equal the "off" frame next to it pixel for pixel.
 *
 * <p>Minecraft's clock ({@link Util#timeSource}) is frozen for each comparison, which stops ticks, partial ticks,
 * caret blink, scrolling text and every other animation that reads it, so animated scenes are held to the same
 * standard. The runner's settle delay reads the same clock, which is why this scenario settles for 0 ms and
 * waits in frames instead.
 *
 * <p>A last group compares the per-vertex SDF rect against a copy of the uniform-based one it replaced, drawn
 * in the same frame setup, so the shader conversion is held to the same standard.
 */
@LDLRegisterClient(name = UIBatchingEquivalenceScenario.NAME, group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingEquivalenceScenario implements UIScenario {
    static final String NAME = "ui_batching_equivalence";
    private static final int SETTLE_FRAMES = 3;
    private static final int OPAQUE = 0xFF2B2D30;

    private static TimeSource.NanoTimeSource liveClock;
    private static final List<String> EXAMPLES = List.of("button", "label", "text-area", "progress-bar",
            "item-fluid-slots", "toggle", "switch", "selector", "scroller", "text-field", "tag-field",
            "structured-tag-editor", "tree-list", "code-editor", "scene", "search-component", "color-selector",
            "tab-view", "scroller-view", "graph-view", "split-view");

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("rendering", "visual")
                .defaultSettleMs(0)
                .defaultTimeoutMs(60_000)
                .scenarioTimeoutMs(15 * 60_000);
    }

    @Override
    public void define(ScenarioBuilder s) {
        scene(s, "editor", UIRenderBenchScenario::editorScene, UIRenderBenchScenario::showDesign);
        scene(s, "code", UIRenderBenchScenario::codeScene, ctx -> {});
        scene(s, "graph", UIRenderBenchScenario::graphScene, ctx -> {});
        scene(s, "widgets_modern", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MODERN), ctx -> {});
        scene(s, "widgets_gdp", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.GDP), ctx -> {});
        scene(s, "widgets_mc", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MC), ctx -> {});
        scene(s, "list", UIRenderBenchScenario::listScene, ctx -> {});
        scene(s, "items", UIBatchingEquivalenceScenario::itemScene, ctx -> {});
        scene(s, "transforms", UIBatchingEquivalenceScenario::transformScene, ctx -> {});
        scene(s, "layers", UIBatchingEquivalenceScenario::layerScene, ctx -> {});
        scene(s, "sdf_shapes", ctx -> sdfScene(ctx, false), ctx -> {});

        s.group("component examples", g -> {
            g.openScreenTest("component_examples")
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .awaitElement("#right_container")
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop);
            for (var example : EXAMPLES) {
                g.step("show " + example, ctx -> ctx.el("#example-" + example).as(Toggle.class).setValue(true, true))
                        .frames(10);
                compare(g, "example_" + example);
            }
            g.closeScreen();
        });

        s.group("legacy sdf rect", g -> {
            g.openModularUI("sdf_legacy", ctx -> sdfScene(ctx, true))
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop)
                    .frames(10)
                    .step("immediate, legacy rects", ctx -> {
                        freezeClock();
                        UIDrawBatcher.setOverride(false);
                        useSdf(ctx, true);
                    })
                    .frames(SETTLE_FRAMES)
                    .step("capture legacy rects", ctx -> ctx.put("legacy_ref", grab()))
                    .step("immediate, new rects", ctx -> useSdf(ctx, false))
                    .frames(SETTLE_FRAMES)
                    .step("new rects match legacy ones drawn immediately",
                            ctx -> expectSame(ctx, "sdf_legacy_vs_new_immediate", ctx.get("legacy_ref"), grab()))
                    .step("batched, new rects", ctx -> UIDrawBatcher.setOverride(true))
                    .frames(SETTLE_FRAMES)
                    .step("batched rects match legacy ones",
                            ctx -> expectSame(ctx, "sdf_legacy_vs_new_batched", ctx.get("legacy_ref"), grab()))
                    .step("release", ctx -> {
                        ctx.state().remove("legacy_ref");
                        UIDrawBatcher.setOverride(null);
                        thawClock();
                    })
                    .closeScreen();
        });

        s.teardown("default pipeline and live clock", ctx -> {
            UIDrawBatcher.setOverride(null);
            thawClock();
        });
    }

    private static void freezeClock() {
        if (liveClock != null) return;
        liveClock = Util.timeSource;
        long now = liveClock.getAsLong();
        Util.timeSource = () -> now;
    }

    /** Hands time back to the clock it was taken from; it jumps forward by however long it stood still. */
    private static void thawClock() {
        if (liveClock == null) return;
        Util.timeSource = liveClock;
        liveClock = null;
    }

    private static void scene(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory,
                              Consumer<TestContext> setup) {
        s.group(name, g -> {
            g.openModularUI(name, factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(5)
                    .step("set up " + name, setup)
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop)
                    .frames(30);
            compare(g, name);
            g.closeScreen();
        });
    }

    /** The world behind a translucent UI keeps moving; an opaque root keeps it out of the captures. */
    private static void opaqueBackdrop(TestContext ctx) {
        var root = ctx.requireUI().ui.rootElement;
        if (root.getStyle().backgroundTexture() == IGuiTexture.EMPTY) {
            root.style(style -> style.backgroundTexture(new ColorRectTexture(OPAQUE)));
        }
    }

    private record Counts(double draws, double commands, double batches) {
        static Counts of(UIRenderProfiler.Result result) {
            return new Counts(UIRenderProfiler.Result.stats(result.drawCalls()).mean(),
                    UIRenderProfiler.Result.stats(result.batchedCommands()).mean(),
                    UIRenderProfiler.Result.stats(result.batches()).mean());
        }
    }

    private static void compare(ScenarioBuilder g, String name) {
        String off1 = name + "_off1", off2 = name + "_off2", on1 = name + "_on1";
        g.step(name + ": immediate", ctx -> {
                    freezeClock();
                    UIDrawBatcher.setOverride(false);
                    UIRenderProfiler.start(false);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": capture immediate", ctx -> {
                    ctx.put(name + "_off_counts", Counts.of(UIRenderProfiler.stop()));
                    ctx.put(off1, grab());
                })
                .step(name + ": batched", ctx -> {
                    UIDrawBatcher.setOverride(true);
                    UIRenderProfiler.start(false);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": capture batched", ctx -> {
                    ctx.put(name + "_on_counts", Counts.of(UIRenderProfiler.stop()));
                    ctx.put(on1, grab());
                })
                .step(name + ": immediate again", ctx -> UIDrawBatcher.setOverride(false))
                .frames(SETTLE_FRAMES)
                .step(name + ": capture immediate again", ctx -> ctx.put(off2, grab()))
                .step(name + ": batched again", ctx -> UIDrawBatcher.setOverride(true))
                .frames(SETTLE_FRAMES)
                .step(name + ": batched frames equal immediate frames", ctx -> {
                    int[] a1 = ctx.get(off1), b1 = ctx.get(on1), a2 = ctx.get(off2), b2 = grab();
                    try {
                        expectSame(ctx, name + "_still", a1, a2);
                        expectSame(ctx, name + "_first", a1, b1);
                        expectSame(ctx, name + "_second", a2, b2);
                        Counts off = ctx.get(name + "_off_counts"), on = ctx.get(name + "_on_counts");
                        ctx.log("%s: draw calls %.1f immediate -> %.1f batched (%.1f draws recorded into %.1f batches)"
                                .formatted(name, off.draws(), on.draws(), on.commands(), on.batches()));
                        ctx.check(name + ": the batched frames recorded draws", on.commands() > 0);
                    } finally {
                        ctx.state().remove(off1);
                        ctx.state().remove(on1);
                        ctx.state().remove(off2);
                        ctx.state().remove(name + "_off_counts");
                        ctx.state().remove(name + "_on_counts");
                        UIDrawBatcher.setOverride(null);
                        thawClock();
                    }
                });
    }

    private static int width;
    private static int height;

    private static int[] grab() {
        var image = FrameCapture.grab();
        try {
            width = image.getWidth();
            height = image.getHeight();
            return image.getPixelsRGBA();
        } finally {
            FrameCapture.closeQuietly(image);
        }
    }

    /** Checks two frames are identical and writes both plus a diff when they are not. */
    private static void expectSame(TestContext ctx, String label, int[] expected, int[] actual) {
        ctx.require(label + ": frames have the same size", expected.length == actual.length);
        int changed = 0, maxDelta = 0;
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] == actual[i]) continue;
            changed++;
            for (int shift = 0; shift < 32; shift += 8) {
                maxDelta = Math.max(maxDelta, Math.abs(((expected[i] >>> shift) & 0xFF) - ((actual[i] >>> shift) & 0xFF)));
            }
            int x = i % width, y = i / width;
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            x1 = Math.max(x1, x);
            y1 = Math.max(y1, y);
        }
        if (changed > 0) {
            var dir = ctx.outDir().resolve("screenshots").resolve(NAME);
            write(dir.resolve(label + "_expected.png"), expected, null);
            write(dir.resolve(label + "_actual.png"), actual, null);
            write(dir.resolve(label + "_diff.png"), expected, actual);
            ctx.attach(label + "_diff", dir.resolve(label + "_diff.png").toString());
            ctx.log("%s: %d pixels differ, max channel delta %d, within x=[%d,%d] y=[%d,%d]"
                    .formatted(label, changed, maxDelta, x0, x1, y0, y1));
        }
        ctx.check(label + ": identical pixels", changed == 0, 0, changed);
    }

    private static void write(Path path, int[] pixels, int[] other) {
        var image = new NativeImage(width, height, false);
        try {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int i = y * width + x;
                    int p = pixels[i];
                    if (other != null) {
                        // dim the frame and paint the differing pixels red
                        p = other[i] != p ? 0xFF0000FF : 0xFF000000 | (((p >> 2) & 0x3F3F3F));
                    }
                    image.setPixelRGBA(x, y, p);
                }
            }
            FrameCapture.write(image, path);
        } catch (IOException e) {
            throw new IllegalStateException("could not write " + path, e);
        } finally {
            image.close();
        }
    }

    // region scenes

    private static final List<ItemStack> STATIC_ITEMS = List.of(
            new ItemStack(Items.STONE), new ItemStack(Items.GRANITE), new ItemStack(Items.OAK_PLANKS),
            new ItemStack(Items.OAK_LOG), new ItemStack(Items.BRICKS), new ItemStack(Items.BOOKSHELF),
            new ItemStack(Items.GLASS), new ItemStack(Items.OAK_LEAVES), new ItemStack(Items.GRASS_BLOCK),
            new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.FURNACE), new ItemStack(Items.CHEST),
            new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.IRON_INGOT, 12), new ItemStack(Items.GOLD_INGOT),
            new ItemStack(Items.EMERALD), new ItemStack(Items.STICK, 3), new ItemStack(Items.APPLE),
            new ItemStack(Items.BREAD), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.DIAMOND_PICKAXE),
            new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32), new ItemStack(Items.BOOK),
            new ItemStack(Items.REDSTONE), new ItemStack(Items.COAL, 7), new ItemStack(Items.OAK_DOOR),
            new ItemStack(Items.TORCH), new ItemStack(Items.RED_WOOL), new ItemStack(Items.WHITE_STAINED_GLASS),
            new ItemStack(Items.ICE), new ItemStack(Items.SLIME_BLOCK), new ItemStack(Items.SHIELD),
            new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.TNT), new ItemStack(Items.ANVIL));

    private static ModularUI itemScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(2).gapAll(2));
        for (int i = 0; i < 96; i++) {
            var stack = STATIC_ITEMS.get(i % STATIC_ITEMS.size()).copy();
            if (i % 7 == 3 && stack.isDamageableItem()) stack.setDamageValue(stack.getMaxDamage() / 3);
            var cell = new UIElement();
            IGuiTexture background = i % 2 == 0 ? Sprites.BORDER : SDFRectTexture.of(0xFF3C3F41);
            cell.layout(layout -> layout.width(56).height(30).paddingAll(2));
            cell.style(style -> style.backgroundTexture(background));
            var icon = new UIElement();
            icon.layout(layout -> layout.width(16).height(16));
            icon.style(style -> style.backgroundTexture(new ItemStackTexture(stack)));
            cell.addChildren(icon, new Label().setText(stack.getHoverName().getString()));
            root.addChild(cell);
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static UIElement card(int index) {
        var card = new UIElement();
        card.layout(layout -> layout.width(110).paddingAll(4).gapAll(2));
        card.style(style -> style.backgroundTexture(index % 2 == 0
                ? new SDFRectTexture().setColor(0xE0404650).setRadius(5).setStroke(1).setBorderColor(0xFF8090A0)
                : Sprites.BORDER));
        card.addChildren(
                new Label().setText("Card " + index),
                new Button().setText("Press " + index),
                new Toggle().setText("toggle"),
                new ProgressBar().setProgress((index % 5) / 5f));
        return card;
    }

    private static ModularUI transformScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(20).gapAll(6));
        float[] rotations = {0, 15, 45, 90, -30, 180, 7.5f, -60};
        float[] scales = {1, 0.75f, 1.25f, 0.5f, 1.5f};
        for (int i = 0; i < 40; i++) {
            var card = card(i);
            float rotation = rotations[i % rotations.length], scale = scales[i % scales.length];
            card.style(style -> style.transform2D(new Transform2D().rotation(rotation).scale(scale)));
            // every fourth card pulls itself over its neighbour so rotated draws overlap
            if (i % 4 == 1) card.layout(layout -> layout.marginLeft(-40));
            root.addChild(card);
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static ModularUI layerScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(10).gapAll(10));

        // translucent groups go through an off-screen layer
        for (int i = 0; i < 6; i++) {
            var group = new UIElement();
            group.layout(layout -> layout.width(150).paddingAll(4).gapAll(3));
            float opacity = 0.3f + 0.1f * i;
            group.style(style -> style.opacity(opacity).backgroundTexture(SDFRectTexture.of(0xFF506070)));
            group.addChildren(card(i), card(i + 1));
            root.addChild(group);
        }

        // nested clipping: some children fit their clip, others are cut by it
        for (int i = 0; i < 6; i++) {
            var outer = new UIElement();
            outer.layout(layout -> layout.width(120).height(90).paddingAll(4));
            outer.style(style -> style.overflowVisible(false).backgroundTexture(Sprites.BORDER));
            var inner = new UIElement();
            int shift = i * 12;
            inner.layout(layout -> layout.width(140).height(120).marginLeft(-shift / 2f).marginTop(-shift / 3f).paddingAll(3));
            inner.style(style -> style.overflowVisible(false).backgroundTexture(SDFRectTexture.of(0xFF2F3F4F)));
            inner.addChildren(card(i + 10), new Label().setText("clipped text that runs well past the edge " + i));
            outer.addChild(inner);
            root.addChild(outer);
        }

        // absolutely placed, overlapping, z-ordered
        var stack = new UIElement();
        stack.layout(layout -> layout.width(300).height(200));
        stack.style(style -> style.backgroundTexture(SDFRectTexture.of(0xFF202830)));
        int[] zIndices = {0, 2, 1, -1, 3};
        for (int i = 0; i < zIndices.length; i++) {
            var card = card(i + 20);
            int z = zIndices[i], offset = i * 30;
            card.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(offset).top(offset / 2f));
            card.style(style -> style.zIndex(z));
            stack.addChild(card);
        }
        root.addChild(stack);

        // tinted subtrees change the shader colour mid-frame
        for (int i = 0; i < 4; i++) {
            var tinted = card(i + 30);
            int color = new int[]{0xFFFF8080, 0xFF80FF80, 0x808080FF, 0xFFFFFFFF}[i];
            tinted.style(style -> style.color(color));
            root.addChild(tinted);
        }

        var colors = new ColorSelector();
        colors.layout(layout -> layout.width(200).height(160));
        colors.setColor(0xFF3A7BD5);
        root.addChild(colors);
        root.addChild(new TextField().setText("a text field"));
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private record SdfSpec(int color, int border, float stroke, Vector4f radius, float width, float height,
                           float rotation) {
    }

    private static List<SdfSpec> sdfSpecs() {
        var specs = new ArrayList<SdfSpec>();
        int[] colors = {0xFFE06C75, 0x80FFFFFF, 0xFF61AFEF, 0x40000000, 0xFF98C379, 0xC0C678DD};
        float[] strokes = {0, 0.5f, 1, 2.5f};
        Vector4f[] radii = {new Vector4f(0), new Vector4f(3), new Vector4f(8), new Vector4f(40),
                new Vector4f(0, 6, 0, 6), new Vector4f(2, 4, 8, 16)};
        float[] rotations = {0, 0, 0, 30, 0, -45};
        for (int i = 0; i < 72; i++) {
            specs.add(new SdfSpec(colors[i % colors.length], 0xFF000000 | (i * 0x1F3D5B),
                    strokes[i % strokes.length], radii[(i / 2) % radii.length],
                    18 + (i % 5) * 7.25f, 10 + (i % 4) * 5.5f, rotations[(i / 3) % rotations.length]));
        }
        return specs;
    }

    private static ModularUI sdfScene(TestContext ctx, boolean legacy) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(6.5f));
        var specs = sdfSpecs();
        var elements = new ArrayList<UIElement>();
        for (int i = 0; i < specs.size(); i++) {
            var spec = specs.get(i);
            var element = new UIElement();
            // no gap: neighbours touch, so the anti-aliased edges of adjacent rects meet
            float margin = i % 3 == 0 ? 0 : 1.5f;
            element.layout(layout -> layout.width(spec.width()).height(spec.height()).marginAll(margin));
            if (spec.rotation() != 0) {
                element.style(style -> style.transform2D(new Transform2D().rotation(spec.rotation())));
            }
            element.addChild(new Label().setText(Integer.toString(i)));
            elements.add(element);
            root.addChild(element);
        }
        ctx.put("sdf_elements", elements);
        ctx.put("sdf_specs", specs);
        useSdf(ctx, legacy);
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static void useSdf(TestContext ctx, boolean legacy) {
        List<UIElement> elements = ctx.get("sdf_elements");
        List<SdfSpec> specs = ctx.get("sdf_specs");
        for (int i = 0; i < elements.size(); i++) {
            var spec = specs.get(i);
            IGuiTexture texture = legacy
                    ? new LegacySdfRectTexture(spec.color(), spec.border(), spec.stroke(), new Vector4f(spec.radius()))
                    : new SDFRectTexture().setColor(spec.color()).setBorderColor(spec.border())
                    .setStroke(spec.stroke()).setRadius(new Vector4f(spec.radius()));
            elements.get(i).style(style -> style.backgroundTexture(texture));
        }
    }

    // endregion
}
