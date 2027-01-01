package com.lowdragmc.lowdraglib2.test.uitest;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import java.util.ArrayList;
import java.util.List;

/** A field that is gone once its text is entered must not take the keys along: Ctrl+S right after it went nowhere. */
@LDLRegisterClient(name = "removed_focus", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class RemovedFocusScenario implements UIScenario {
    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("a field in a view", RemovedFocusScenario::ui)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#field")
                .step("type", ctx -> ctx.el("#field").as(TextField.class).focus())
                .key(InputConstants.KEY_RETURN)
                .step("it is gone", ctx -> ctx.check("gone", ctx.count("#field") == 0))
                .key(InputConstants.KEY_S, Keys.MOD_CONTROL)
                .step("the view it was in saves", ctx -> ctx.check("commands", ctx.get("commands").equals(List.of("save")), List.of("save"), ctx.get("commands")))
                .step("and has the focus", ctx -> ctx.check("focused", ctx.requireUI().getFocusedElement() == ctx.el("#view").element()))
                .step("move the view while it has the focus", ctx -> {
                    var view = ctx.el("#view").element();
                    var root = view.getParent();
                    root.removeChild(view);
                    root.addChild(view);
                })
                .key(InputConstants.KEY_S, Keys.MOD_CONTROL)
                .step("still its", ctx -> ctx.check("commands", ctx.get("commands").equals(List.of("save", "save")), 2, ctx.get("commands")))
                .step("remove the view", ctx -> ctx.el("#view").element().removeSelf())
                .key(InputConstants.KEY_S, Keys.MOD_CONTROL)
                .step("nobody is left", ctx -> ctx.check("no focus", ctx.requireUI().getFocusedElement() == null))
                .closeScreen();
    }

    private static ModularUI ui(TestContext ctx) {
        var commands = new ArrayList<String>();
        ctx.put("commands", commands);
        var root = new UIElement();
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        var view = new UIElement().setId("view").setFocusable(true);
        view.layout(layout -> layout.width(200).height(100));
        view.addEventListener(UIEvents.EXECUTE_COMMAND, event -> commands.add(event.command));
        var field = new TextField();
        field.setId("field");
        field.layout(layout -> layout.width(100).height(14));
        field.addEventListener(UIEvents.KEY_DOWN, event -> {
            if (event.keyCode == InputConstants.KEY_RETURN) field.removeSelf();
        });
        view.addChild(field);
        root.addChild(view);
        return new ModularUI(UI.of(root), ctx.player());
    }
}
