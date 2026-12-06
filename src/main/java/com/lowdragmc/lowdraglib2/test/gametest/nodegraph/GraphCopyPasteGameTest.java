package com.lowdragmc.lowdraglib2.test.gametest.nodegraph;

import com.lowdragmc.lowdraglib2.nodegraphtookit.model.GraphElementModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.SpawnFlags;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.AbstractNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.SubgraphNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.VariableNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.AnnotatedOtherGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.ModFilteredTestGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestAddNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.joml.Vector2f;

import java.util.List;
import java.util.Objects;

public final class GraphCopyPasteGameTest {
    private static final String BASIC_PATH = "graph_copy_paste_basic";
    private static final String PARTIAL_PATH = "graph_copy_paste_partial";
    private static final String VARIABLE_PATH = "graph_copy_paste_variable";
    private static final String OFFSET_PATH = "graph_copy_paste_offset";
    private static final String DUPLICATE_PATH = "graph_copy_paste_duplicate";
    private static final String CROSS_SAME_TYPE_PATH = "graph_copy_paste_cross_graph_same_type";
    private static final String CROSS_UNSUPPORTED_NODES_PATH = "graph_copy_paste_cross_graph_skips_unsupported_nodes";
    private static final String CROSS_MAPS_VARIABLES_PATH = "graph_copy_paste_cross_graph_maps_variables";
    private static final String CROSS_UNSUPPORTED_VARIABLE_TYPES_PATH = "graph_copy_paste_cross_graph_skips_unsupported_variable_types";
    private static final String FOREIGN_LOCAL_SUBGRAPH_PATH = "graph_copy_paste_foreign_local_subgraph_keeps_its_type";
    private static final String CROSS_NAMES_FOLLOW_RENAMES_PATH = "graph_copy_paste_cross_graph_names_follow_renames";

    private GraphCopyPasteGameTest() {
    }

