package com.lowdragmc.lowdraglib2.test.gametest.nodegraph;

import com.lowdragmc.lowdraglib2.gui.ui.data.Tooltips;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.VariableNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModelBase;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class GraphVariableDescriptionGameTest {
    private static final String ROUND_TRIP_PATH = "graph_variable_description_round_trip";
    private static final String TITLE_TOOLTIPS_PATH = "graph_variable_description_title_tooltips";
    private static final String CROSS_GRAPH_PASTE_PATH = "graph_variable_description_cross_graph_paste";

    private GraphVariableDescriptionGameTest() {
    }

    static void registerFunctions() {
        NodeGraphGameTests.registerFunction(ROUND_TRIP_PATH, GraphVariableDescriptionGameTest::descriptionRoundTrips);
        NodeGraphGameTests.registerFunction(TITLE_TOOLTIPS_PATH, GraphVariableDescriptionGameTest::descriptionShowsInTitleTooltips);
        NodeGraphGameTests.registerFunction(CROSS_GRAPH_PASTE_PATH, GraphVariableDescriptionGameTest::descriptionFollowsCrossGraphPaste);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = NodeGraphGameTests.defaultTestData(environment, "empty");
        NodeGraphGameTests.registerFunctionTest(event, ROUND_TRIP_PATH, NodeGraphGameTests.functionKey(ROUND_TRIP_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, TITLE_TOOLTIPS_PATH, NodeGraphGameTests.functionKey(TITLE_TOOLTIPS_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, CROSS_GRAPH_PASTE_PATH, NodeGraphGameTests.functionKey(CROSS_GRAPH_PASTE_PATH), testData);
    }

    private static void descriptionRoundTrips(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        ((VariableDeclarationModel) source.createVariable("described", float.class, 1f, VariableKind.LOCAL))
                .setDescription("line one\nline two");
        source.createVariable("plain", int.class, 0, VariableKind.LOCAL);

        var output = TagValueOutput.createWithContext(ProblemReporter.Collector.DISCARDING, provider);
        source.serialize(output);
        var restored = new TestGraph().graphModel;
        restored.deserialize(TagValueInput.create(ProblemReporter.Collector.DISCARDING, provider, output.buildResult()));

        var described = variable(restored, "described");
        var plain = variable(restored, "plain");
        if (described == null || plain == null) {
            helper.fail("variables not restored");
            return;
        }
        if (!described.getDescription().equals("line one\nline two")) {
            helper.fail("description not restored: '" + described.getDescription() + "'");
            return;
        }
        if (!plain.getDescription().isEmpty()) {
            helper.fail("a variable without a description came back with '" + plain.getDescription() + "'");
            return;
        }
        helper.succeed();
    }

    private static void descriptionShowsInTitleTooltips(GameTestHelper helper) {
        var graphModel = new TestGraph().graphModel;
        var variable = (VariableDeclarationModel) graphModel.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
        var node = graphModel.createVariableNode(variable, new Vector2f(), null, null);
        var title = lines(node.getTitleTooltips());

        variable.setDescription("  \n ");
        if (!lines(node.getTitleTooltips()).equals(title)) {
            helper.fail("a blank description added lines: " + lines(node.getTitleTooltips()));
            return;
        }

        graphModel.getCurrentGraphChangeDescription().clear();
        variable.setDescription("  line one\nline two\n\n");
        var expected = new ArrayList<>(title);
        expected.addAll(List.of("line one", "line two"));
        if (!lines(node.getTitleTooltips()).equals(expected)) {
            helper.fail("expected " + expected + ", got " + lines(node.getTitleTooltips()));
            return;
        }
        if (!graphModel.getCurrentGraphChangeDescription().getChangedModels().containsKey(node.getUid())) {
            helper.fail("the variable's node was not marked changed, so its tooltip would not refresh");
            return;
        }

        graphModel.getCurrentGraphChangeDescription().clear();
        variable.setDescription("  line one\nline two\n\n");
        if (!graphModel.getCurrentGraphChangeDescription().getChangedModels().isEmpty()) {
            helper.fail("setting the same description marked models changed");
            return;
        }

        variable.setTooltips(Tooltips.of("from code"));
        expected.add("from code");
        if (!lines(node.getTitleTooltips()).equals(expected)) {
            helper.fail("code tooltips should follow the description: expected " + expected
                    + ", got " + lines(node.getTitleTooltips()));
            return;
        }
        helper.succeed();
    }

    private static void descriptionFollowsCrossGraphPaste(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var variable = (VariableDeclarationModel) source.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
        variable.setDescription("how fast it goes");
        var copyData = source.copyElements(List.of(source.createVariableNode(variable, new Vector2f(), null, null)), provider);

        var target = new TestGraph().graphModel;
        var pasted = target.pasteElements(copyData, new Vector2f());
        if (pasted.size() != 1 || !(pasted.getFirst() instanceof VariableNodeModel node)
                || node.getVariableDeclarationModel() == null) {
            helper.fail("expected one pasted variable node, got " + pasted);
            return;
        }
        var created = node.getVariableDeclarationModel();
        if (created == variable || !created.getDescription().equals("how fast it goes")) {
            helper.fail("the variable created in the target lost its description: '" + created.getDescription() + "'");
            return;
        }
        helper.succeed();
    }

    private static VariableDeclarationModelBase variable(CustomGraphModelImpl graphModel, String name) {
        return graphModel.getGraphVariableModels().stream()
                .filter(Objects::nonNull)
                .filter(variable -> variable.getName().equals(name))
                .findFirst().orElse(null);
    }

    private static List<String> lines(Tooltips tooltips) {
        return tooltips.asList().stream().map(Component::getString).toList();
    }
}
