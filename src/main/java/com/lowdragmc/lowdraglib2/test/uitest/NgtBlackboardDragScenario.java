package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.configurator.ui.ArrayConfiguratorGroup;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphEditorView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.blackboard.BlackboardElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.blackboard.BlackboardGroup;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.blackboard.BlackboardVariableProperty;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.NodeModelLibraryItem;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.group.GroupModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.group.GroupModelBase;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.group.IGroupItemModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.PortModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.VariableNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModelBase;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestAddNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;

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
    private static final String WRITABLE = "writable";
    private static final String GROUP = "group";
    private static final String PORT = "port";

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
                .step("dock a graph with variables and a group", NgtBlackboardDragScenario::dockGraph)
                .waitUntil("the rows are laid out", ctx -> rowUI(ctx, GROUP) != null && rowUI(ctx, GROUP).getSizeWidth() > 0)

                .drag("a variable into the graph", ctx -> row(ctx, FIRST).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("it got a node", 1L, ctx -> nodesOf(ctx, FIRST))
                .screenshot("01_dropped_into_the_graph")

                // each drop further to the left than the last, whose node covers the port to the right of it
                .drag("a variable onto a port", ctx -> row(ctx, FIRST).label, ctx -> onPort(ctx, 0.8f))
                .checkEquals("it got another node", 2L, ctx -> nodesOf(ctx, FIRST))
                .checkEquals("which is wired to the port", List.of(FIRST), NgtBlackboardDragScenario::wiredToPort)
                .drag("a variable of another type onto it", ctx -> row(ctx, SECOND).label, ctx -> onPort(ctx, 0.5f))
                .checkEquals("it got a node", 1L, ctx -> nodesOf(ctx, SECOND))
                .checkEquals("the wire is the one it was", List.of(FIRST), NgtBlackboardDragScenario::wiredToPort)
                .drag("a variable the graph can write onto it", ctx -> row(ctx, WRITABLE).label, ctx -> onPort(ctx, 0.05f))
                .checkEquals("it got a node without asking", 1L, ctx -> nodesOf(ctx, WRITABLE))
                .checkEquals("it took the wire over", List.of(WRITABLE), NgtBlackboardDragScenario::wiredToPort)
                .screenshot("02_dropped_onto_a_port")
                .drag("a variable by the empty part of its row", ctx -> row(ctx, FIRST).getParent(),
                        NgtBlackboardDragScenario::canvas)
                .checkEquals("it got another node", 3L, ctx -> nodesOf(ctx, FIRST))

                .drag("a variable the graph can write into the graph", ctx -> row(ctx, WRITABLE).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("it asks before adding a node", 1L, ctx -> nodesOf(ctx, WRITABLE))
                .click("get", ctx -> ContextMenus.leaves(ctx.el(".__blackboard_context-menu__").element(),
                        "graph.commands.get_variable").getFirst(), Keys.MOUSE_LEFT)
                .checkEquals("it got another node", 2L, ctx -> nodesOf(ctx, WRITABLE))

                .drag("a variable below the next one", ctx -> row(ctx, FIRST).label, ctx -> onRow(ctx, SECOND, 0.9f))
                .checkEquals("they swapped", List.of(SECOND, FIRST, ARRAY, WRITABLE, GROUP), NgtBlackboardDragScenario::order)
                .drag("a variable into a group", ctx -> row(ctx, SECOND).label, ctx -> onRow(ctx, GROUP, 0.5f))
                .checkEquals("it left the section", List.of(FIRST, ARRAY, WRITABLE, GROUP), NgtBlackboardDragScenario::order)
                .checkEquals("it is in the group", List.of(SECOND), ctx -> names(ctx.<GroupModel>get(GROUP)))
                .step("expand the group", ctx -> graphView(ctx).blackboard.setGroupModelExpanded(ctx.get(GROUP), true))
                .waitUntil("its row is laid out", ctx -> row(ctx, SECOND) != null && row(ctx, SECOND).getSizeWidth() > 0)
                .screenshot("03_in_the_group")
                .drag("a variable out of its group", ctx -> row(ctx, SECOND).label, ctx -> onRow(ctx, FIRST, 0.1f))
                .checkEquals("it is back in the section", List.of(SECOND, FIRST, ARRAY, WRITABLE, GROUP),
                        NgtBlackboardDragScenario::order)
                .drag("a group", ctx -> ((BlackboardGroup) rowUI(ctx, GROUP)).label, ctx -> onRow(ctx, SECOND, 0.1f))
                .checkEquals("it moved to the top", List.of(GROUP, SECOND, FIRST, ARRAY, WRITABLE), NgtBlackboardDragScenario::order)

                .step("record two edits in one gesture", ctx -> {
                    recordEdit(ctx);
                    recordEdit(ctx);
                })
                .checkEquals("they are one history entry", 1, ctx -> editor(ctx).historyView.getUndoStack().size())
                .click("a row", ctx -> row(ctx, FIRST).label, Keys.MOUSE_LEFT)
                .step("record the same edit after a press on the row", NgtBlackboardDragScenario::recordEdit)
                .checkEquals("it is an entry of its own", 2, ctx -> editor(ctx).historyView.getUndoStack().size())

                .step("let a part of a row capture the press",
                        ctx -> row(ctx, SECOND).label.addEventListener(UIEvents.MOUSE_DOWN, e -> {}, true))
                .drag("the capturing part", ctx -> row(ctx, SECOND).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("the variable was not dragged along", 1L, ctx -> nodesOf(ctx, SECOND))

                .step("expand a variable and its value", ctx -> {
                    row(ctx, ARRAY).collapseToggle.setOn(false);
                    firstOf(row(ctx, ARRAY), ArrayConfiguratorGroup.class).setCollapse(false);
                })
                .waitUntil("its value is laid out", ctx -> arrayItem(ctx).getSizeWidth() > 0)
                .screenshot("04_expanded")
                .drag("its type picker", ctx -> row(ctx, ARRAY).typeSearchComponent, NgtBlackboardDragScenario::canvas)
                .checkEquals("the variable was not dragged along", 0L, ctx -> nodesOf(ctx, ARRAY))
                .drag("the value of an array item", ctx -> arrayItem(ctx).inner, NgtBlackboardDragScenario::canvas)
                .checkEquals("the variable was not dragged along", 0L, ctx -> nodesOf(ctx, ARRAY))

                .drag("the expanded variable by its name", ctx -> row(ctx, ARRAY).label, NgtBlackboardDragScenario::canvas)
                .checkEquals("it got a node", 1L, ctx -> nodesOf(ctx, ARRAY))

                .step("undo", ctx -> graphView(ctx).getHistoryStack().undo())
                .checkEquals("the node is gone", 0L, ctx -> model(ctx).getNodeModels().stream()
                        .filter(node -> node instanceof VariableNodeModel variableNode
                                && variableNode.getDeclarationModel().getName().equals(ARRAY)).count())
                .closeScreen();
    }

    private static void dockGraph(TestContext ctx) {
        var graph = new TestGraph() {
            @Override
            protected CustomGraphModelImpl createGraphModel() {
                return new CustomGraphModelImpl(this) {
                    @Override
                    public NodeModelLibraryItem createVariableSetterItem(VariableDeclarationModelBase variable) {
                        return variable.getName().equals(WRITABLE) ? new NodeModelLibraryItem(WRITABLE, data -> null) : null;
                    }
                };
            }
        };
        var model = graph.graphModel;
        ctx.put(PORT, model.createNodeModel(new TestAddNode(), new Vector2f(300, 100)).getInputsById().get("in1"));
        ctx.put(FIRST, model.createVariable(FIRST, float.class, 0f, VariableKind.LOCAL));
        ctx.put(SECOND, model.createVariable(SECOND, int.class, 0, VariableKind.LOCAL));
        ctx.put(ARRAY, model.createVariable(ARRAY, float[].class, new float[]{1, 2}, VariableKind.LOCAL));
        ctx.put(WRITABLE, model.createVariable(WRITABLE, float.class, 0f, VariableKind.LOCAL));
        var group = model.createGroup(GROUP, null);
        model.getSectionModel(GraphModel.DEFAULT_SECTION_NAME).insertItem(group, Integer.MAX_VALUE);
        ctx.put(GROUP, group);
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

    private static void recordEdit(TestContext ctx) {
        editor(ctx).historyView.pushHistory(Component.literal("edit"), EditAction.of(() -> {}, () -> {}), ctx, false);
    }

    private static GraphView graphView(TestContext ctx) {
        return ctx.<GraphEditorView>get(VIEW).graphView;
    }

    private static GraphModel model(TestContext ctx) {
        return graphView(ctx).getGraph().graphModel;
    }

    private static UIElement rowUI(TestContext ctx, String item) {
        var model = ctx.<IGroupItemModel>get(item);
        return graphView(ctx).blackboard.selfAndAllChildren()
                .filter(element -> element instanceof BlackboardElement row && row.getModel() == model)
                .findFirst().orElse(null);
    }

    private static BlackboardVariableProperty row(TestContext ctx, String variable) {
        return (BlackboardVariableProperty) rowUI(ctx, variable);
    }

    /** A point {@code fraction} of the way down a row: a drop goes above, into or below it by thirds. */
    private static float[] onRow(TestContext ctx, String item, float fraction) {
        var row = ElementBounds.of(rowUI(ctx, item));
        return new float[]{row.centerX(), row.y() + row.height() * fraction};
    }

    private static ArrayConfiguratorGroup<?>.ItemConfigurator arrayItem(TestContext ctx) {
        return firstOf(row(ctx, ARRAY), ArrayConfiguratorGroup.ItemConfigurator.class);
    }

    private static <T extends UIElement> T firstOf(UIElement parent, Class<T> type) {
        return parent.selfAndAllChildren().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static float[] onPort(TestContext ctx, float fraction) {
        var port = ElementBounds.of(graphView(ctx).getModelElement(ctx.<PortModel>get(PORT)));
        return new float[]{port.x() + port.width() * fraction, port.centerY()};
    }

    private static List<String> wiredToPort(TestContext ctx) {
        return ctx.<PortModel>get(PORT).getConnectedPorts().stream()
                .map(port -> ((VariableNodeModel) port.getNodeModel()).getDeclarationModel().getName()).toList();
    }

    private static float[] canvas(TestContext ctx) {
        var spot = CanvasPoints.emptySpot(ctx, graphView(ctx));
        return new float[]{spot.x, spot.y};
    }

    private static long nodesOf(TestContext ctx, String variable) {
        return model(ctx).getNodeModels().stream()
                .filter(node -> node instanceof VariableNodeModel variableNode
                        && variableNode.getDeclarationModel() == ctx.<IGroupItemModel>get(variable))
                .count();
    }

    private static List<String> order(TestContext ctx) {
        return names(model(ctx).getSectionModel(GraphModel.DEFAULT_SECTION_NAME));
    }

    private static List<String> names(GroupModelBase group) {
        return group.getItems().stream().map(IGroupItemModel::getName).toList();
    }
}
