package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphPanel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.node.NodeTitleElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModel;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

import java.util.List;

/**
 * A variable's description shows on its nodes' titles as it is edited, and a graph panel collapsed or
 * expanded from code keeps its toggle in step, so the next click on it goes the right way.
 */
@LDLRegisterClient(name = "ngt_variable_description", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class NgtVariableDescriptionScenario implements UIScenario {

    private static final String VARIABLE = "variable";
    private static final List<String> DESCRIPTION = List.of("How fast it goes.", "In blocks per tick.");

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("graph", "ngt", "blackboard").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("a graph with a variable node", NgtVariableDescriptionScenario::graphUI)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#graph")
                .waitUntil("the variable's node is laid out", ctx -> ctx.count(".__node-element__") == 1)

                .group("the description shows on the node's title", g -> g
                        .check("not before there is one", ctx -> !titleTooltips(ctx).contains(DESCRIPTION.getFirst()))
                        .step("describe the variable", ctx -> variable(ctx).setDescription(String.join("\n", DESCRIPTION)))
                        .waitUntil("the title's tooltip has every line of it", ctx -> titleTooltips(ctx).containsAll(DESCRIPTION))
                        .check("after the variable's name", ctx -> {
                            var lines = titleTooltips(ctx);
                            ctx.log("title tooltip: %s".formatted(lines));
                            return lines.indexOf(DESCRIPTION.getFirst()) > 0;
                        })
                        .hover("the node's title", NgtVariableDescriptionScenario::title)
                        .settleMs(400)
                        .screenshot("01_description_tooltip")
                        .step("clear the description", ctx -> variable(ctx).setDescription(""))
                        .waitUntil("the tooltip drops it", ctx -> !titleTooltips(ctx).contains(DESCRIPTION.getFirst())))

                .group("a panel collapsed from code keeps its toggle in step", g -> g
                        .step("collapse a panel from code", ctx -> panel(ctx).setCollapsed(true))
                        .frames(2)
                        .check("the toggle shows it collapsed", ctx -> panel(ctx).isCollapsed() && panel(ctx).collapseToggle.isOn())
                        .click("its toggle", ctx -> panel(ctx).collapseToggle, Keys.MOUSE_LEFT)
                        .frames(2)
                        .check("one click expands it", ctx -> !panel(ctx).isCollapsed() && !panel(ctx).collapseToggle.isOn())
                        .click("its toggle again", ctx -> panel(ctx).collapseToggle, Keys.MOUSE_LEFT)
                        .frames(2)
                        .check("the next collapses it", ctx -> panel(ctx).isCollapsed() && panel(ctx).collapseToggle.isOn())
                        .step("expand it from code", ctx -> panel(ctx).setCollapsed(false))
                        .frames(2)
                        .check("the toggle follows", ctx -> !panel(ctx).isCollapsed() && !panel(ctx).collapseToggle.isOn()))

                .closeScreen();
    }

    private static ModularUI graphUI(TestContext ctx) {
        ScenarioPreferences.isolate(ctx, "ngt_variable_description");
        var root = new UIElement().setId("root");
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        var view = new GraphView();
        view.setId("graph");
        view.layout(layout -> layout.widthPercent(100).heightPercent(100));
        root.addChild(view);
        var graph = new TestGraph();
        var variable = (VariableDeclarationModel) graph.graphModel.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
        graph.graphModel.createVariableNode(variable, new Vector2f(), null, null);
        ctx.put(VARIABLE, variable);
        view.loadGraph(graph);
        return new ModularUI(UI.of(root), ctx.player());
    }

    private static VariableDeclarationModel variable(TestContext ctx) {
        return ctx.get(VARIABLE);
    }

    private static GraphPanel panel(TestContext ctx) {
        return ctx.query().type(GraphPanel.class).list().getFirst().as(GraphPanel.class);
    }

    private static UIElement title(TestContext ctx) {
        var title = findTitle(ctx.query().type(NodeTitleElement.class).one().as(NodeTitleElement.class));
        if (title == null) throw new IllegalStateException("the node has no title label");
        return title;
    }

    @Nullable
    private static UIElement findTitle(UIElement element) {
        if (element.hasClass("__node-title__")) return element;
        for (var child : element.getChildren()) {
            var found = findTitle(child);
            if (found != null) return found;
        }
        return null;
    }

    private static List<String> titleTooltips(TestContext ctx) {
        return title(ctx).getStyle().tooltips().asList().stream().map(Component::getString).toList();
    }
}
