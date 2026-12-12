package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UIElementRenderer;
import com.lowdragmc.lowdraglib2.gui.ui.UIElementRendererRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.UISubtreeCulling;
import com.lowdragmc.lowdraglib2.gui.ui.data.Clip;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import static com.lowdragmc.lowdraglib2.test.uitest.UIFrameEquivalence.*;

/**
 * Passing over a subtree whose every box lies outside the scissor box ({@link UISubtreeCulling}) must not change
 * a pixel, nor what the cursor hits. Each state is captured with every subtree walked, with skipping, then both
 * again, under a frozen clock; its hit tests are compared point by point over the whole window; and it is drawn
 * once more in verify mode, which walks everything and counts elements drawn or hit inside a subtree that would
 * have been skipped.
 *
 * <p>The escape scene holds rows scrolled out of view whose descendants still reach into it, and is then
 * changed while skipping is on: a descendant of such a row moved into view by a margin, a transform, a new child,
 * a display change or growing, and the view scrolled. A subtree whose cached bounds were not refreshed by the
 * change shows up as a missing element.
 *
 * <p>Ticking passes over subtrees in which nothing ticks; a tree changed between and during ticks must tick the
 * same elements in the same order with every subtree walked, with skipping, and in verify mode.
 */
@LDLRegisterClient(name = UISubtreeCullingScenario.NAME, group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UISubtreeCullingScenario implements UIScenario {
    static final String NAME = "ui_subtree_culling";
    private static final int SETTLE_FRAMES = 3;
    private static final float HIT_STEP = 6;
    private static final int ROWS = 60;
    private static final int ROW_HEIGHT = 12;
    private static final int MARK = 0xFFE04040;
    private static final int TICKS = 8;

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("rendering", "visual")
                .defaultSettleMs(0)
                .defaultTimeoutMs(60_000)
                .scenarioTimeoutMs(15 * 60_000);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("ticks", UISubtreeCullingScenario::compareTicks);
        scene(s, "tree", UIRenderBenchScenario::treeScene, ctx -> scroll(ctx, "bench_tree_scroller", 0.5f));
        scene(s, "list", UIRenderBenchScenario::listScene, ctx -> {});
        scene(s, "editor", UIRenderBenchScenario::editorScene, UIRenderBenchScenario::showDesign);
        scene(s, "graph", UIRenderBenchScenario::graphScene, ctx -> {});
        scene(s, "widgets", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MODERN), ctx -> {});
        scene(s, "transforms", UIFrameEquivalence::transformScene, ctx -> {});
        scene(s, "layers", UIFrameEquivalence::layerScene, ctx -> {});

        s.group("escape", g -> {
            g.openModularUI("escape", UISubtreeCullingScenario::escapeScene)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .step("opaque backdrop", UIFrameEquivalence::opaqueBackdrop)
                    .frames(10);
            compare(g, "escape");
            // drawn in view first, so a box passed over later keeps the culled state it was last drawn with
            for (var mode : new UISubtreeCulling.Mode[]{UISubtreeCulling.Mode.OFF, UISubtreeCulling.Mode.ON}) {
                g.step("skipping " + mode + ", scrolled to the top", ctx -> {
                            UISubtreeCulling.setOverride(mode);
                            scroll(ctx, "escape_scroller", 0);
                        })
                        .frames(SETTLE_FRAMES)
                        .step("row 10 in view, skipping " + mode, ctx -> expectCulled(ctx, false))
                        .step("scroll row 10 out of view", ctx -> scroll(ctx, "escape_scroller", 1))
                        .frames(SETTLE_FRAMES)
                        .step("row 10 out of view, skipping " + mode, ctx -> expectCulled(ctx, true));
            }
            g.step("default skipping, scrolled to the top", ctx -> {
                UISubtreeCulling.setOverride(null);
                scroll(ctx, "escape_scroller", 0);
            }).frames(SETTLE_FRAMES);
            change(g, "margin", ctx -> escaper(ctx, 20)
                    .layout(layout -> layout.marginTop(-(20 - 5) * ROW_HEIGHT)));
            change(g, "transform", ctx -> escaper(ctx, 22)
                    .style(style -> style.transform2D(new Transform2D().translate(0, -(22 - 6) * ROW_HEIGHT))));
            // the row's content already reaches further, so its layout stays as it was
            change(g, "new_child", ctx -> row(ctx, 24).addChild(mark(0, -(24 - 8) * ROW_HEIGHT)));
            change(g, "display", ctx -> escaper(ctx, 26).setDisplay(true));
            change(g, "remove", ctx -> escaper(ctx, 30).removeSelf());
            change(g, "late_renderer", ctx -> PaintsLate.paint());
            change(g, "scroll_bottom", ctx -> scroll(ctx, "escape_scroller", 1));
            change(g, "grow", ctx -> escaper(ctx, 10).layout(layout -> layout.height(600)));
            change(g, "scroll_middle", ctx -> scroll(ctx, "escape_scroller", 0.5f));
            g.closeScreen();
        });

        s.group("component examples", g -> {
            g.openScreenTest("component_examples")
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .awaitElement("#right_container")
                    .step("opaque backdrop", UIFrameEquivalence::opaqueBackdrop);
            for (var example : UIFrameEquivalence.EXAMPLES) {
                g.step("show " + example, ctx -> ctx.el("#example-" + example).as(Toggle.class).setValue(true, true))
                        .frames(10);
                compare(g, "example_" + example);
            }
            g.closeScreen();
        });

        s.teardown("default culling and live clock", ctx -> {
            UISubtreeCulling.setOverride(null);
            thawClock();
        });
    }

    private static void scene(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory,
                              Consumer<TestContext> setup) {
        s.group(name, g -> {
            g.openModularUI(name, factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(5)
                    .step("set up " + name, setup)
                    .step("opaque backdrop", UIFrameEquivalence::opaqueBackdrop)
                    .frames(30);
            compare(g, name);
            g.closeScreen();
        });
    }

    /** Changes the scene while skipping is on, so the bounds it changed are cached, then compares. */
    private static void change(ScenarioBuilder g, String name, Consumer<TestContext> change) {
        g.step("skipping on before " + name, ctx -> UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON))
                .frames(SETTLE_FRAMES)
                .step(name, change)
                .frames(SETTLE_FRAMES);
        compare(g, "escape_" + name);
    }

    private static void compare(ScenarioBuilder g, String name) {
        String off1 = name + "_off1", on1 = name + "_on1", off2 = name + "_off2";
        g.step(name + ": walk everything", ctx -> {
                    freezeClock();
                    UISubtreeCulling.setOverride(UISubtreeCulling.Mode.OFF);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": capture full walk", ctx -> ctx.put(off1, grab()))
                .step(name + ": skip culled subtrees", ctx -> UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON))
                .frames(SETTLE_FRAMES)
                .step(name + ": capture with skipping", ctx -> ctx.put(on1, grab()))
                .step(name + ": walk everything again", ctx -> UISubtreeCulling.setOverride(UISubtreeCulling.Mode.OFF))
                .frames(SETTLE_FRAMES)
                .step(name + ": capture full walk again", ctx -> ctx.put(off2, grab()))
                .step(name + ": skip again", ctx -> UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON))
                .frames(SETTLE_FRAMES)
                .step(name + ": frames with skipping equal full walks", ctx -> {
                    int[] a1 = ctx.get(off1), b1 = ctx.get(on1), a2 = ctx.get(off2), b2 = grab();
                    try {
                        expectSame(ctx, NAME, name + "_still", a1, a2);
                        expectSame(ctx, NAME, name + "_first", a1, b1);
                        expectSame(ctx, NAME, name + "_second", a2, b2);
                        checkHits(ctx, name);
                    } finally {
                        ctx.state().remove(off1);
                        ctx.state().remove(on1);
                        ctx.state().remove(off2);
                    }
                    ctx.put(name + "_violations", UISubtreeCulling.violations());
                    UISubtreeCulling.setOverride(UISubtreeCulling.Mode.VERIFY);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": nothing drew inside a subtree that is skipped", ctx -> {
                    hitGrid(ctx);
                    int before = ctx.get(name + "_violations");
                    ctx.state().remove(name + "_violations");
                    UISubtreeCulling.setOverride(null);
                    thawClock();
                    ctx.check(name + ": no element drew or was hit inside a skipped subtree",
                            UISubtreeCulling.violations() == before, 0, UISubtreeCulling.violations() - before);
                });
    }

    private static void expectCulled(TestContext ctx, boolean culled) {
        var box = escaper(ctx, 10).isCulled();
        ctx.check("row 10's box culled: " + culled + ", skipping " + UISubtreeCulling.mode(), box == culled, culled, box);
    }

    private static void checkHits(TestContext ctx, String name) {
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.OFF);
        var walked = hitGrid(ctx);
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        var skipped = hitGrid(ctx);
        int differing = 0, hits = 0;
        String first = null;
        for (int i = 0; i < walked.length; i++) {
            if (walked[i] != null) hits++;
            if (walked[i] != skipped[i]) {
                differing++;
                if (first == null) first = "point " + i + ": " + walked[i] + " walked, " + skipped[i] + " skipping";
            }
        }
        if (first != null) ctx.log(name + ": " + first);
        ctx.check(name + ": hit tests agree at every point", differing == 0, 0, differing);
        ctx.check(name + ": the grid hit elements", hits > 0, "> 0", hits);
    }

    private static UIElement[] hitGrid(TestContext ctx) {
        var root = ctx.requireUI().ui.rootElement;
        float x0 = root.getPositionX(), y0 = root.getPositionY();
        int columns = (int) (root.getSizeWidth() / HIT_STEP), rows = (int) (root.getSizeHeight() / HIT_STEP);
        var result = new UIElement[columns * rows];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                // a third of the points sit exactly on the step grid, where boxes tend to start and end
                float x = x0 + column * HIT_STEP + (column % 3) * 0.5f;
                float y = y0 + row * HIT_STEP + (row % 3) * 0.5f;
                var hit = root.hitTest(x, y);
                result[row * columns + column] = hit == null ? null : hit.getA();
            }
        }
        return result;
    }

    private static void scroll(TestContext ctx, String key, float value) {
        ScrollerView scroller = ctx.get(key);
        scroller.verticalScroller.setValue(value, true);
    }

    // region ticks

    private static void compareTicks(TestContext ctx) {
        int before = UISubtreeCulling.violations();
        List<String> walked, skipped, verified;
        try {
            walked = tickTrace(UISubtreeCulling.Mode.OFF);
            skipped = tickTrace(UISubtreeCulling.Mode.ON);
            verified = tickTrace(UISubtreeCulling.Mode.VERIFY);
        } finally {
            UISubtreeCulling.setOverride(null);
        }
        ctx.log("ticks: " + walked);
        ctx.check("ticks: elements ticked", walked.size() > 2 * TICKS, "> " + 2 * TICKS, walked.size());
        ctx.check("ticks: skipping ticks the same elements in the same order", walked.equals(skipped), walked, skipped);
        ctx.check("ticks: verify mode ticks the same elements in the same order",
                walked.equals(verified), walked, verified);
        ctx.check("ticks: nothing had tick work inside a subtree that is skipped",
                UISubtreeCulling.violations() == before, 0, UISubtreeCulling.violations() - before);
    }

    private static List<String> tickTrace(UISubtreeCulling.Mode mode) {
        UISubtreeCulling.setOverride(mode);
        var tree = new TickTree();
        for (int tick = 1; tick <= TICKS; tick++) {
            tree.tick = tick;
            tree.between(tick);
            tree.trace.add("tick " + tick);
            tree.root.screenTick();
        }
        return tree.trace;
    }

    /**
     * Mostly subtrees in which nothing ticks, beside ones that tick from the start, and ones that start or stop
     * ticking between ticks, or during one before or after the walk reaches them.
     */
    private static final class TickTree {
        final List<String> trace = new ArrayList<>();
        final UIElement root = new UIElement();
        final UIElement quiet = new UIElement();
        final UIElement earlier = nested();
        final UIElement listening = listener("listening");
        final UIElement mover = listener("mover");
        final UIElement inactive = new UIElement();
        final UIElement later = nested();
        final UIElement spawn = new UIElement();
        final UIEventListener quietListener = e -> trace.add("quiet leaf");
        final UIEventListener earlierListener = e -> trace.add("earlier leaf");
        final UIEventListener laterListener = e -> trace.add("later leaf");
        int tick;
        @Nullable
        UIElement spawned;

        TickTree() {
            for (int i = 0; i < 30; i++) {
                var group = new UIElement();
                for (int j = 0; j < 4; j++) group.addChild(new UIElement());
                quiet.addChild(group);
            }
            listening.addEventListener(UIEvents.TICK, e -> trace.add("listening capture"), true);
            listening.addChild(mover);
            var overriding = new UIElement() {
                @Override
                public void screenTick() {
                    trace.add("overriding");
                    super.screenTick();
                }
            };
            inactive.setActive(false);
            inactive.addChild(listener("inactive"));
            var trigger = new UIElement();
            trigger.addEventListener(UIEvents.TICK, e -> duringTick());
            root.addChildren(quiet, earlier, listening, nested().addChild(overriding), inactive, trigger, later,
                    spawn);
        }

        void between(int tick) {
            switch (tick) {
                case 2 -> leaf(quiet, 10).addEventListener(UIEvents.TICK, quietListener);
                case 3 -> inactive.setActive(true);
                case 4 -> leaf(quiet, 10).removeEventListener(UIEvents.TICK, quietListener);
                case 5 -> leaf(quiet, 20).addChild(mover);
                case 6 -> inactive.setActive(false);
                case 7 -> listening.addChild(mover);
                default -> {}
            }
        }

        void duringTick() {
            trace.add("trigger");
            switch (tick) {
                case 2 -> leaf(later, 0).addEventListener(UIEvents.TICK, laterListener);
                case 3 -> spawn.addChild(spawned = listener("spawned"));
                case 4 -> leaf(earlier, 0).addEventListener(UIEvents.TICK, earlierListener);
                case 5 -> leaf(later, 0).removeEventListener(UIEvents.TICK, laterListener);
                case 6 -> spawn.removeChild(spawned);
                case 7 -> leaf(earlier, 0).removeEventListener(UIEvents.TICK, earlierListener);
                default -> {}
            }
        }

        UIElement listener(String name) {
            var element = new UIElement();
            element.addEventListener(UIEvents.TICK, e -> trace.add(name));
            return element;
        }

        static UIElement nested() {
            return new UIElement().addChild(new UIElement().addChild(new UIElement()));
        }

        static UIElement leaf(UIElement parent, int index) {
            var child = parent.getChildren().get(index);
            return child.getChildren().isEmpty() ? child : child.getChildren().get(child.getChildren().size() - 1);
        }
    }

    // endregion

    // region escape scene

    /**
     * Rows of a scroller, most of them out of view, some with a descendant that reaches into view anyway: placed
     * absolutely, pulled up by a negative margin, moved by a transform, raised by a z-index, or drawn or hit by
     * an element that paints or takes the cursor outside its own box; and below them, rows drawn under a tint.
     * Rows 20 to 30 hold the descendants the changes move, and row 32 one that is given a renderer later.
     */
    static ModularUI escapeScene(TestContext ctx) {
        PaintsOutside.register();
        PaintsLate.unpaint();
        TintsChildren.register();
        var scroller = new ScrollerView();
        scroller.layout(layout -> layout.width(220).height(160).marginAll(20));
        var rows = new UIElement[ROWS];
        for (int i = 0; i < ROWS; i++) {
            var row = new UIElement();
            row.layout(layout -> layout.height(ROW_HEIGHT).flexDirection(FlexDirection.ROW).gapAll(2));
            row.style(style -> style.backgroundTexture(new ColorRectTexture(0xFF303840)));
            row.addChild(new Label().setText("row " + i));
            rows[i] = row;
            scroller.addScrollViewChild(row);
        }
        rows[40].addChild(mark(-(40 - 2) * ROW_HEIGHT));
        rows[42].addChild(box(0xFF40E040).layout(layout -> layout.marginTop(-(42 - 3) * ROW_HEIGHT)));
        rows[44].addChild(box(0xFF4040E0)
                .style(style -> style.transform2D(new Transform2D().translate(0, -(44 - 4) * ROW_HEIGHT))));
        rows[46].addChild(box(0xFFE0E040).style(style -> style.zIndex(5)));
        rows[48].addChild(new PaintsOutside(-(48 - 7) * ROW_HEIGHT));
        rows[49].addChild(new HitsOutside(-(49 - 8) * ROW_HEIGHT));
        var clipped = rows[50];
        clipped.style(style -> style.clip(Clip.SCISSOR));
        clipped.addChild(mark(-(50 - 9) * ROW_HEIGHT));
        rows[52].style(style -> style.opacity(0.5f));
        rows[52].addChild(mark(-(52 - 10) * ROW_HEIGHT));
        rows[24].addChild(box(0xFF808080));
        // lies inside the scroller, so its child is drawn knowing that much, then clipped away by the box itself
        var clipper = box(0xFF606060).style(style -> style.clip(Clip.SCISSOR));
        clipper.addChild(mark(40, 0));
        rows[2].addChild(clipper);
        rows[54].style(style -> style.color(0xFFFFC0C0));

        escaper(ctx, rows, 10, box(0xFF40E0E0));
        escaper(ctx, rows, 20, box(0xFFE040E0));
        escaper(ctx, rows, 22, box(0xFFE08040));
        escaper(ctx, rows, 26, mark(-(26 - 10) * ROW_HEIGHT).setDisplay(false));
        escaper(ctx, rows, 30, mark(-(30 - 11) * ROW_HEIGHT));
        rows[32].addChild(new PaintsLate(-(32 - 9) * ROW_HEIGHT));
        var tinting = new TintsChildren();
        for (int i = 0; i < 3; i++) {
            tinting.addChild(new UIElement().layout(layout -> layout.height(ROW_HEIGHT)).addChild(box(0xFF40A040)));
        }
        scroller.addScrollViewChild(tinting);
        for (int i = 0; i < ROWS; i++) ctx.put("escape_row_" + i, rows[i]);
        ctx.put("escape_scroller", scroller);
        return UIRenderBenchScenario.themed(ctx, new UIElement().addChild(scroller));
    }

    private static void escaper(TestContext ctx, UIElement[] rows, int row, UIElement escaper) {
        rows[row].addChild(escaper);
        ctx.put("escaper_" + row, escaper);
    }

    private static UIElement escaper(TestContext ctx, int row) {
        return ctx.get("escaper_" + row);
    }

    private static UIElement row(TestContext ctx, int row) {
        return ctx.get("escape_row_" + row);
    }

    private static UIElement box(int color) {
        var box = new UIElement();
        box.layout(layout -> layout.width(16).height(8));
        box.style(style -> style.backgroundTexture(new ColorRectTexture(color)));
        return box;
    }

    private static UIElement mark(float top) {
        return mark(120, top);
    }

    private static UIElement mark(float left, float top) {
        return box(MARK).layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(left).top(top));
    }

    /** Takes the cursor over a box {@code offset} away from its own as well. */
    static class HitsOutside extends UIElement {
        private final int offset;

        HitsOutside(int offset) {
            this.offset = offset;
            layout(layout -> layout.width(16).height(8));
        }

        @Override
        public boolean isIntersectWithPoint(double localX, double localY) {
            return super.isIntersectWithPoint(localX, localY)
                    || isMouseOverRect(getPositionX() + 170, getPositionY() + offset, 16, 8, localX, localY);
        }
    }

    /** Draws its children under a tint of its own, through a renderer of its own. */
    static class TintsChildren extends UIElement {
        static void register() {
            UIElementRendererRegistry.register(TintsChildren.class, new UIElementRenderer<TintsChildren>() {
                @Override
                public void drawContents(TintsChildren element, IGUIContext context) {
                    context.setElementColor(0xFFA0FFA0);
                    var children = element.getSafeSortedChildren();
                    for (int i = children.length - 1; i >= 0; i--) {
                        children[i].drawInBackground(context);
                    }
                    context.resetElementColor();
                }
            });
        }
    }

    /** Draws a box {@code offset} away from its own, whether or not it is culled itself, through a renderer of its own. */
    static class PaintsOutside extends UIElement {
        private static final ColorRectTexture PAINT = new ColorRectTexture(0xFFFF80FF);
        private static final UIElementRenderer<PaintsOutside> RENDERER = new UIElementRenderer<PaintsOutside>() {
            @Override
            public void drawContents(PaintsOutside element, IGUIContext context) {
                UIElementRenderer.super.drawContents(element, context);
                context.drawTexture(PAINT, (int) element.getPositionX() + 150,
                        (int) element.getPositionY() + element.offset, 16, 8);
            }
        };
        private final int offset;

        PaintsOutside(int offset) {
            this.offset = offset;
            layout(layout -> layout.width(16).height(8));
        }

        static void register() {
            UIElementRendererRegistry.register(PaintsOutside.class, RENDERER);
        }
    }

    /** A {@link PaintsOutside} drawn as a plain element until {@link #paint()} gives it the renderer. */
    static class PaintsLate extends PaintsOutside {
        PaintsLate(int offset) {
            super(offset);
        }

        static void unpaint() {
            UIElementRendererRegistry.register(PaintsLate.class, new UIElementRenderer<PaintsLate>() {
            });
        }

        static void paint() {
            UIElementRendererRegistry.register(PaintsLate.class, PaintsOutside.RENDERER);
        }
    }
}
