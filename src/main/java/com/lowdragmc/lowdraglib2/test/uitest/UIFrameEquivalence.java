package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SDFRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Clip;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ProgressBar;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.capture.FrameCapture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.util.TimeSource;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * What the scenarios that draw one UI two ways and compare the frames share: a frozen clock, frame grabs and their
 * comparison, and scenes that exercise transforms, layers, clipping and z-order.
 *
 * <p>Minecraft's clock ({@link Util#timeSource}) is frozen for each comparison, which stops ticks, partial ticks,
 * caret blink, scrolling text and every other animation that reads it, so animated scenes are held to the same
 * standard. The runner's settle delay reads the same clock, which is why such scenarios settle for 0 ms and wait in
 * frames instead.
 */
final class UIFrameEquivalence {
    private static final int OPAQUE = 0xFF2B2D30;
    static final List<String> EXAMPLES = List.of("button", "label", "text-area", "progress-bar",
            "item-fluid-slots", "toggle", "switch", "selector", "scroller", "text-field", "tag-field",
            "structured-tag-editor", "tree-list", "code-editor", "scene", "search-component", "color-selector",
            "tab-view", "scroller-view", "graph-view", "split-view");

    @Nullable
    private static TimeSource.NanoTimeSource liveClock;
    private static int width;
    private static int height;

    private UIFrameEquivalence() {
    }

    static void freezeClock() {
        if (liveClock != null) return;
        liveClock = Util.timeSource;
        long now = liveClock.getAsLong();
        Util.timeSource = () -> now;
    }

    /** Hands time back to the clock it was taken from; it jumps forward by however long it stood still. */
    static void thawClock() {
        if (liveClock == null) return;
        Util.timeSource = liveClock;
        liveClock = null;
    }

    /** The world behind a translucent UI keeps moving; an opaque root keeps it out of the captures. */
    static void opaqueBackdrop(TestContext ctx) {
        opaqueBackdrop(ctx.requireUI());
    }

    static void opaqueBackdrop(ModularUI ui) {
        var root = ui.ui.rootElement;
        if (root.getStyle().backgroundTexture() == IGuiTexture.EMPTY) {
            root.style(style -> style.backgroundTexture(new ColorRectTexture(OPAQUE)));
        }
    }

    static int[] grab() {
        return pixels(FrameCapture.grab());
    }

    static int[] grab(RenderTarget target) {
        return pixels(FrameCapture.grab(target));
    }

    private static int[] pixels(NativeImage image) {
        try {
            width = image.getWidth();
            height = image.getHeight();
            return image.getPixelsABGR();
        } finally {
            FrameCapture.closeQuietly(image);
        }
    }

    static int differing(int[] expected, int[] actual) {
        int changed = 0;
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] != actual[i]) changed++;
        }
        return changed;
    }

    /** Checks two frames are identical and writes both plus a diff, under {@code scenario}, when they are not. */
    static void expectSame(TestContext ctx, String scenario, String label, int[] expected, int[] actual) {
        expectSame(ctx, scenario, label, expected, actual, 0);
    }

    /** @param tolerance how far apart a channel may be */
    static void expectSame(TestContext ctx, String scenario, String label, int[] expected, int[] actual, int tolerance) {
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
            var dir = ctx.outDir().resolve("screenshots").resolve(scenario);
            write(dir.resolve(label + "_expected.png"), expected, null);
            write(dir.resolve(label + "_actual.png"), actual, null);
            write(dir.resolve(label + "_diff.png"), expected, actual);
            ctx.attach(label + "_diff", dir.resolve(label + "_diff.png").toString());
            ctx.log("%s: %d pixels differ, max channel delta %d, within x=[%d,%d] y=[%d,%d]"
                    .formatted(label, changed, maxDelta, x0, x1, y0, y1));
        }
        ctx.check(label + ": the same pixels", maxDelta <= tolerance, "a channel off by at most " + tolerance,
                changed + " pixels, by up to " + maxDelta);
    }

    private static void write(Path path, int[] pixels, int @Nullable [] other) {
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
                    image.setPixelABGR(x, y, p);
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

    static ModularUI transformScene(TestContext ctx) {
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

    static ModularUI layerScene(TestContext ctx) {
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
            outer.style(style -> style.clip(Clip.SCISSOR).backgroundTexture(Sprites.BORDER));
            var inner = new UIElement();
            int shift = i * 12;
            inner.layout(layout -> layout.width(140).height(120).marginLeft(-shift / 2f).marginTop(-shift / 3f).paddingAll(3));
            inner.style(style -> style.clip(Clip.SCISSOR).backgroundTexture(SDFRectTexture.of(0xFF2F3F4F)));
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

        // tinted subtrees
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

    // endregion
}
