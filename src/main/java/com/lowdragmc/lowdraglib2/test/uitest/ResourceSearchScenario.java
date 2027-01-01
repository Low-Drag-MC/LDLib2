package com.lowdragmc.lowdraglib2.test.uitest;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.editor.resource.BuiltinResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.ResourceInstance;
import com.lowdragmc.lowdraglib2.editor.resource.UIResource;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.resource.ResourceContainer;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UITemplate;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import java.util.List;

/** A search says which of the other pages have something of it, and Enter goes to the next of them. */
@LDLRegisterClient(name = "resource_search", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class ResourceSearchScenario implements UIScenario {
    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("editor", "resources");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("three pages", ctx -> {
                    var resources = new ResourceInstance<>(UIResource.INSTANCE);
                    ctx.put("first", page(resources, "first", "fire", "smoke"));
                    page(resources, "second", "water");
                    page(resources, "third", "campfire", "firework", "snow");
                    var editor = new TestEditor();
                    editor.setDisplay(false);
                    var container = new ResourceContainer<>(resources, editor);
                    return new ModularUI(UI.of(new UIElement().layout(layout -> layout.widthPercent(100).heightPercent(100)).addChildren(editor, container)), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .step("the first page", ctx -> container(ctx).selectProvider(ctx.get("first")))
                .step("no counts without a search", ctx -> counts(ctx, "", "", ""))
                .step("search", ctx -> search(ctx, "Fire"))
                .step("how many each has", ctx -> counts(ctx, "1", "", "2"))
                .step("Enter", ctx -> container(ctx).getSelectedProviderContainer().searchField.focus())
                .key(InputConstants.KEY_RETURN)
                .step("the third page", ctx -> {
                    ctx.check("is shown", page(ctx).equals("third"), "third", page(ctx));
                    ctx.check("with the same search", container(ctx).getSelectedProviderContainer().searchField.getText().equals("Fire"));
                    counts(ctx, "1", "", "2");
                })
                .key(InputConstants.KEY_RETURN)
                .step("and round again", ctx -> ctx.check("the first", page(ctx).equals("first"), "first", page(ctx)))
                .screenshot("search")
                .step("search for nothing", ctx -> search(ctx, ""))
                .step("no counts", ctx -> counts(ctx, "", "", ""))
                .closeScreen();
    }

    private static BuiltinResourceProvider<UITemplate> page(ResourceInstance<UITemplate> resources, String name, String... contents) {
        var provider = new BuiltinResourceProvider<>(name, resources);
        for (var content : contents) provider.addResource(provider.createSubPath(content), UITemplate.of(new UIElement()));
        resources.addBuiltinProvider(provider);
        return provider;
    }

    private static void search(TestContext ctx, String text) {
        container(ctx).getSelectedProviderContainer().searchField.setText(text, true);
    }

    private static String page(TestContext ctx) {
        return container(ctx).getSelectedProvider().getName();
    }

    private static void counts(TestContext ctx, String... expected) {
        var found = ctx.query().withClass(ResourceContainer.CLASS_MATCHES).list().stream()
                .map(label -> label.element().isDisplayed() ? label.as(Label.class).getText().getString() : "").toList();
        // the pages every resource has come before
        found = found.subList(found.size() - expected.length, found.size());
        ctx.check("the counts", found.equals(List.of(expected)), List.of(expected), found);
    }

    @SuppressWarnings("unchecked")
    private static ResourceContainer<UITemplate> container(TestContext ctx) {
        return ctx.query().type(ResourceContainer.class).where(element -> element.getFirstAncestorOfType(Editor.class) == null).one().as(ResourceContainer.class);
    }
}
