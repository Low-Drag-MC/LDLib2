package com.lowdragmc.lowdraglib2.test.gametest.nodegraph;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandleHelpers;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.Constant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.TypeConstant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ConstantNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.CustomNodeModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeOption;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModel;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.EvAccessorFloatNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TypeCodecTestNode;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.UUID;

/**
 * A type's own codec ({@link TypeHandleHelpers#setCustomCodec}) reaches every constant of the type —
 * including the ones no builder ever touches — while a port's codec still wins, and types without
 * one keep the accessor path untouched.
 *
 * <p>{@link TypeCodecTestNode#WIDE} resolves to {@code Integer} (so it has an accessor) but also carries strings, the
 * shape of a handle that stands for several classes behind one.</p>
 */
public final class TypeCodecGameTest {
    private static final String TYPE_CODEC_KEEPS_A_VARIABLE_INITIAL_VALUE = "type_codec_type_codec_keeps_a_variable_initial_value";
    private static final String TYPE_CODEC_KEEPS_A_CONSTANT_NODE_VALUE = "type_codec_type_codec_keeps_a_constant_node_value";
    private static final String TYPE_CODEC_REACHES_PORTS_AND_A_PORT_CODEC_WINS = "type_codec_type_codec_reaches_ports_and_a_port_codec_wins";
    private static final String TYPE_CODEC_READS_AND_WRITES_WHAT_THE_ACCESSOR_DID = "type_codec_type_codec_reads_and_writes_what_the_accessor_did";
    private static final String TYPE_WITHOUT_CODEC_KEEPS_THE_ACCESSOR_PATH = "type_codec_type_without_codec_keeps_the_accessor_path";

    private TypeCodecGameTest() {
    }

    static void registerFunctions() {
        NodeGraphGameTests.registerFunction(TYPE_CODEC_KEEPS_A_VARIABLE_INITIAL_VALUE, TypeCodecGameTest::typeCodecKeepsAVariableInitialValue);
        NodeGraphGameTests.registerFunction(TYPE_CODEC_KEEPS_A_CONSTANT_NODE_VALUE, TypeCodecGameTest::typeCodecKeepsAConstantNodeValue);
        NodeGraphGameTests.registerFunction(TYPE_CODEC_REACHES_PORTS_AND_A_PORT_CODEC_WINS, TypeCodecGameTest::typeCodecReachesPortsAndAPortCodecWins);
        NodeGraphGameTests.registerFunction(TYPE_CODEC_READS_AND_WRITES_WHAT_THE_ACCESSOR_DID, TypeCodecGameTest::typeCodecReadsAndWritesWhatTheAccessorDid);
        NodeGraphGameTests.registerFunction(TYPE_WITHOUT_CODEC_KEEPS_THE_ACCESSOR_PATH, TypeCodecGameTest::typeWithoutCodecKeepsTheAccessorPath);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = NodeGraphGameTests.defaultTestData(environment, "empty");
        NodeGraphGameTests.registerFunctionTest(event, TYPE_CODEC_KEEPS_A_VARIABLE_INITIAL_VALUE, NodeGraphGameTests.functionKey(TYPE_CODEC_KEEPS_A_VARIABLE_INITIAL_VALUE), testData);
        NodeGraphGameTests.registerFunctionTest(event, TYPE_CODEC_KEEPS_A_CONSTANT_NODE_VALUE, NodeGraphGameTests.functionKey(TYPE_CODEC_KEEPS_A_CONSTANT_NODE_VALUE), testData);
        NodeGraphGameTests.registerFunctionTest(event, TYPE_CODEC_REACHES_PORTS_AND_A_PORT_CODEC_WINS, NodeGraphGameTests.functionKey(TYPE_CODEC_REACHES_PORTS_AND_A_PORT_CODEC_WINS), testData);
        NodeGraphGameTests.registerFunctionTest(event, TYPE_CODEC_READS_AND_WRITES_WHAT_THE_ACCESSOR_DID, NodeGraphGameTests.functionKey(TYPE_CODEC_READS_AND_WRITES_WHAT_THE_ACCESSOR_DID), testData);
        NodeGraphGameTests.registerFunctionTest(event, TYPE_WITHOUT_CODEC_KEEPS_THE_ACCESSOR_PATH, NodeGraphGameTests.functionKey(TYPE_WITHOUT_CODEC_KEEPS_THE_ACCESSOR_PATH), testData);
    }

