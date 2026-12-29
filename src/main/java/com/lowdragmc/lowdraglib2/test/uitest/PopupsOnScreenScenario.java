package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.stream.IntStream;

/** Menus and dropdowns with more entries than fit: they stay on the screen, and every entry can be reached. */
@LDLRegisterClient(name = "popups_on_screen", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class PopupsOnScreenScenario implements UIScenario {
    private static final int MANY = 90;

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(30).guiScale(4).tags("menu", "selector");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("editor", ctx -> new ModularUI(UI.of(new TestEditor()), ctx.player()))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the editor has laid out", ctx -> editor(ctx).centerWindow.getSizeWidth() > 0);
        menus(s);
        dropdown(s);
        s.closeScreen();
    }

    private static void menus(ScenarioBuilder s) {
        s.step("open a long menu in the corner", ctx -> {
                    var menu = TreeBuilder.Menu.start().branch("first", first -> entries(ctx, first, "inner "));
                    entries(ctx, menu, "entry ");
                    editor(ctx).openMenu(width(ctx) - 20, height(ctx) - 20, menu);
                })
                .frames(5)
                .screenshot("menu")
                .step("it is on the screen", PopupsOnScreenScenario::onScreen)
                .step("point at the first", ctx -> point(ctx, "first")).frames(5)
                .screenshot("submenu")
                .step("both are on the screen", ctx -> {
                    onScreen(ctx);
                    ctx.check("two menus", menus(ctx).size() == 2, 2, menus(ctx).size());
                    ElementBounds a = ElementBounds.of(menus(ctx).getFirst()), b = ElementBounds.of(menus(ctx).getLast());
                    ctx.check("side by side", b.right() <= a.x() + 3 || b.x() >= a.right() - 3, a, b);
                })
                .key(Keys.ESCAPE).frames(3)
                .check("Esc closes one after the other", ctx -> menus(ctx).size() == 1)
                .step("back to the entries", ctx -> point(ctx, "entry 3")).frames(3)
                .step("turn the wheel", ctx -> {
                    var at = ElementBounds.of(menus(ctx).getLast());
                    for (int i = 0; i < MANY + 5; i++) ctx.input().scroll(at.centerX(), at.centerY(), -1);
                })
                .frames(3)
                .screenshot("menu at its end")
                .step("click the last", ctx -> {
                    onScreen(ctx);
                    var at = ElementBounds.of(entry(ctx, "entry " + (MANY - 1)));
                    ctx.input().moveTo(at.centerX(), at.centerY());
                    ctx.input().mouseDown(at.centerX(), at.centerY(), Keys.MOUSE_LEFT);
                    ctx.input().mouseUp(at.centerX(), at.centerY(), Keys.MOUSE_LEFT);
                })
                .frames(3)
                .check("it was picked", ctx -> ("entry " + (MANY - 1)).equals(ctx.get("picked")))
                .check("and the menu is gone", ctx -> menus(ctx).isEmpty());
    }

    private static void dropdown(ScenarioBuilder s) {
        s.step("a choice at the lower edge", ctx -> {
                    var selector = new Selector<String>().setCandidates(IntStream.range(0, MANY).mapToObj(i -> "choice " + i).toList());
                    selector.setSelected("choice 40");
                    selector.layout(layout -> {
                        layout.positionType(TaffyPosition.ABSOLUTE);
                        layout.left(40);
                        layout.top(height(ctx) - 30);
                        layout.width(90);
                    }).style(style -> style.zIndex(50));
                    editor(ctx).addChild(selector);
                    ctx.put("selector", selector);
                })
                .frames(3)
                .click("the choice", ctx -> ctx.<Selector<String>>get("selector"), 0).frames(5)
                .screenshot("choice")
                .step("the list is on the screen and beside it", ctx -> {
                    ElementBounds list = ElementBounds.of(selector(ctx).dialog), field = ElementBounds.of(selector(ctx));
                    onScreen(ctx, list);
                    ctx.check("beside", list.bottom() <= field.y() + 1 || list.y() >= field.bottom() - 1, field, list);
                    ElementBounds row = ElementBounds.of(entry(ctx, "choice 40", selector(ctx).dialog)), view = ElementBounds.of(selector(ctx).scrollerView.viewPort);
                    ctx.check("the value is in view", row.y() >= view.y() - 1 && row.bottom() <= view.bottom() + 1, view, row);
                })
                .type("89").frames(3)
                .key(Keys.ENTER).frames(3)
                .step("picked by typing", ctx -> ctx.check("the value", "choice 89".equals(selector(ctx).getValue()), "choice 89", selector(ctx).getValue()))
                .check("closed", ctx -> selector(ctx).dialog.getParent() == null)
                .click("the choice", ctx -> ctx.<Selector<String>>get("selector"), 0).frames(5)
                .clickAt("beside it", ctx -> new float[]{width(ctx) - 60, 60}, 0).frames(3)
                .check("a click beside it closes it", ctx -> selector(ctx).dialog.getParent() == null);
    }

    private static void entries(TestContext ctx, TreeBuilder.Menu menu, String name) {
        IntStream.range(0, MANY).forEach(i -> menu.leaf(name + i, () -> ctx.put("picked", name + i)));
    }

    private static TestEditor editor(TestContext ctx) {
        return ctx.query().type(TestEditor.class).one().as(TestEditor.class);
    }

    private static Selector<String> selector(TestContext ctx) {
        return ctx.get("selector");
    }

    private static List<UIElement> menus(TestContext ctx) {
        return ctx.query().type(Menu.class).visible().list().stream().map(found -> found.element()).toList();
    }

    private static UIElement entry(TestContext ctx, String text) {
        return entry(ctx, text, menus(ctx).getLast());
    }

    private static UIElement entry(TestContext ctx, String text, UIElement around) {
        var found = around.selfAndAllChildren().filter(child -> child instanceof TextElement label && label.getText().getString().equals(text)).toList();
        ctx.require("there is " + text, !found.isEmpty());
        return found.getFirst();
    }

    private static void point(TestContext ctx, String text) {
        var at = ElementBounds.of(entry(ctx, text));
        ctx.input().moveTo(at.centerX(), at.centerY());
    }

    private static void onScreen(TestContext ctx) {
        menus(ctx).forEach(menu -> onScreen(ctx, ElementBounds.of(menu)));
    }

    private static void onScreen(TestContext ctx, ElementBounds at) {
        ctx.check("on the screen", at.x() >= -0.5f && at.y() >= -0.5f && at.right() <= width(ctx) + 0.5f && at.bottom() <= height(ctx) + 0.5f,
                width(ctx) + "x" + height(ctx), at);
    }

    private static int width(TestContext ctx) {
        return (int) ctx.requireUI().getScreenWidth();
    }

    private static int height(TestContext ctx) {
        return (int) ctx.requireUI().getScreenHeight();
    }
}
