package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.DialogSizeStore;
import com.lowdragmc.lowdraglib2.gui.ui.elements.PopupFrame;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;

import java.util.List;
import java.util.Locale;

/** What opens on top of a UI, where the focus moves in ways that are easily missed; and number fields of other languages. */
@LDLRegisterClient(name = "popup_focus", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class PopupFocusScenario implements UIScenario {
    /** Sizes are kept between runs. */
    private static final String FRAME = "uitest_popup_focus_" + System.currentTimeMillis();

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("popup");
    }

    @Override
    public void define(ScenarioBuilder s) {
        var lost = new int[1];
        var closed = new int[1];
        var confirmed = new int[1];
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var at = new float[2];
        s.openModularUI("fields", ctx -> {
                    var scope = box("scope", 40);
                    scope.setEnforceFocus(event -> {
                        lost[0]++;
                        scope.focus();
                    });
                    var selector = new Selector<String>().setCandidates(List.of("a", "b", "c"));
                    selector.setId("selector").layout(layout -> layout.width(80));
                    var root = new UIElement().layout(layout -> layout.widthPercent(100).heightPercent(100).gapAll(4).paddingAll(4))
                            .addChildren(scope, box("elsewhere", 40), selector);
                    return new ModularUI(UI.of(root), ctx.player());
                })
                .teardown("give the language back", ctx -> Locale.setDefault(Locale.Category.FORMAT, locale))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .step("a scope that takes the focus back is asked every time", ctx -> {
                    find(ctx, "scope").focus();
                    for (int i = 1; i <= 3; i++) {
                        find(ctx, "elsewhere").focus();
                        ctx.check("asked", lost[0] == i, i, lost[0]);
                        ctx.check("has the focus", find(ctx, "scope").isFocused());
                    }
                    find(ctx, "scope").removeSelf();
                })

                .step("open a short list for the first time", ctx -> selector(ctx).show())
                .step("its hidden filter is left alone", ctx -> ctx.check("the list has the focus", selector(ctx).dialog.isFocused()))
                .step("close it", ctx -> selector(ctx).hide())
                .step("make it long", ctx -> selector(ctx).setCandidates(List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m")))
                .step("open it again", ctx -> selector(ctx).show())
                .step("it is typed into", ctx -> ctx.check("the filter has the focus", selector(ctx).filterField.isFocused()))
                .step("close it", ctx -> selector(ctx).hide())

                .step("remove a dialog without closing it", ctx -> {
                    find(ctx, "elsewhere").focus();
                    var dialog = Dialog.showNotification("a", "b", null).setOnClose(() -> closed[0]++);
                    dialog.show(ctx.requireUI());
                    dialog.setId("dialog");
                })
                .hoverAt("the corner", ctx -> new float[]{1, 1})
                .step("it is gone", ctx -> {
                    ctx.query().type(Dialog.class).one().element().removeSelf();
                    ctx.check("it was not closed", closed[0] == 0, 0, closed[0]);
                    ctx.check("the focus is back", find(ctx, "elsewhere").isFocused());
                })

                .step("ask something", ctx -> Dialog.showCheckBox("a", "b", yes -> confirmed[0] += yes ? 1 : 0).show(ctx.requireUI()))
                .key(Keys.ENTER)
                .step("enter says yes", ctx -> {
                    ctx.check("confirmed", confirmed[0] == 1, 1, confirmed[0]);
                    ctx.check("closed", ctx.query().type(Dialog.class).list().isEmpty());
                })
                .step("ask before something is lost", ctx -> Dialog.showCheckBox("a", "b", yes -> confirmed[0] += yes ? 1 : 0)
                        .setConfirmOnEnter(false).show(ctx.requireUI()))
                .key(Keys.ENTER)
                .step("enter does nothing", ctx -> {
                    ctx.check("not confirmed", confirmed[0] == 1, 1, confirmed[0]);
                    ctx.check("still asking", ctx.query().type(Dialog.class).count() == 1);
                })
                .key(Keys.ESCAPE)
                .check("escape closes it", ctx -> ctx.query().type(Dialog.class).list().isEmpty())

                .step("open a popup with a frame", ctx -> {
                    var popup = new UIElement();
                    popup.setId("framed").setFocusable(true);
                    var frame = new PopupFrame(popup, FRAME, "title", 40, 40, false);
                    frame.closeOnBlur(() -> false, popup::removeSelf);
                    frame.open(ctx.requireUI().ui.rootElement, find(ctx, "elsewhere"), 90, 70);
                    popup.focus();
                })
                .ticks(2)
                .step("hold its corner", ctx -> {
                    var bounds = ElementBounds.of(find(ctx, "framed"));
                    at[0] = bounds.right() - 1;
                    at[1] = bounds.bottom() - 1;
                    ctx.input().moveTo(at[0], at[1]);
                    ctx.input().mouseDown(at[0], at[1], Keys.MOUSE_LEFT);
                })
                .step("nudge it", ctx -> ctx.input().dragTo(at[0] + 5, at[1] + 5, Keys.MOUSE_LEFT))
                .step("make it larger", ctx -> ctx.input().dragTo(at[0] + 20, at[1] + 10, Keys.MOUSE_LEFT))
                .check("it is", ctx -> find(ctx, "framed").getSizeWidth() > 100)
                .key(Keys.ESCAPE)
                .step("let go", ctx -> {
                    ctx.check("closed", ctx.query().withId("framed").list().isEmpty());
                    ctx.input().mouseUp(at[0] + 20, at[1] + 10, Keys.MOUSE_LEFT);
                    ctx.check("no size is remembered of what is gone", DialogSizeStore.get(FRAME) == null, null, DialogSizeStore.get(FRAME));
                })

                .step("a whole number in the digits of another language", ctx -> {
                    Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("fa"));
                    var field = new TextField().setNumbersOnlyInt(0, 20);
                    field.setText("5");
                    field.setId("number").layout(layout -> layout.width(60));
                    ctx.requireUI().ui.rootElement.addChild(field);
                })
                .ticks(2)
                .step("turn the wheel", ctx -> {
                    var bounds = ElementBounds.of(find(ctx, "number"));
                    ctx.log("shown as " + number(ctx).getRawText());
                    ctx.require("other digits", !"5".equals(number(ctx).getRawText()));
                    number(ctx).focus();
                    ctx.input().moveTo(bounds.centerX(), bounds.centerY());
                    ctx.input().scroll(bounds.centerX(), bounds.centerY(), 1);
                })
                .checkEquals("one more", 6, ctx -> Integer.parseInt(number(ctx).getText()))
                .closeScreen();
    }

    private static UIElement box(String id, float size) {
        return new UIElement().setId(id).setFocusable(true).layout(layout -> layout.width(size).height(12));
    }

    private static UIElement find(TestContext ctx, String id) {
        return ctx.query().withId(id).one().element();
    }

    private static TextField number(TestContext ctx) {
        return (TextField) find(ctx, "number");
    }

    @SuppressWarnings("unchecked")
    private static Selector<String> selector(TestContext ctx) {
        return (Selector<String>) find(ctx, "selector");
    }
}
