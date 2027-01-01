package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.style.*;

import java.util.List;
import java.util.function.Consumer;

/**
 * Floats, balanced wrapping, safe alignment, static positions and the unnamed cells of grid areas, each once from a
 * stylesheet and once from code. The expected rectangles are what Chrome gives for the same styles.
 */
@LDLRegisterClient(name = "layout_features", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class LayoutFeaturesScenario implements UIScenario {
    private static final String LSS = """
            .floats { display: block; }
            .floats .left { float: left; }
            .floats .right { float: right; }
            .floats .cleared { clear: both; }
            .balance { flex-direction: row; flex-wrap: balance; }
            .three-lines { flex-direction: row; flex-wrap: balance; flex-line-count: 3; }
            .safe { justify-content: safe center; align-items: safe-end; }
            .static > * { position: static; left: 10; top: 10; }
            .areas { display: grid; grid-template-areas: "a . ." ". . ."; grid-auto-columns: 20; grid-auto-rows: 10; }
            .areas .a { grid-row: a; grid-column: a; }
            .areas .last { grid-row: 2; grid-column: -2; }
            """;

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(30).tags("layout", "style").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("styled by a stylesheet", ctx -> new ModularUI(UI.of(root(false), Stylesheet.parse(LSS))))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#areas")
                .step("laid out as the stylesheet says", LayoutFeaturesScenario::expectLayout)
                .screenshot("stylesheet")
                .step("taking a float back", ctx -> {
                    element(ctx, "floats").getChildren().getFirst().removeClass("left");
                    element(ctx, "balance").removeClass("balance");
                })
                .frames(2)
                .step("lays the others out again", ctx -> {
                    expect(ctx, "floats", 1, 0, 0, 30, 20);
                    expect(ctx, "floats", 3, 0, 20, 80, 15);
                    expect(ctx, "balance", 3, 0, 10, 30, 5);
                })
                .closeScreen()

                .openModularUI("styled by code", ctx -> new ModularUI(UI.of(root(true))))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#areas")
                .step("laid out the same way", LayoutFeaturesScenario::expectLayout)
                .closeScreen();
    }

    private static void expectLayout(TestContext ctx) {
        expect(ctx, "floats", 1, 0, 0, 30, 20);
        expect(ctx, "floats", 2, 80, 0, 20, 10);
        expect(ctx, "floats", 3, 30, 0, 50, 15);
        expect(ctx, "floats", 4, 0, 20, 100, 5);

        expect(ctx, "balance", 2, 30, 0, 30, 5);
        expect(ctx, "balance", 3, 0, 5, 30, 5);
        expect(ctx, "balance", 4, 30, 5, 30, 5);
        expect(ctx, "three-lines", 3, 0, 5, 30, 5);
        expect(ctx, "three-lines", 4, 0, 10, 30, 5);

        expect(ctx, "safe", 1, 0, 0, 140, 60);
        expect(ctx, "static", 1, 0, 0, 20, 20);

        expect(ctx, "areas", 1, 0, 0, 20, 10);
        expect(ctx, "areas", 2, 40, 10, 20, 10);
    }

    private static void expect(TestContext ctx, String parent, int child, float x, float y, float width, float height) {
        var box = element(ctx, parent);
        var element = box.getChildren().get(child - 1);
        var actual = List.of(element.getPositionX() - box.getPositionX(), element.getPositionY() - box.getPositionY(),
                element.getSizeWidth(), element.getSizeHeight());
        var expected = List.of(x, y, width, height);
        ctx.check("child %d of %s".formatted(child, parent), expected.equals(actual), expected, actual);
    }

    private static UIElement element(TestContext ctx, String id) {
        return ctx.el("#" + id).element();
    }

    private static UIElement root(boolean byCode) {
        var root = new UIElement();
        root.layout(layout -> layout.widthPercent(100).heightPercent(100).paddingAll(10).gapAll(10));
        return root.addChildren(
                box(byCode, "floats", 0, box -> box.layout(layout -> layout.display(TaffyDisplay.BLOCK)),
                        child("left", 30, 20, byCode, child -> child.layout(layout -> layout.setFloat(TaffyFloat.LEFT))),
                        child("right", 20, 10, byCode, child -> child.layout(layout -> layout.setFloat(TaffyFloat.RIGHT))),
                        child("body", 0, 15, byCode, child -> {}),
                        child("cleared", 0, 5, byCode, child -> child.layout(layout -> layout.clear(Clear.BOTH)))),
                box(byCode, "balance", 0, box -> box.layout(layout -> layout.flexDirection(FlexDirection.ROW)
                        .flexWrap(FlexWrap.BALANCE)), items()),
                box(byCode, "three-lines", 0, box -> box.layout(layout -> layout.flexDirection(FlexDirection.ROW)
                        .flexWrap(FlexWrap.BALANCE).flexLineCount(3)), items()),
                box(byCode, "safe", 40, box -> box.layout(layout -> layout.justifyContent(AlignContent.SAFE_CENTER)
                        .alignItems(AlignItems.SAFE_END)), child("item", 140, 60, false, child -> {})),
                box(byCode, "static", 0, box -> {}, child("item", 20, 20, byCode, child -> child.layout(layout -> layout
                        .positionType(TaffyPosition.STATIC).left(10).top(10)))),
                box(byCode, "areas", 0, box -> box.layout(layout -> layout.display(TaffyDisplay.GRID)
                                .gridTemplateAreas("\"a . .\" \". . .\"").gridAutoColumns("20").gridAutoRows("10")),
                        child("a", 0, 0, byCode, child -> child.layout(layout -> layout.gridRow("a").gridColumn("a"))),
                        child("last", 0, 0, byCode, child -> child.layout(layout -> layout.gridRow("2").gridColumn("-2")))));
    }

    private static UIElement[] items() {
        var items = new UIElement[4];
        for (var i = 0; i < items.length; i++) {
            items[i] = child("item", 30, 5, false, child -> {});
        }
        return items;
    }

    private static UIElement box(boolean byCode, String name, float height, Consumer<UIElement> style, UIElement... children) {
        var box = child(name, 100, height, byCode, style).setId(name);
        return box.style(boxStyle -> boxStyle.background(ColorPattern.DARK_GRAY.rectTexture())).addChildren(children);
    }

    /** With its style from code or else with a class of that name; a size of 0 is left to the layout. */
    private static UIElement child(String name, float width, float height, boolean byCode, Consumer<UIElement> style) {
        var element = new UIElement();
        element.layout(layout -> {
            if (width > 0) layout.width(width);
            if (height > 0) layout.height(height);
        });
        element.style(childStyle -> childStyle.background(ColorPattern.BLUE.borderTexture(-1)));
        if (byCode) {
            style.accept(element);
        } else {
            element.addClass(name);
        }
        return element;
    }
}
