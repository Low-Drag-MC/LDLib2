package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import static com.lowdragmc.lowdraglib2.test.uitest.UIBatchingComparison.*;

/** Batching ({@link UIBatchingComparison}) whole interfaces: editors, a node graph at several zooms, lists, widgets. */
@LDLRegisterClient(name = "ui_batching_equivalence", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingEquivalenceScenario implements UIScenario {
    @Override
    public void configure(ScenarioOptions options) {
        UIBatchingComparison.configure(options);
    }

    @Override
    public void define(ScenarioBuilder s) {
        scene(s, "editor", UIRenderBenchScenario::editorScene, UIRenderBenchScenario::showDesign);
        scene(s, "code", UIRenderBenchScenario::codeScene, ctx -> {});
        for (float scale : new float[]{1, 0.63f, 0.3f, 1.7f}) {
            scene(s, "graph_" + scale, UIRenderBenchScenario::graphScene, ctx -> zoom(ctx, scale));
        }
        scene(s, "widgets_modern", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MODERN), ctx -> {});
        scene(s, "widgets_gdp", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.GDP), ctx -> {});
        scene(s, "widgets_mc", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MC), ctx -> {});
        scene(s, "list", UIRenderBenchScenario::listScene, ctx -> {});
        scene(s, "tree", UIRenderBenchScenario::treeScene, ctx -> {});
        scene(s, "items", UIRenderBenchScenario::itemScene, ctx -> {});
        scene(s, "sprites", UIRenderBenchScenario::spriteScene, ctx -> {});
        scene(s, "transforms", UIFrameEquivalence::transformScene, ctx -> {});
        scene(s, "layers", UIFrameEquivalence::layerScene, ctx -> {});

        s.teardown("default batching, live clock", ctx -> UIBatchingComparison.restore());
    }

    private static void zoom(TestContext ctx, float scale) {
        GraphView view = ctx.get("bench_graph");
        view.graphView.setScale(scale);
    }
}
