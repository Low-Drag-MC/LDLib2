package com.lowdragmc.lowdraglib2.test.uitest;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.Popup;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.CurveCanvas;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.math.curve.ExplicitCubicBezierCurve2;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/** Esc closes a dialog once, takes back the key that a press on a curve has added, and never keeps a screen open for a typed number. */
@LDLRegisterClient(name = "escape", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class EscapeScenario implements UIScenario {
    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("dialog", "curve");
    }

    @Override
    public void define(ScenarioBuilder s) {
        var closed = new int[1];
        s.openModularUI("a field and a curve", ctx -> {
                    var segments = new ArrayList<>(List.of(new ExplicitCubicBezierCurve2(new Vector2f(0, 0.5f), new Vector2f(0.3f, 0.5f), new Vector2f(0.7f, 0.5f), new Vector2f(1, 0.5f))));
                    ctx.put("segments", segments);
                    var canvas = new CurveCanvas(() -> List.of(segments));
                    canvas.setId("canvas").layout(layout -> layout.width(200).height(100));
                    // or the screen would take the key
                    Popup.of(canvas, () -> { });
                    return new ModularUI(UI.of(new UIElement().layout(layout -> layout.widthPercent(100).heightPercent(100))
                            .addChildren(new TextField().setId("field").layout(layout -> layout.width(100)), canvas)), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .focus("#field")
                .step("a dialog", ctx -> {
                    closed[0] = 0;
                    Dialog.stringEditorDialog("title", "text", text -> true, text -> { })
                            .setOnClose(() -> closed[0]++).show(ctx.query("#field").one().element().getModularUI());
                })
                .waitUntil("it is open", ctx -> ctx.query().type(Dialog.class).count() == 1)
                .key(InputConstants.KEY_ESCAPE)
                .step("is closed", ctx -> {
                    ctx.check("gone", ctx.query().type(Dialog.class).count() == 0);
                    ctx.check("once", closed[0] == 1, 1, closed[0]);
                    ctx.check("the field has the focus again", ctx.query("#field").one().element().isFocused());
                })
                .step("press on the curve", ctx -> {
                    var at = ElementBounds.of(ctx.query("#canvas").one().element());
                    ctx.input().moveTo(at.centerX(), at.centerY());
                    ctx.input().mouseDown(at.centerX(), at.centerY(), Keys.MOUSE_LEFT);
                })
                .step("has added a key", ctx -> ctx.check("two segments", segments(ctx).size() == 2, 2, segments(ctx).size()))
                .step("drag it", ctx -> {
                    var at = ElementBounds.of(ctx.query("#canvas").one().element());
                    ctx.input().dragTo(at.centerX() + 20, at.centerY() - 20, Keys.MOUSE_LEFT);
                })
                .check("it has the focus", ctx -> ctx.query("#canvas").one().element().isFocused())
                .key(InputConstants.KEY_ESCAPE)
                .step("is gone again", ctx -> ctx.check("one segment", segments(ctx).size() == 1, 1, segments(ctx).size()))
                .step("let go", ctx -> {
                    var at = ElementBounds.of(ctx.query("#canvas").one().element());
                    ctx.input().mouseUp(at.centerX() + 20, at.centerY() - 20, Keys.MOUSE_LEFT);
                    ctx.check("still one", segments(ctx).size() == 1, 1, segments(ctx).size());
                })
                .closeScreen();

        var number = new TextField().setNumbersOnlyInt(0, 100);
        s.openModularUI("a screen that closes with Esc", ctx -> new ModularUI(UI.of(new UIElement()
                        .layout(layout -> layout.width(200).height(100))
                        .addChild(number.setText("5").setId("number").layout(layout -> layout.width(100)))), ctx.player()))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .typeInto("#number", "42")
                .key(InputConstants.KEY_ESCAPE)
                .frames(2)
                .check("is closed with the first press", ctx -> !(ctx.screen() instanceof ModularUIScreen))
                .checkEquals("what was typed stays", "42", ctx -> number.getText());
    }

    private static List<ExplicitCubicBezierCurve2> segments(TestContext ctx) {
        return ctx.get("segments");
    }
}
