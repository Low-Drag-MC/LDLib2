package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.TextAreaConfigurator;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextArea;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.util.VariableDeclarationConfigurableHelper;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModelBase;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;

import java.util.List;

/** Translation keys in the description of a variable are shown translated, and are still keys once it is edited. */
@LDLRegisterClient(name = "graph_variable_description", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class GraphVariableDescriptionScenario implements UIScenario {
    private static final String VARIABLE = "variable";
    private static final String KEY = "graph.variable_description", OTHER_KEY = "graph.variable_name";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("graph", "ngt");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("the properties of a variable", ctx -> {
                    var variable = (VariableDeclarationModelBase) new TestGraph().graphModel.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
                    variable.setDescription(KEY + "\n" + OTHER_KEY);
                    ctx.put(VARIABLE, variable);
                    var group = new ConfiguratorGroup("properties", false);
                    VariableDeclarationConfigurableHelper.build(variable, null).buildConfigurator(group);
                    return new ModularUI(UI.of(group.layout(layout -> layout.width(200))), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .step("unfold the description", ctx -> ctx.query().type(ConfiguratorGroup.class).list()
                        .forEach(group -> group.as(ConfiguratorGroup.class).setCollapse(false)))
                .ticks(3)
                .step("the keys are translated", ctx -> shown(ctx, I18n.get(KEY), I18n.get(OTHER_KEY)))
                .step("change one line and add one", ctx -> area(ctx).setValue(new String[]{I18n.get(KEY), "fast", "more"}, true))
                .ticks(3)
                .step("the other one still is a key", ctx -> {
                    stored(ctx, KEY + "\nfast\nmore");
                    shown(ctx, I18n.get(KEY), "fast", "more");
                })
                .step("type words that happen to be keys", ctx -> area(ctx).setValue(new String[]{"value", "auto", ""}, true))
                .ticks(3)
                .step("they stay words", ctx -> {
                    ctx.require("there are such keys", Language.getInstance().has("value") && Language.getInstance().has("auto"));
                    stored(ctx, "value\nauto\n");
                    shown(ctx, "value", "auto", "");
                })
                .closeScreen();
    }

    private static TextArea area(TestContext ctx) {
        return ctx.query().type(TextAreaConfigurator.class).one().as(TextAreaConfigurator.class).textArea;
    }

    private static void shown(TestContext ctx, String... lines) {
        var is = List.of(area(ctx).getValue());
        ctx.check("shown", is.equals(List.of(lines)), List.of(lines), is);
    }

    private static void stored(TestContext ctx, String description) {
        var is = ctx.<VariableDeclarationModelBase>get(VARIABLE).getDescription();
        ctx.check("stored", is.equals(description), description, is);
    }
}