    static void registerFunctions() {
        NodeGraphGameTests.registerFunction(BASIC_PATH, GraphCopyPasteGameTest::copyPasteBasicNodes);
        NodeGraphGameTests.registerFunction(PARTIAL_PATH, GraphCopyPasteGameTest::copyPastePartialSelection);
        NodeGraphGameTests.registerFunction(VARIABLE_PATH, GraphCopyPasteGameTest::copyPasteWithVariable);
        NodeGraphGameTests.registerFunction(OFFSET_PATH, GraphCopyPasteGameTest::copyPastePositionOffset);
        NodeGraphGameTests.registerFunction(DUPLICATE_PATH, GraphCopyPasteGameTest::duplicatePreservesConnections);
        NodeGraphGameTests.registerFunction(CROSS_SAME_TYPE_PATH, GraphCopyPasteGameTest::crossGraphPasteSameType);
        NodeGraphGameTests.registerFunction(CROSS_UNSUPPORTED_NODES_PATH, GraphCopyPasteGameTest::crossGraphPasteSkipsUnsupportedNodes);
        NodeGraphGameTests.registerFunction(CROSS_MAPS_VARIABLES_PATH, GraphCopyPasteGameTest::crossGraphPasteMapsVariables);
        NodeGraphGameTests.registerFunction(CROSS_UNSUPPORTED_VARIABLE_TYPES_PATH, GraphCopyPasteGameTest::crossGraphPasteSkipsUnsupportedVariableTypes);
        NodeGraphGameTests.registerFunction(FOREIGN_LOCAL_SUBGRAPH_PATH, GraphCopyPasteGameTest::pasteForeignLocalSubgraphKeepsItsType);
        NodeGraphGameTests.registerFunction(CROSS_NAMES_FOLLOW_RENAMES_PATH, GraphCopyPasteGameTest::crossGraphPasteNamesFollowRenames);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = NodeGraphGameTests.defaultTestData(environment, "empty");
        NodeGraphGameTests.registerFunctionTest(event, BASIC_PATH, NodeGraphGameTests.functionKey(BASIC_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, PARTIAL_PATH, NodeGraphGameTests.functionKey(PARTIAL_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, VARIABLE_PATH, NodeGraphGameTests.functionKey(VARIABLE_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, OFFSET_PATH, NodeGraphGameTests.functionKey(OFFSET_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, DUPLICATE_PATH, NodeGraphGameTests.functionKey(DUPLICATE_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, CROSS_SAME_TYPE_PATH, NodeGraphGameTests.functionKey(CROSS_SAME_TYPE_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, CROSS_UNSUPPORTED_NODES_PATH, NodeGraphGameTests.functionKey(CROSS_UNSUPPORTED_NODES_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, CROSS_MAPS_VARIABLES_PATH, NodeGraphGameTests.functionKey(CROSS_MAPS_VARIABLES_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, CROSS_UNSUPPORTED_VARIABLE_TYPES_PATH, NodeGraphGameTests.functionKey(CROSS_UNSUPPORTED_VARIABLE_TYPES_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, FOREIGN_LOCAL_SUBGRAPH_PATH, NodeGraphGameTests.functionKey(FOREIGN_LOCAL_SUBGRAPH_PATH), testData);
        NodeGraphGameTests.registerFunctionTest(event, CROSS_NAMES_FOLLOW_RENAMES_PATH, NodeGraphGameTests.functionKey(CROSS_NAMES_FOLLOW_RENAMES_PATH), testData);
    }

    private static void copyPasteBasicNodes(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var graphModel = graph.graphModel;

        var node1 = graphModel.createNodeModel(new TestAddNode(), new Vector2f(100, 100));
        var node2 = graphModel.createNodeModel(new TestAddNode(), new Vector2f(300, 100));

        var outPort = node1.getOutputsById().get("out");
        var inPort = node2.getInputsById().get("in1");
        graphModel.createWire(inPort, outPort);

        int origNodeCount = countNodes(graphModel);
        int origWireCount = countWires(graphModel);

        var copyData = graphModel.copyElements(List.of(node1, node2), provider);
        var pasted = graphModel.pasteElements(copyData, new Vector2f(50, 50));

        if (pasted.size() != 2) {
            helper.fail("Expected 2 pasted elements, got " + pasted.size());
            return;
        }

        assertEq(helper, "node count after paste", origNodeCount + 2, countNodes(graphModel));
        assertEq(helper, "wire count after paste", origWireCount + 1, countWires(graphModel));

        for (var element : pasted) {
            if (element.getUid().equals(node1.getUid()) || element.getUid().equals(node2.getUid())) {
                helper.fail("Pasted node has same UUID as original: " + element.getUid());
                return;
            }
        }

        var pastedNodeUids = pasted.stream().map(GraphElementModel::getUid).toList();
        boolean foundPastedWire = false;
        for (var wire : graphModel.getWireModels()) {
            if (wire == null || wire.getFromPort() == null || wire.getToPort() == null) continue;
            var fromNodeUid = wire.getFromPort().getNodeModel().getUid();
            var toNodeUid = wire.getToPort().getNodeModel().getUid();
            if (pastedNodeUids.contains(fromNodeUid) && pastedNodeUids.contains(toNodeUid)) {
                foundPastedWire = true;
                break;
            }
        }
        if (!foundPastedWire) {
            helper.fail("No wire found connecting the two pasted nodes");
            return;
        }

        helper.succeed();
    }

    private static void copyPastePartialSelection(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var graphModel = graph.graphModel;

        var nodeA = graphModel.createNodeModel(new TestAddNode(), new Vector2f(0, 0));
        var nodeB = graphModel.createNodeModel(new TestAddNode(), new Vector2f(200, 0));
        var nodeC = graphModel.createNodeModel(new TestAddNode(), new Vector2f(400, 0));

        graphModel.createWire(nodeB.getInputsById().get("in1"), nodeA.getOutputsById().get("out"));
        graphModel.createWire(nodeC.getInputsById().get("in1"), nodeB.getOutputsById().get("out"));

        int wiresBefore = countWires(graphModel);

        var copyData = graphModel.copyElements(List.of(nodeA, nodeC), provider);
        var pasted = graphModel.pasteElements(copyData, new Vector2f(0, 200));

        assertEq(helper, "pasted node count", 2, pasted.size());
        assertEq(helper, "wire count unchanged", wiresBefore, countWires(graphModel));

        helper.succeed();
    }

    private static void copyPasteWithVariable(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var graphModel = graph.graphModel;

        var variable = graphModel.createVariable("testVar", float.class, 7.5f, VariableKind.LOCAL);
        var variableNode = graphModel.createVariableNode(
                (VariableDeclarationModel) variable,
                new Vector2f(50, 200), null, null);

        int varCountBefore = countVariables(graphModel);

        var copyData = graphModel.copyElements(List.of(variableNode), provider);
        var pasted = graphModel.pasteElements(copyData, new Vector2f(100, 0));

        assertEq(helper, "pasted count", 1, pasted.size());
        assertEq(helper, "variable count unchanged", varCountBefore, countVariables(graphModel));

        var pastedNode = pasted.get(0);
        if (!(pastedNode instanceof VariableNodeModel pastedVarNode)) {
            helper.fail("Pasted element is not a VariableNodeModel");
            return;
        }
        if (pastedVarNode.getDeclarationModel() == null) {
            helper.fail("Pasted VariableNodeModel has null declaration");
            return;
        }
        if (!pastedVarNode.getDeclarationModel().getUid().equals(((VariableDeclarationModel) variable).getUid())) {
            helper.fail("Pasted VariableNodeModel references wrong declaration");
            return;
        }

        helper.succeed();
    }

    private static void copyPastePositionOffset(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var graphModel = graph.graphModel;

        var node = graphModel.createNodeModel(new TestAddNode(), new Vector2f(100, 200));
        var origPos = new Vector2f(node.getPosition());

        var copyData = graphModel.copyElements(List.of(node), provider);
        var offset = new Vector2f(50, -30);
        var pasted = graphModel.pasteElements(copyData, offset);

        assertEq(helper, "pasted count", 1, pasted.size());

        var pastedNode = (AbstractNodeModel) pasted.get(0);
        var expectedX = (int) (origPos.x + offset.x);
        var expectedY = (int) (origPos.y + offset.y);
        assertEq(helper, "position x", expectedX, (int) pastedNode.getPosition().x);
        assertEq(helper, "position y", expectedY, (int) pastedNode.getPosition().y);

        helper.succeed();
    }

    private static void duplicatePreservesConnections(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var graphModel = graph.graphModel;

        var nodeA = graphModel.createNodeModel(new TestAddNode(), new Vector2f(0, 0));
        var nodeB = graphModel.createNodeModel(new TestAddNode(), new Vector2f(200, 0));
        var nodeC = graphModel.createNodeModel(new TestAddNode(), new Vector2f(400, 0));

        graphModel.createWire(nodeB.getInputsById().get("in1"), nodeA.getOutputsById().get("out"));
        graphModel.createWire(nodeC.getInputsById().get("in1"), nodeA.getOutputsById().get("out"));
        graphModel.createWire(nodeC.getInputsById().get("in2"), nodeB.getOutputsById().get("out"));

        int wiresBefore = countWires(graphModel);

        var copyData = graphModel.copyElements(List.of(nodeA, nodeB, nodeC), provider);
        var pasted = graphModel.pasteElements(copyData, new Vector2f(0, 300));

        assertEq(helper, "pasted node count", 3, pasted.size());
        assertEq(helper, "wire count", wiresBefore + 3, countWires(graphModel));

        var pastedUids = pasted.stream().map(GraphElementModel::getUid).toList();
        int pastedWireCount = 0;
        for (var wire : graphModel.getWireModels()) {
            if (wire == null || wire.getFromPort() == null || wire.getToPort() == null) continue;
            var fromUid = wire.getFromPort().getNodeModel().getUid();
            var toUid = wire.getToPort().getNodeModel().getUid();
            if (pastedUids.contains(fromUid) && pastedUids.contains(toUid)) {
                pastedWireCount++;
            }
        }
        assertEq(helper, "pasted internal wire count", 3, pastedWireCount);

        helper.succeed();
    }

    private static void crossGraphPasteSameType(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var node1 = source.createNodeModel(new TestAddNode(), new Vector2f(0, 0));
        var node2 = source.createNodeModel(new TestAddNode(), new Vector2f(200, 0));
        source.createWire(node2.getInputsById().get("in1"), node1.getOutputsById().get("out"));

        var copyData = source.copyElements(List.of(node1, node2), provider);
        var target = new TestGraph().graphModel;
        if (!target.canPaste(copyData)) {
            helper.fail("same-type graph refused the paste");
            return;
        }
        var result = target.pasteElementsWithMap(copyData, new Vector2f());

        assertEq(helper, "pasted count", 2, result.elements().size());
        assertEq(helper, "skipped count", 0, result.skipped().size());
        assertEq(helper, "target wires", 1, countWires(target));
        helper.succeed();
    }

    private static void crossGraphPasteSkipsUnsupportedNodes(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var addNode = source.createNodeModel(new TestAddNode(), new Vector2f(0, 0));
        var note = source.createStickyNote(new Vector2f(0, 200));

        var target = new AnnotatedOtherGraph().graphModel;
        var nodeOnly = source.copyElements(List.of(addNode), provider);
        if (target.canPaste(nodeOnly)) {
            helper.fail("canPaste accepted a node class the target graph does not support");
            return;
        }

        var result = target.pasteElementsWithMap(source.copyElements(List.of(addNode, note), provider), new Vector2f());
        assertEq(helper, "pasted count (sticky note only)", 1, result.elements().size());
        assertEq(helper, "skipped count", 1, result.skipped().size());
        assertEq(helper, "target nodes", 0, countNodes(target));
        assertEq(helper, "target sticky notes", 1, target.getStickyNoteModels().size());
        helper.succeed();
    }

    private static void crossGraphPasteMapsVariables(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var speed = (VariableDeclarationModel) source.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
        var varNode = source.createVariableNode(speed, new Vector2f(), null, null);
        var copyData = source.copyElements(List.of(varNode), provider);

        // Same name and type already in the target → reused, nothing added.
        var matching = new TestGraph().graphModel;
        var existing = (VariableDeclarationModel) matching.createVariable("speed", float.class, 0f, VariableKind.LOCAL);
        var pasted = (VariableNodeModel) matching.pasteElements(copyData, new Vector2f()).get(0);
        assertEq(helper, "matching: variable count", 1, countVariables(matching));
        if (pasted.getVariableDeclarationModel() != existing) {
            helper.fail("matching: pasted node not bound to the target's own 'speed'");
            return;
        }

        // Same name, different type → a new, renamed variable that shows up on the blackboard.
        var clashing = new TestGraph().graphModel;
        clashing.createVariable("speed", int.class, 0, VariableKind.LOCAL);
        var pastedClash = (VariableNodeModel) clashing.pasteElements(copyData, new Vector2f()).get(0);
        var created = pastedClash.getVariableDeclarationModel();
        assertEq(helper, "clashing: variable count", 2, countVariables(clashing));
        if (created == null || created.getName().equals("speed") || created.getParentGroup() == null) {
            helper.fail("clashing: expected a renamed variable placed in a blackboard section, got "
                    + (created == null ? "null" : created.getName() + " in " + created.getParentGroup()));
            return;
        }

        // Pasting the same copy again lands on the variable the first paste created.
        clashing.pasteElements(copyData, new Vector2f());
        assertEq(helper, "clashing: variable count after second paste", 2, countVariables(clashing));
        helper.succeed();
    }

    private static void crossGraphPasteSkipsUnsupportedVariableTypes(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var label = (VariableDeclarationModel) source.createVariable("label", String.class, "", VariableKind.LOCAL);
        var count = (VariableDeclarationModel) source.createVariable("count", Integer.class, 0, VariableKind.LOCAL);
        var copyData = source.copyElements(List.of(
                source.createVariableNode(label, new Vector2f(), null, null),
                source.createVariableNode(count, new Vector2f(0, 100), null, null)), provider);

        // only int is a variable type there
        var target = new AnnotatedOtherGraph().graphModel;
        var result = target.pasteElementsWithMap(copyData, new Vector2f());
        assertEq(helper, "pasted count", 1, result.elements().size());
        assertEq(helper, "target variables", 1, countVariables(target));
        assertEq(helper, "skipped count", 1, result.skipped().size());
        if (!result.skipped().isEmpty() && !result.skipped().get(0).getString().equals("label")) {
            helper.fail("expected 'label' to be reported as skipped, got " + result.skipped().get(0).getString());
            return;
        }
        helper.succeed();
    }

    private static void crossGraphPasteNamesFollowRenames(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var speed = (VariableDeclarationModel) source.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
        var copyData = source.copyElements(List.of(source.createVariableNode(speed, new Vector2f(), null, null)), provider);

        // renamed to the pasted name, with another type: the paste must not add a second 'speed'
        var renamedTo = new TestGraph().graphModel;
        ((VariableDeclarationModel) renamedTo.createVariable("count", int.class, 0, VariableKind.LOCAL)).setName("speed");
        var created = ((VariableNodeModel) renamedTo.pasteElements(copyData, new Vector2f()).get(0)).getVariableDeclarationModel();
        var speeds = renamedTo.getGraphVariableModels().stream()
                .filter(Objects::nonNull).filter(variable -> variable.getName().equals("speed")).count();
        if (created == null || speeds != 1) {
            helper.fail("expected one 'speed' after the paste, got " + speeds);
            return;
        }

        // renamed away from it: the pasted variable keeps its own name
        var renamedFrom = new TestGraph().graphModel;
        ((VariableDeclarationModel) renamedFrom.createVariable("speed", int.class, 0, VariableKind.LOCAL)).setName("count");
        var kept = ((VariableNodeModel) renamedFrom.pasteElements(copyData, new Vector2f()).get(0)).getVariableDeclarationModel();
        if (kept == null || !kept.getName().equals("speed")) {
            helper.fail("expected the pasted variable to keep 'speed', got " + (kept == null ? "null" : kept.getName()));
            return;
        }
        helper.succeed();
    }

    private static void pasteForeignLocalSubgraphKeepsItsType(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var source = new TestGraph().graphModel;
        var sub = source.createLocalSubgraphInstance(AnnotatedOtherGraph.class);
        source.addLocalSubgraph(sub);
        var subNode = source.createNodeWithType(SubgraphNodeModel.class, "sub", new Vector2f(), null,
                n -> n.setLocalSubgraph(sub), SpawnFlags.DEFAULT);
        var copyData = source.copyElements(List.of(subNode), provider);

        var accepting = new TestGraph().graphModel;
        var pasted = accepting.pasteElements(copyData, new Vector2f());
        assertEq(helper, "accepting: pasted count", 1, pasted.size());
        if (!(((SubgraphNodeModel) pasted.get(0)).getSubgraphModel() instanceof CustomGraphModelImpl inner)
                || !(inner.getGraph() instanceof AnnotatedOtherGraph)) {
            helper.fail("pasted local subgraph lost its foreign type");
            return;
        }

        var refusing = new ModFilteredTestGraph().graphModel;
        var result = refusing.pasteElementsWithMap(copyData, new Vector2f());
        assertEq(helper, "refusing: pasted count", 0, result.elements().size());
        assertEq(helper, "refusing: skipped count", 1, result.skipped().size());
        assertEq(helper, "refusing: local subgraphs", 0,
                refusing.getLocalSubGraphs() == null ? 0 : (int) refusing.getLocalSubGraphs().stream().filter(Objects::nonNull).count());
        helper.succeed();
    }

    // --- Helpers ---

    private static int countNodes(GraphModel graphModel) {
        return (int) graphModel.getNodeModels().stream().filter(Objects::nonNull).count();
    }

    private static int countWires(GraphModel graphModel) {
        return (int) graphModel.getWireModels().stream().filter(Objects::nonNull).count();
    }

    private static int countVariables(GraphModel graphModel) {
        return (int) graphModel.getGraphVariableModels().stream().filter(Objects::nonNull).count();
    }

    private static void assertEq(GameTestHelper helper, String label, int expected, int actual) {
        if (expected != actual) {
            helper.fail(label + ": expected " + expected + ", got " + actual);
        }
    }
}
