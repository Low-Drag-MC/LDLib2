package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.style.FlexDirection;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The hovered element and its ancestors, and no others, have the {@code __hovered__} class, wherever the mouse
 * goes and whatever leaves the tree under it. Rules that look at a hovered ancestor follow.
 */
@LDLRegisterClient(name = "hovered_class", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class HoveredClassScenario implements UIScenario {
    private static final String EVENTS = "hover_events";
    private static final String ICON = "hover_icon";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(30).tags("style").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("two rows", ctx -> new ModularUI(UI.of(root(ctx),
                        Stylesheet.parse(".row:hover .icon { z-index: 5; } .odd { z-index: 1; } .odd.row { z-index: 2; }"))))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#icon_b")

                .hover("#icon_a")
                .frames(2)
                .step("over the icon of the first row", ctx -> {
                    expectHovered(ctx, "root", "row_a", "cell_a", "icon_a");
                    expectZ(ctx, "icon_a", 5);
                    expectZ(ctx, "icon_b", null);
                    ctx.<List<String>>get(EVENTS).clear();
                })

                .hover("#icon_b")
                .frames(2)
                .step("over the icon of the other row", ctx -> {
                    expectHovered(ctx, "root", "row_b", "cell_b", "icon_b");
                    expectZ(ctx, "icon_a", null);
                    expectZ(ctx, "icon_b", 5);
                    expectEvents(ctx, "leave icon_a", "enter icon_b");
                })

                // its icon takes up only the left end
                .hover("#row_b")
                .frames(2)
                .step("over that row itself", ctx -> {
                    expectHovered(ctx, "root", "row_b");
                    expectZ(ctx, "icon_b", 5);
                    expectEvents(ctx, "leave icon_b", "enter row_b");
                })

                .hover("#icon_b")
                .frames(2)
                .step("take out the hovered icon", ctx -> {
                    expectEvents(ctx, "leave row_b", "enter icon_b");
                    var icon = element(ctx, "icon_b");
                    ctx.put(ICON, icon);
                    icon.removeSelf();
                })
                .frames(2)
                .step("the icon taken out is not hovered", ctx -> {
                    expectHovered(ctx, "root", "row_b");
                    ctx.check("the class went with it", !ctx.<UIElement>get(ICON).hasClass("__hovered__"));
                })
                .step("put it in the other row", ctx -> element(ctx, "cell_a").addChild(ctx.<UIElement>get(ICON)))
                .frames(2)
                .step("it follows its new row", ctx -> {
                    expectHovered(ctx, "root", "row_b");
                    expectZ(ctx, "icon_b", null);
                })
                .hover("#icon_b")
                .frames(2)
                .step("hovered there", ctx -> {
                    expectHovered(ctx, "root", "row_a", "cell_a", "icon_b");
                    expectZ(ctx, "icon_a", 5);
                    expectZ(ctx, "icon_b", 5);
                })

                .step("a style listener that changes its element's class for ever", ctx -> {
                    var row = element(ctx, "row_b");
                    row.addEventListener(UIEvents.STYLE_CHANGED, event -> {
                        if (row.hasClass("row")) row.removeClass("row");
                        else row.addClass("row");
                    });
                    row.addClass("odd");
                })
                .frames(2)
                .step("does not hold the game up", ctx -> ctx.check("a frame was drawn", true))
                .closeScreen();
    }

    private static UIElement root(TestContext ctx) {
        ctx.put(EVENTS, new ArrayList<String>());
        var root = named(ctx, "root");
        root.layout(layout -> layout.widthPercent(100).heightPercent(100).paddingAll(10).gapAll(10));
        for (var name : List.of("a", "b")) {
            var icon = named(ctx, "icon_" + name).addClass("icon");
            icon.layout(layout -> layout.width(20).height(20));
            var cell = named(ctx, "cell_" + name).addChild(icon);
            cell.layout(layout -> layout.height(20).flexDirection(FlexDirection.ROW));
            var row = named(ctx, "row_" + name).addClass("row").addChild(cell);
            row.layout(layout -> layout.width(160).height(20).flexDirection(FlexDirection.ROW));
            root.addChild(row);
        }
        return root;
    }

    private static UIElement named(TestContext ctx, String id) {
        var element = new UIElement().setId(id);
        element.addEventListener(UIEvents.MOUSE_ENTER, event -> ctx.<List<String>>get(EVENTS).add("enter " + id));
        element.addEventListener(UIEvents.MOUSE_LEAVE, event -> ctx.<List<String>>get(EVENTS).add("leave " + id));
        return element;
    }

    private static UIElement element(TestContext ctx, String id) {
        return Objects.requireNonNull(ctx.requireUI().getElementById(id), id);
    }

    private static void expectHovered(TestContext ctx, String... ids) {
        var hovered = ctx.requireUI().ui.rootElement.selfAndAllChildren()
                .filter(element -> element.hasClass("__hovered__")).map(UIElement::getId).toList();
        ctx.check("the hovered elements", hovered.equals(List.of(ids)), List.of(ids), hovered);
    }

    private static void expectZ(TestContext ctx, String id, Integer expected) {
        var actual = element(ctx, id).getStyleBag().getComputed(PropertyRegistry.Z_INDEX);
        ctx.check(id + "'s z-index", Objects.equals(actual, expected), expected, actual);
    }

    private static void expectEvents(TestContext ctx, String... expected) {
        var events = ctx.<List<String>>get(EVENTS);
        ctx.check("the enter and leave events", events.equals(List.of(expected)), List.of(expected), List.copyOf(events));
        events.clear();
    }
}
