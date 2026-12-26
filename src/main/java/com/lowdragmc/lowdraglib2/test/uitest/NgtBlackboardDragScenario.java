package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.configurator.ui.ArrayConfiguratorGroup;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphEditorView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.blackboard.BlackboardVariableProperty;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.group.IGroupItemModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.VariableNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModelBase;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import java.util.List;

/**
 * Dragging blackboard rows of a graph docked in an editor: into the graph, and within the blackboard. The editor
 * listens to every press inside it, which a row must not mistake for a control of its own taking the press.
 */
@LDLRegisterClient(name = "ngt_blackboard_drag", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class NgtBlackboardDragScenario implements UIScenario {

    private static final String VIEW = "view";
    private static final String FIRST = "first";
    private static final String SECOND = "second";
    private static final String ARRAY = "array";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("graph", "ngt", "editor").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("editor", ctx -> new ModularUI(UI.of(new TestEditor()), ctx.player()))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the editor has laid out", ctx -> editor(ctx).centerWindow.getSizeWidth() > 0)
                .step("dock a graph with three variables", NgtBlackboardDragScenario::dockGraph)
                .waitUntil("the rows are laid out", ctx -> row(ctx, ARRAY) != null && row(ctx, ARRAY).getSizeWidth() > 0)

                .drag("a variable into the graph", ctx -> row(ctx, FIRST).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("it got a node", 1L, ctx -> nodesOf(ctx, FIRST))
                .screenshot("01_dropped_into_the_graph")

                .drag("a variable below the next one", ctx -> row(ctx, FIRST).label, ctx -> {
                    var target = ElementBounds.of(row(ctx, SECOND));
                    return new float[]{target.centerX(), target.y() + target.height() * 0.9f};
                })
                .checkEquals("they swapped", List.of(SECOND, FIRST, ARRAY), NgtBlackboardDragScenario::order)

                .step("let a part of a row capture the press",
                        ctx -> row(ctx, SECOND).label.addEventListener(UIEvents.MOUSE_DOWN, e -> {}, true))
                .drag("the capturing part", ctx -> row(ctx, SECOND).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("the variable was not dragged along", 0L, ctx -> nodesOf(ctx, SECOND))

                .step("expand a variable and its value", ctx -> {
                    row(ctx, ARRAY).collapseToggle.setOn(false);
                    firstOf(row(ctx, ARRAY), ArrayConfiguratorGroup.class).setCollapse(false);
                })
                .waitUntil("its value is laid out", ctx -> arrayItem(ctx).getSizeWidth() > 0)
                .screenshot("02_expanded")
                .drag("its type picker", ctx -> row(ctx, ARRAY).typeSearchComponent, NgtBlackboardDragScenario::canvas)
                .checkEquals("the variable was not dragged along", 0L, ctx -> nodesOf(ctx, ARRAY))
                .drag("the value of an array item", ctx -> arrayItem(ctx).inner, NgtBlackboardDragScenario::canvas)
                .checkEquals("the variable was not dragged along", 0L, ctx -> nodesOf(ctx, ARRAY))

                .drag("the expanded variable by its name", ctx -> row(ctx, ARRAY).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("it got a node", 1L, ctx -> nodesOf(ctx, ARRAY))
                .closeScreen();
    }

    private static void dockGraph(TestContext ctx) {
        var graph = new TestGraph();
        var model = graph.graphModel;
        ctx.put(FIRST, model.createVariable(FIRST, float.class, 0f, VariableKind.LOCAL));
        ctx.put(SECOND, model.createVariable(SECOND, int.class, 0, VariableKind.LOCAL));
        ctx.put(ARRAY, model.createVariable(ARRAY, float[].class, new float[]{1, 2}, VariableKind.LOCAL));
        var view = new GraphEditorView();
        view.loadGraph(graph, tag -> {});
        var pane = editor(ctx).centerWindow.getLeftTop();
        pane.addView(view);
        pane.selectView(view);
        ctx.put(VIEW, view);
    }

    private static TestEditor editor(TestContext ctx) {
        return (TestEditor) ctx.requireUI().ui.rootElement;
    }

    private static GraphModel model(TestContext ctx) {
        return ctx.<GraphEditorView>get(VIEW).graphView.getGraph().graphModel;
    }

    private static BlackboardVariableProperty row(TestContext ctx, String variable) {
        return (BlackboardVariableProperty) ctx.<GraphEditorView>get(VIEW).graphView.blackboard.getItemUIs()
                .get(ctx.<IGroupItemModel>get(variable));
    }

    private static ArrayConfiguratorGroup<?>.ItemConfigurator arrayItem(TestContext ctx) {
        return firstOf(row(ctx, ARRAY), ArrayConfiguratorGroup.ItemConfigurator.class);
    }

    private static <T extends UIElement> T firstOf(UIElement parent, Class<T> type) {
        return parent.selfAndAllChildren().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static float[] canvas(TestContext ctx) {
        var spot = CanvasPoints.emptySpot(ctx, ctx.<GraphEditorView>get(VIEW).graphView);
        return new float[]{spot.x, spot.y};
    }

    private static long nodesOf(TestContext ctx, String variable) {
        return model(ctx).getNodeModels().stream()
                .filter(node -> node instanceof VariableNodeModel variableNode
                        && variableNode.getDeclarationModel() == ctx.<IGroupItemModel>get(variable))
                .count();
    }

    private static List<String> order(TestContext ctx) {
        return model(ctx).getSectionModel(GraphModel.DEFAULT_SECTION_NAME).getItems().stream()
                .map(item -> ((VariableDeclarationModelBase) item).getName()).toList();
    }
}
