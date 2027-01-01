package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.DockSlot;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphPanel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.IGraphTool;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;

/** The panels of a graph view: where they go back to, and what they keep when they are put somewhere else. */
@LDLRegisterClient(name = "graph_panels", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class GraphPanelsScenario implements UIScenario {

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("graph", "ngt");
    }

    @Override
    public void define(ScenarioBuilder s) {
        var size = new float[2];
        var corner = new float[2];
        s.openModularUI("a graph view nobody has arranged", ctx -> {
                    ScenarioPreferences.isolate(ctx, "graph_panels");
                    var view = new GraphView();
                    view.layout(layout -> layout.widthPercent(100).heightPercent(100));
                    view.loadGraph(new TestGraph());
                    return new ModularUI(UI.of(view), ctx.player());
                })
                .teardown("give the preferences back", ctx -> ScenarioPreferences.restore())
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the panels are laid out", ctx -> panel(ctx, view(ctx).inspector).getSizeWidth() > 0)

                .step("drag the inspector into the middle", ctx -> {
                    var panel = panel(ctx, view(ctx).inspector);
                    var canvas = ElementBounds.of(view(ctx).canvas);
                    drag(ctx, panel, canvas.centerX(), canvas.centerY());
                })
                .ticks(2)
                .check("it floats, and is remembered", ctx -> panel(ctx, view(ctx).inspector).getSlot() == DockSlot.CENTER
                        && view(ctx).arePanelsArranged())
                .step("reset the panels", ctx -> view(ctx).resetPanels())
                .ticks(2)
                .checkEquals("it is where the editor puts it", DockSlot.TOP_RIGHT, ctx -> panel(ctx, view(ctx).inspector).getSlot())
                .check("nothing is remembered", ctx -> !view(ctx).arePanelsArranged())

                .step("hold the corner of the blackboard", ctx -> {
                    var panel = ElementBounds.of(panel(ctx, view(ctx).blackboard));
                    corner[0] = panel.right() - 1;
                    corner[1] = panel.bottom() - 1;
                    ctx.input().moveTo(corner[0], corner[1]);
                    ctx.input().mouseDown(corner[0], corner[1], Keys.MOUSE_LEFT);
                })
                .step("nudge it", ctx -> ctx.input().dragTo(corner[0] + 5, corner[1] + 5, Keys.MOUSE_LEFT))
                .step("make it larger", ctx -> ctx.input().dragTo(corner[0] + 30, corner[1] + 20, Keys.MOUSE_LEFT))
                .step("let go", ctx -> ctx.input().mouseUp(corner[0] + 30, corner[1] + 20, Keys.MOUSE_LEFT))
                .step("put it into another corner", ctx -> {
                    var panel = panel(ctx, view(ctx).blackboard);
                    size[0] = panel.getSizeWidth();
                    size[1] = panel.getSizeHeight();
                    ctx.log("resized to " + size[0] + " x " + size[1]);
                    view(ctx).dockManager.dock(panel, DockSlot.BOTTOM_LEFT);
                })
                .step("fold it", ctx -> panel(ctx, view(ctx).blackboard).setCollapsed(true))
                .ticks(2)
                .step("unfold it", ctx -> panel(ctx, view(ctx).blackboard).setCollapsed(false))
                .ticks(2)
                .check("it has the size it was given", ctx -> {
                    var panel = panel(ctx, view(ctx).blackboard);
                    ctx.log("now " + panel.getSizeWidth() + " x " + panel.getSizeHeight());
                    return Math.abs(panel.getSizeWidth() - size[0]) < 0.5f && Math.abs(panel.getSizeHeight() - size[1]) < 0.5f;
                })

                .step("a panel registered into a corner that is taken", ctx -> {
                    var view = view(ctx);
                    var added = new GraphPanel(view, view.preview);
                    view.getPanelLayer().addChild(added);
                    view.dockManager.cornerPanels.get(DockSlot.BOTTOM_RIGHT).removeTool(view.preview);
                    view.dockManager.register(added, DockSlot.TOP_RIGHT);
                })
                .ticks(2)
                .check("stays behind the one that was there", ctx -> {
                    var panel = panel(ctx, view(ctx).preview);
                    return panel.getTools().size() == 2 && panel.getSelectedTool() == view(ctx).inspector;
                })
                .closeScreen();
    }

    private static void drag(TestContext ctx, GraphPanel panel, float x, float y) {
        var from = ElementBounds.of(panel.titleBar);
        float startX = from.centerX(), startY = from.centerY();
        ctx.input().moveTo(startX, startY);
        ctx.input().mouseDown(startX, startY, Keys.MOUSE_LEFT);
        ctx.input().dragTo(startX - 5, startY + 5, Keys.MOUSE_LEFT);
        ctx.input().dragTo(x, y, Keys.MOUSE_LEFT);
        ctx.input().mouseUp(x, y, Keys.MOUSE_LEFT);
    }

    private static GraphView view(TestContext ctx) {
        return ctx.query().type(GraphView.class).one().as(GraphView.class);
    }

    private static GraphPanel panel(TestContext ctx, IGraphTool tool) {
        var panel = view(ctx).dockManager.getPanel(tool);
        ctx.require("the tool has a panel", panel != null);
        return panel;
    }
}
