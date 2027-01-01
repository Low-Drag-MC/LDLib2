package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.editor.resource.IResourcePath;
import com.lowdragmc.lowdraglib2.editor.resource.BuiltinResourceProvider;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphEditorView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.CreateLocalSubgraphCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.SpawnFlags;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.SubgraphNodeModel;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestAddNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraphResource;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/** Changes to a graph that is opened from within another one are neither lost nor taken for changes of the other. */
@LDLRegisterClient(name = "graph_editor_levels", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class GraphEditorLevelsScenario implements UIScenario {
    private static final String ROOT = "root", INNER = "inner";
    private static final List<String> SAVED = new ArrayList<>();

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("graph", "ngt", "editor");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("a graph", ctx -> {
                    SAVED.clear();
                    ctx.put(ROOT, new TestGraph());
                    ctx.put(INNER, new TestGraph());
                    var view = new Editing();
                    view.setCanRemove(true);
                    view.setId("editor").layout(layout -> layout.widthPercent(100).heightPercent(100));
                    view.setRootPath(path(ROOT));
                    view.loadGraph(ctx.<TestGraph>get(ROOT), tag -> SAVED.add(ROOT));
                    return new ModularUI(UI.of(new UIElement().layout(layout -> layout.widthPercent(100).heightPercent(100)).addChild(view)), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .check("nothing to save", ctx -> !editor(ctx).saveButton.isActive())
                .step("change it", ctx -> change(ctx, ROOT))
                .waitUntil("that can be saved", ctx -> editor(ctx).saveButton.isActive())
                .step("into another graph", GraphEditorLevelsScenario::enter)
                .ticks(45)
                .check("what is unsaved outside of it can still be saved", ctx -> editor(ctx).saveButton.isActive())
                .step("change that", ctx -> change(ctx, INNER))
                .step("back", ctx -> editor(ctx).leaveToLevel(0))
                .waitUntil("it asks", ctx -> !dialogs(ctx).isEmpty())
                .step("still inside", ctx -> ctx.check("inside", editor(ctx).getCurrentView() != editor(ctx).graphView))
                .click("stay", ctx -> button(ctx, "__cancel-button__"), Keys.MOUSE_LEFT)
                .step("nothing has happened", ctx -> {
                    ctx.check("inside", editor(ctx).getCurrentView() != editor(ctx).graphView);
                    ctx.check("with the change", nodes(ctx, INNER) == 1, 1, nodes(ctx, INNER));
                })
                .step("back once more", ctx -> editor(ctx).leaveToLevel(0))
                .waitUntil("it asks again", ctx -> !dialogs(ctx).isEmpty())
                .click("do not save", ctx -> button(ctx, "__reject-button__"), Keys.MOUSE_LEFT)
                .step("it is as it was", ctx -> {
                    ctx.check("outside", editor(ctx).getCurrentView() == editor(ctx).graphView);
                    ctx.check("without the change", nodes(ctx, INNER) == 0, 0, nodes(ctx, INNER));
                    ctx.check("nothing saved", SAVED.isEmpty(), List.of(), SAVED);
                    ctx.check("the outer one is still changed", editor(ctx).saveButton.isActive());
                })
                .step("in and change it", ctx -> {
                    enter(ctx);
                    change(ctx, INNER);
                    editor(ctx).leaveToLevel(0);
                })
                .waitUntil("it asks for the third time", ctx -> !dialogs(ctx).isEmpty())
                .click("save", ctx -> button(ctx, "__confirm-button__"), Keys.MOUSE_LEFT)
                .step("the inner one is saved", ctx -> {
                    ctx.check("outside", editor(ctx).getCurrentView() == editor(ctx).graphView);
                    ctx.check("only that", SAVED.equals(List.of(INNER)), List.of(INNER), SAVED);
                    ctx.check("the outer one is still changed", editor(ctx).saveButton.isActive());
                })
                .step("a subgraph within the inner one", ctx -> {
                    enter(ctx);
                    editor(ctx).getCurrentView().dispatchCommand(new CreateLocalSubgraphCommand(new Vector2f(), null));
                    var node = ctx.<TestGraph>get(INNER).graphModel.getNodeModels().stream().filter(SubgraphNodeModel.class::isInstance)
                            .map(SubgraphNodeModel.class::cast).findFirst();
                    ctx.require("there is one", node.isPresent());
                    editor(ctx).enterSubgraph(node.get());
                    SAVED.clear();
                    editor(ctx).notifySaved();
                    ctx.check("is saved with that, and the outer one too", SAVED.equals(List.of(INNER, ROOT)), List.of(INNER, ROOT), SAVED);
                    ctx.check("nothing is left to save", !editor(ctx).saveButton.isActive());
                    SAVED.clear();
                    editor(ctx).notifySaved();
                    ctx.check("without a change only what is open is saved", SAVED.equals(List.of(INNER)), List.of(INNER), SAVED);
                })
                .step("change the outer one and go right back in", ctx -> {
                    editor(ctx).popToLevel(0);
                    change(ctx, ROOT);
                    enter(ctx);
                    ctx.check("that change has been noticed", editor(ctx).saveButton.isActive());
                })
                .step("the outer one from within the inner one", ctx -> {
                    var node = ctx.<TestGraph>get(INNER).graphModel.createNodeWithType(SubgraphNodeModel.class, "outer", new Vector2f(),
                            null, created -> created.setExternalSubgraph(path(ROOT)), SpawnFlags.DEFAULT);
                    editor(ctx).notifySaved();
                    editor(ctx).enterSubgraph(node);
                    ctx.check("is the one that is open", editor(ctx).getCurrentView() == editor(ctx).graphView);
                    change(ctx, ROOT);
                    enter(ctx);
                })
                .step("change the inner one and close the editor", ctx -> {
                    change(ctx, INNER);
                    SAVED.clear();
                    editor(ctx).close();
                })
                .waitUntil("it asks before it closes", ctx -> !dialogs(ctx).isEmpty())
                .click("save all", ctx -> button(ctx, "__confirm-button__"), Keys.MOUSE_LEFT)
                .step("both are", ctx -> ctx.check("the inner one first", SAVED.equals(List.of(INNER, ROOT)), List.of(INNER, ROOT), SAVED))
                .closeScreen();
    }

    private static final class Editing extends GraphEditorView {
        private void close() {
            onClose();
        }
    }

    private static void enter(TestContext ctx) {
        editor(ctx).enterExternalGraph(ctx.get(INNER), Component.literal(INNER), path(INNER), null, (to, tag) -> SAVED.add(INNER));
    }

    private static IResourcePath path(String graph) {
        return new BuiltinResourceProvider<>("uitest", TestGraphResource.INSTANCE.getResourceInstance()).createSubPath(graph);
    }

    private static void change(TestContext ctx, String graph) {
        ctx.<TestGraph>get(graph).graphModel.createNodeModel(new TestAddNode(), new Vector2f());
    }

    private static int nodes(TestContext ctx, String graph) {
        return ctx.<TestGraph>get(graph).graphModel.getNodeModels().size();
    }

    private static Editing editor(TestContext ctx) {
        return ctx.query().type(Editing.class).one().as(Editing.class);
    }

    private static List<?> dialogs(TestContext ctx) {
        return ctx.query().type(Dialog.class).list();
    }

    private static UIElement button(TestContext ctx, String name) {
        return ctx.query().withClass(name).one().element();
    }
}
