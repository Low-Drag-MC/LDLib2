package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestAddNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestPreviewNode;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import org.joml.Vector2f;

import java.util.List;

/**
 * The collapse arrows of a node's title and preview fit in their toggle under every built-in theme. A theme sets the
 * height of all toggles; an arrow that takes it but not the width sticks out, and the title cuts it off.
 */
@LDLRegisterClient(name = "ngt_collapse_arrow", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class NgtCollapseArrowScenario implements UIScenario {
    private static final List<String> THEMES =
            List.of("modern", "gdp", "mc", "ore", "carbon", "dusk", "latte", "mint", "paper", "plum");
    private static final String TITLE_TOGGLE = ".__node-title_collapse-toggle__";
    private static final String PREVIEW_TOGGLE = ".__node-preview_header__ toggle";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(0).tags("ngt", "theme").requiresWorld(true).guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        for (var theme : THEMES) {
            s.group(theme, g -> g
                    .openModularUI("graph_" + theme, ctx -> graph(ctx, theme))
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(10)
                    .step("the title's arrows are whole", ctx -> {
                        for (var toggle : toggles(ctx, TITLE_TOGGLE, 2)) {
                            expectInside(ctx, arrow(toggle), toggle.getParent().getParent());
                        }
                    })
                    .step("the preview's arrow is inside its toggle", ctx -> {
                        for (var toggle : toggles(ctx, PREVIEW_TOGGLE, 1)) {
                            expectInside(ctx, arrow(toggle), toggle);
                        }
                    })
                    .screenshot("arrows_" + theme)
                    .closeScreen());
        }
    }

    private static ModularUI graph(TestContext ctx, String theme) {
        var graph = new TestGraph();
        graph.graphModel.createNodeModel(new TestAddNode(), new Vector2f(20, 20));
        graph.graphModel.createNodeModel(new TestPreviewNode(), new Vector2f(200, 20));
        var view = new GraphView();
        view.layout(layout -> layout.widthPercent(100).heightPercent(100));
        view.loadGraph(graph);
        return UIRenderBenchScenario.themed(ctx, new UIElement().addChild(view),
                LDLib2.id(StylesheetManager.PATH + "/" + theme + ".lss"));
    }

    private static List<UIElement> toggles(TestContext ctx, String selector, int count) {
        var toggles = ctx.requireUI().select(selector).toList();
        ctx.check(selector + " count", toggles.size() == count, count, toggles.size());
        return toggles;
    }

    private static UIElement arrow(UIElement toggle) {
        return toggle.select(".__toggle_mark-icon__").findFirst().orElseThrow();
    }

    private static void expectInside(TestContext ctx, UIElement arrow, UIElement box) {
        float left = arrow.getPositionX() - box.getContentX(), top = arrow.getPositionY() - box.getContentY();
        float right = box.getContentX() + box.getContentWidth() - arrow.getPositionX() - arrow.getSizeWidth();
        float bottom = box.getContentY() + box.getContentHeight() - arrow.getPositionY() - arrow.getSizeHeight();
        float out = -Math.min(Math.min(left, right), Math.min(top, bottom));
        ctx.check("the arrow is inside " + box, arrow.getSizeWidth() > 2 && out < 0.01f,
                "nothing sticking out", "%.1f wide, %.2f out".formatted(arrow.getSizeWidth(), out));
    }
}
