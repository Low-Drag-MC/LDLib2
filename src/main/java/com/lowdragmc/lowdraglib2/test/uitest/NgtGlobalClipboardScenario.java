package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.editor.ClipboardManager;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.ContextualMenuHelpers;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.AnnotatedOtherGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestAddNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Graph copy / paste through the shared clipboard: Paste stays in the canvas menu after the selection
 * is gone (issue #85), a copy pastes into a different view after its own is closed, and a graph that
 * can take none of it neither offers Paste nor pastes from the shortcut.
 */
@LDLRegisterClient(name = "ngt_global_clipboard", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class NgtGlobalClipboardScenario implements UIScenario {

    private static final String PASTE = ContextualMenuHelpers.PASTE_ITEM.getName();

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("graph", "ngt", "clipboard").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("start from an empty clipboard", ctx -> ClipboardManager.INSTANCE.clear())
                .openModularUI("source graph", ctx -> graphUI(ctx, () -> {
                    var graph = new TestGraph();
                    graph.graphModel.createNodeModel(new TestAddNode(), new Vector2f());
                    return graph;
                }))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#graph")
                .waitUntil("the node is laid out", ctx -> ctx.count(".__node-element__") == 1)
                .step("copy the node, then deselect it", ctx -> {
                    var view = graphView(ctx);
                    view.clearAllSelected();
                    view.addSelected(graphModel(ctx).getNodeModels().stream().filter(Objects::nonNull)
                            .findFirst().orElseThrow());
                    view.copySelectedElements();
                    view.clearAllSelected();
                })
                .check("nothing is selected", ctx -> graphView(ctx).getSelected().isEmpty())
                .group("paste is still offered without a selection", g -> g
                        .step("right-click empty canvas", NgtGlobalClipboardScenario::rightClickEmptyCanvas)
                        .waitUntil("the contextual menu is open",
                                ctx -> ctx.count(".__node-graph-view_context-menu__") > 0)
                        .check("the menu offers Paste", ctx -> ContextMenus.leafCount(ctx, PASTE) == 1)
                        .step("pick Paste", ctx -> ContextMenus.clickLeaf(ctx, PASTE))
                        .waitUntil("the copy is pasted", ctx -> nodeCount(ctx) == 2))
                .closeScreen()

                .openModularUI("another graph", ctx -> graphUI(ctx, TestGraph::new))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#graph")
                .group("the copy outlives the view it came from", g -> g
                        .step("right-click empty canvas", NgtGlobalClipboardScenario::rightClickEmptyCanvas)
                        .waitUntil("the contextual menu is open",
                                ctx -> ctx.count(".__node-graph-view_context-menu__") > 0)
                        .check("the menu offers Paste", ctx -> ContextMenus.leafCount(ctx, PASTE) == 1)
                        .step("pick Paste", ctx -> ContextMenus.clickLeaf(ctx, PASTE))
                        .waitUntil("the copy is pasted", ctx -> nodeCount(ctx) == 1)
                        .check("as the copied node", ctx -> graphModel(ctx).getNodeModels().stream()
                                .filter(Objects::nonNull).allMatch(n -> n.getTitle().getString().equals("Add"))))
                .closeScreen()

                .openModularUI("a graph without the copied node", ctx -> graphUI(ctx, AnnotatedOtherGraph::new))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#graph")
                .group("a graph that can take none of it leaves it alone", g -> g
                        .step("right-click empty canvas", NgtGlobalClipboardScenario::rightClickEmptyCanvas)
                        .waitUntil("the contextual menu is open",
                                ctx -> ctx.count(".__node-graph-view_context-menu__") > 0)
                        .check("the menu does not offer Paste", ctx -> ContextMenus.leafCount(ctx, PASTE) == 0)
                        .step("paste through the shortcut path", ctx -> graphView(ctx).pasteElements())
                        .check("nothing is pasted", ctx -> nodeCount(ctx) == 0))
                .step("leave the clipboard empty", ctx -> ClipboardManager.INSTANCE.clear())
                .closeScreen();
    }

    private static ModularUI graphUI(TestContext ctx, Supplier<Graph> graph) {
        ScenarioPreferences.isolate(ctx, "ngt_global_clipboard");
        var root = new UIElement().setId("root");
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        var view = new GraphView();
        view.setId("graph");
        view.layout(layout -> layout.widthPercent(100).heightPercent(100));
        root.addChild(view);
        view.loadGraph(graph.get());
        return new ModularUI(UI.of(root), ctx.player());
    }

    private static void rightClickEmptyCanvas(TestContext ctx) {
        var screen = CanvasPoints.emptySpot(ctx, graphView(ctx));
        ctx.input().moveTo(screen.x, screen.y);
        ctx.input().mouseDown(screen.x, screen.y, Keys.MOUSE_RIGHT);
        ctx.input().mouseUp(screen.x, screen.y, Keys.MOUSE_RIGHT);
    }

    private static GraphView graphView(TestContext ctx) {
        return ctx.el("#graph").as(GraphView.class);
    }

    private static GraphModel graphModel(TestContext ctx) {
        var graph = graphView(ctx).getGraph();
        if (graph == null) throw new IllegalStateException("no graph loaded");
        return graph.graphModel;
    }

    private static int nodeCount(TestContext ctx) {
        return (int) graphModel(ctx).getNodeModels().stream().filter(Objects::nonNull).count();
    }
}