    /** A variable's initial value is decoded in phase 1 only — the type's codec is the only codec it ever sees. */
    private static void typeCodecKeepsAVariableInitialValue(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var variable = (VariableDeclarationModel) graph.graphModel.createVariable("v", TypeCodecTestNode.WIDE, "far", VariableKind.LOCAL);

        var loaded = new TestGraph();
        GraphSerializationGameTest.deserializeGraph(loaded.graphModel, GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), provider);
        VariableDeclarationModel restored = null;
        for (var v : loaded.graphModel.getGraphVariableModels()) {
            if (v != null && v.getUid().equals(variable.getUid())) restored = (VariableDeclarationModel) v;
        }
        if (restored == null || restored.getInitializationModel() == null) { helper.fail("variable or its initial value missing"); return; }
        if (!expect(helper, "variable", "far", restored.getInitializationModel())) return;
        helper.succeed();
    }

    /** A constant node is likewise decoded in phase 1 only. */
    private static void typeCodecKeepsAConstantNodeValue(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var node = graph.graphModel.createConstantNode("c", new Vector2f(0, 0), TypeCodecTestNode.WIDE, "far");

        var loaded = new TestGraph();
        GraphSerializationGameTest.deserializeGraph(loaded.graphModel, GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), provider);
        ConstantNodeModel restored = null;
        for (var n : loaded.graphModel.getNodeModels()) {
            if (n instanceof ConstantNodeModel cn && cn.getUid().equals(node.getNodeModel().getUid())) restored = cn;
        }
        if (restored == null || restored.getConstant() == null) { helper.fail("constant node or its constant missing"); return; }
        if (!expect(helper, "constant node", "far", restored.getConstant())) return;
        helper.succeed();
    }

    private static final String[] PORTS = {"plain", "defaulted", "own_codec", NodeOption.PORT_ID_PREFIX + "wide_option"};

    /**
     * Port constants: without builder state (phase 1 is final), with a builder default but no codec
     * (the builder must not clear the type's codec), and with the port's own codec (which wins). An
     * option with a builder default goes through the option builder's callback, which must keep it too.
     */
    private static void typeCodecReachesPortsAndAPortCodecWins(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var node = graph.graphModel.createNodeModel(new TypeCodecTestNode(), new Vector2f(0, 0));
        for (var port : PORTS) {
            var constant = node.getInputConstantsById().get(port);
            if (constant == null) { helper.fail(port + " constant missing"); return; }
            constant.setValue("far-" + port);
        }

        CompoundTag saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
        if (!Objects.equals(StringTag.valueOf("far-plain"), portValueTag(saved, "plain"))) {
            helper.fail("plain port not written by the type codec: " + portValueTag(saved, "plain")); return;
        }
        if (!(portValueTag(saved, "own_codec") instanceof CompoundTag own) || !"far-own_codec".equals(own.getStringOr("own", ""))) {
            helper.fail("own_codec port not written by the port codec: " + portValueTag(saved, "own_codec")); return;
        }

        var loaded = new TestGraph();
        GraphSerializationGameTest.deserializeGraph(loaded.graphModel, saved, provider);
        CustomNodeModelImpl restored = find(loaded, node.getUid());
        if (restored == null) { helper.fail("node not found after deserialize"); return; }
        for (var port : PORTS) {
            var constant = restored.getInputConstantsById().get(port);
            if (constant == null) { helper.fail(port + " constant missing after deserialize"); return; }
            if (!expect(helper, port, "far-" + port, constant)) return;
        }
        helper.succeed();
    }

    /**
     * A value of the resolved class writes the same tag the accessor did, and a tag the accessor
     * wrote before the type had a codec still reads — graphs saved earlier keep loading.
     */
    private static void typeCodecReadsAndWritesWhatTheAccessorDid(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var viaAccessor = new TypeConstant();
        viaAccessor.init(TypeHandleHelpers.fromType(Integer.class));
        viaAccessor.setValue(5);
        var viaCodec = new TypeConstant();
        viaCodec.init(TypeCodecTestNode.WIDE);
        viaCodec.setValue(5);
        var accessorTag = TypeConstant.serializeConstant(viaAccessor, provider).get("value");
        var codecTag = TypeConstant.serializeConstant(viaCodec, provider).get("value");
        if (!Objects.equals(IntTag.valueOf(5), accessorTag) || !Objects.equals(accessorTag, codecTag)) {
            helper.fail("accessor wrote " + accessorTag + ", type codec wrote " + codecTag); return;
        }

        var old = new CompoundTag();
        old.putString("type", TypeCodecTestNode.WIDE.getIdentification());
        old.put("value", IntTag.valueOf(7));
        var read = TypeConstant.deserializeConstant(old, provider);
        if (read == null) { helper.fail("old tag did not decode"); return; }
        if (!expect(helper, "old tag", 7, read)) return;
        if (viaCodec.copy().getCustomCodec() != TypeCodecTestNode.WIDE_CODEC) { helper.fail("a copy lost the type's codec"); return; }
        helper.succeed();
    }

    /** Types without a codec are untouched: no codec on their constants, so the accessor path runs as before. */
    private static void typeWithoutCodecKeepsTheAccessorPath(GameTestHelper helper) {
        var constant = new TypeConstant();
        constant.init(TypeHandleHelpers.fromType(Integer.class));
        if (constant.getCustomCodec() != null) { helper.fail("a type without a codec got one"); return; }
        var node = new TestGraph().graphModel.createNodeModel(new EvAccessorFloatNode(), new Vector2f(0, 0));
        var port = node.getInputConstantsById().get("port");
        if (port == null || port.getCustomCodec() != null) { helper.fail("an accessor port got a codec: " + port); return; }
        helper.succeed();
    }

    private static boolean expect(GameTestHelper helper, String what, Object expected, Constant constant) {
        if (constant.isDeserializeFailed()) { helper.fail(what + " flagged deserializeFailed"); return false; }
        if (!Objects.equals(expected, constant.getValue())) {
            helper.fail(what + ": expected " + expected + ", got " + constant.getValue());
            return false;
        }
        return true;
    }

    private static Tag portValueTag(CompoundTag graphTag, String portId) {
        var inner = graphTag.contains("_additional") ? graphTag.getCompoundOrEmpty("_additional") : graphTag;
        var nodes = inner.getListOrEmpty("nodes");
        for (int i = 0; i < nodes.size(); i++) {
            var nodeTag = nodes.getCompoundOrEmpty(i);
            if (!TypeCodecTestNode.class.getName().equals(nodeTag.getStringOr("nodeClass", ""))) continue;
            return nodeTag.getCompoundOrEmpty("_additional").getCompoundOrEmpty("inputConstants").getCompoundOrEmpty(portId).get("value");
        }
        return null;
    }

    private static CustomNodeModelImpl find(TestGraph graph, UUID uid) {
        for (var n : graph.graphModel.getNodeModels()) {
            if (n instanceof CustomNodeModelImpl cn && cn.getUid().equals(uid)) return cn;
        }
        return null;
    }
}
