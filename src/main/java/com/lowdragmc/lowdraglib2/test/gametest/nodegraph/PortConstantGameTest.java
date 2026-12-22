package com.lowdragmc.lowdraglib2.test.gametest.nodegraph;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.Constant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.SubPortCustomConstant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.TypeConstant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.CustomNodeModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeOption;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.PortModel;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.EvAccessorFloatNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.NarrowingPortTestNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.NarrowingTestGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.OptionSettingsTestNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.RetypedPortTestNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TypeCodecTestNode;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.joml.Vector2f;

import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Port constants kept in step with the node's definition: a port whose options retype it or change its settings,
 * a value its new type cannot hold, and copies of constants.
 */
public final class PortConstantGameTest {
    private static final String A_RETYPED_PORT_KEEPS_ITS_SETTINGS = "port_constant_a_retyped_port_keeps_its_settings";
    private static final String A_PORTS_SETTINGS_FOLLOW_ITS_OPTIONS = "port_constant_a_ports_settings_follow_its_options";
    private static final String A_VALUE_SAVED_BEFORE_THE_PORT_HAD_A_CODEC_STILL_LOADS = "port_constant_a_value_saved_before_the_port_had_a_codec_still_loads";
    private static final String A_SAVED_DEFAULT_THE_CODEC_REJECTS_IS_LEFT_BEHIND = "port_constant_a_saved_default_the_codec_rejects_is_left_behind";
    private static final String A_SAVED_DEFAULT_THAT_CANNOT_BE_READ_COSTS_THE_PORT_NOTHING = "port_constant_a_saved_default_that_cannot_be_read_costs_the_port_nothing";
    private static final String A_WIDENED_PORT_KEEPS_WHAT_THE_GRAPH_CONVERTS = "port_constant_a_widened_port_keeps_what_the_graph_converts";
    private static final String A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_IN_SESSION = "port_constant_a_value_the_narrowed_port_cannot_hold_is_adapted_in_session";
    private static final String A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_ON_LOAD = "port_constant_a_value_the_narrowed_port_cannot_hold_is_adapted_on_load";
    private static final String A_RETYPED_OPTION_STILL_REDEFINES_THE_NODE = "port_constant_a_retyped_option_still_redefines_the_node";
    private static final String A_PORT_RETYPED_FROM_OUTSIDE_THE_DEFINITION_IS_REDEFINED = "port_constant_a_port_retyped_from_outside_the_definition_is_redefined";
    private static final String A_COPY_HOLDS_ITS_OWN_VALUE_AND_KEEPS_THE_SETTINGS = "port_constant_a_copy_holds_its_own_value_and_keeps_the_settings";
    private static final String A_LISTENER_MAY_REPLACE_THE_LISTENERS_WHILE_NOTIFIED = "port_constant_a_listener_may_replace_the_listeners_while_notified";

    private PortConstantGameTest() {
    }

    static void registerFunctions() {
        NodeGraphGameTests.registerFunction(A_RETYPED_PORT_KEEPS_ITS_SETTINGS, PortConstantGameTest::aRetypedPortKeepsItsSettings);
        NodeGraphGameTests.registerFunction(A_PORTS_SETTINGS_FOLLOW_ITS_OPTIONS, PortConstantGameTest::aPortsSettingsFollowItsOptions);
        NodeGraphGameTests.registerFunction(A_VALUE_SAVED_BEFORE_THE_PORT_HAD_A_CODEC_STILL_LOADS, PortConstantGameTest::aValueSavedBeforeThePortHadACodecStillLoads);
        NodeGraphGameTests.registerFunction(A_SAVED_DEFAULT_THE_CODEC_REJECTS_IS_LEFT_BEHIND, PortConstantGameTest::aSavedDefaultTheCodecRejectsIsLeftBehind);
        NodeGraphGameTests.registerFunction(A_SAVED_DEFAULT_THAT_CANNOT_BE_READ_COSTS_THE_PORT_NOTHING, PortConstantGameTest::aSavedDefaultThatCannotBeReadCostsThePortNothing);
        NodeGraphGameTests.registerFunction(A_WIDENED_PORT_KEEPS_WHAT_THE_GRAPH_CONVERTS, PortConstantGameTest::aWidenedPortKeepsWhatTheGraphConverts);
        NodeGraphGameTests.registerFunction(A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_IN_SESSION, PortConstantGameTest::aValueTheNarrowedPortCannotHoldIsAdaptedInSession);
        NodeGraphGameTests.registerFunction(A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_ON_LOAD, PortConstantGameTest::aValueTheNarrowedPortCannotHoldIsAdaptedOnLoad);
        NodeGraphGameTests.registerFunction(A_RETYPED_OPTION_STILL_REDEFINES_THE_NODE, PortConstantGameTest::aRetypedOptionStillRedefinesTheNode);
        NodeGraphGameTests.registerFunction(A_PORT_RETYPED_FROM_OUTSIDE_THE_DEFINITION_IS_REDEFINED, PortConstantGameTest::aPortRetypedFromOutsideTheDefinitionIsRedefined);
        NodeGraphGameTests.registerFunction(A_COPY_HOLDS_ITS_OWN_VALUE_AND_KEEPS_THE_SETTINGS, PortConstantGameTest::aCopyHoldsItsOwnValueAndKeepsTheSettings);
        NodeGraphGameTests.registerFunction(A_LISTENER_MAY_REPLACE_THE_LISTENERS_WHILE_NOTIFIED, PortConstantGameTest::aListenerMayReplaceTheListenersWhileNotified);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = NodeGraphGameTests.defaultTestData(environment, "empty");
        NodeGraphGameTests.registerFunctionTest(event, A_RETYPED_PORT_KEEPS_ITS_SETTINGS, NodeGraphGameTests.functionKey(A_RETYPED_PORT_KEEPS_ITS_SETTINGS), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_PORTS_SETTINGS_FOLLOW_ITS_OPTIONS, NodeGraphGameTests.functionKey(A_PORTS_SETTINGS_FOLLOW_ITS_OPTIONS), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_VALUE_SAVED_BEFORE_THE_PORT_HAD_A_CODEC_STILL_LOADS, NodeGraphGameTests.functionKey(A_VALUE_SAVED_BEFORE_THE_PORT_HAD_A_CODEC_STILL_LOADS), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_SAVED_DEFAULT_THE_CODEC_REJECTS_IS_LEFT_BEHIND, NodeGraphGameTests.functionKey(A_SAVED_DEFAULT_THE_CODEC_REJECTS_IS_LEFT_BEHIND), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_SAVED_DEFAULT_THAT_CANNOT_BE_READ_COSTS_THE_PORT_NOTHING, NodeGraphGameTests.functionKey(A_SAVED_DEFAULT_THAT_CANNOT_BE_READ_COSTS_THE_PORT_NOTHING), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_WIDENED_PORT_KEEPS_WHAT_THE_GRAPH_CONVERTS, NodeGraphGameTests.functionKey(A_WIDENED_PORT_KEEPS_WHAT_THE_GRAPH_CONVERTS), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_IN_SESSION, NodeGraphGameTests.functionKey(A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_IN_SESSION), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_ON_LOAD, NodeGraphGameTests.functionKey(A_VALUE_THE_NARROWED_PORT_CANNOT_HOLD_IS_ADAPTED_ON_LOAD), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_RETYPED_OPTION_STILL_REDEFINES_THE_NODE, NodeGraphGameTests.functionKey(A_RETYPED_OPTION_STILL_REDEFINES_THE_NODE), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_PORT_RETYPED_FROM_OUTSIDE_THE_DEFINITION_IS_REDEFINED, NodeGraphGameTests.functionKey(A_PORT_RETYPED_FROM_OUTSIDE_THE_DEFINITION_IS_REDEFINED), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_COPY_HOLDS_ITS_OWN_VALUE_AND_KEEPS_THE_SETTINGS, NodeGraphGameTests.functionKey(A_COPY_HOLDS_ITS_OWN_VALUE_AND_KEEPS_THE_SETTINGS), testData);
        NodeGraphGameTests.registerFunctionTest(event, A_LISTENER_MAY_REPLACE_THE_LISTENERS_WHILE_NOTIFIED, NodeGraphGameTests.functionKey(A_LISTENER_MAY_REPLACE_THE_LISTENERS_WHILE_NOTIFIED), testData);
    }


    /**
     * A port retyped in-session gets a fresh constant under its new handle that keeps the value and the port's
     * own settings — codec, default, not-saved — rather than gaining them only at the next load.
     */
    private static void aRetypedPortKeepsItsSettings(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var node = graph.graphModel.createNodeModel(new RetypedPortTestNode(), new Vector2f(0, 0));
        node.getInputConstantsById().get("coded").setValue("kept");

        setOption(node, RetypedPortTestNode.OPTION, true);

        if (!Objects.equals(RetypedPortTestNode.TAGGED, node.getInputsById().get("coded").getDataTypeHandle())) {
            helper.fail("the option did not retype the port"); return;
        }
        var coded = node.getInputConstantsById().get("coded");
        if (!Objects.equals(RetypedPortTestNode.TAGGED, coded.getTypeHandle())) {
            helper.fail("the constant was not rebuilt under the new handle: " + coded.getTypeHandle()); return;
        }
        if (!"kept".equals(coded.getValue())) { helper.fail("the value was not carried over: " + coded.getValue()); return; }
        if (coded.getCustomCodec() != TypeCodecTestNode.OWN_CODEC) { helper.fail("the port's codec was lost: " + coded.getCustomCodec()); return; }
        if (!"d".equals(coded.getDefaultValue())) { helper.fail("the port's default was lost: " + coded.getDefaultValue()); return; }
        var notSaved = node.getInputConstantsById().get("not_saved");
        if (!Objects.equals(RetypedPortTestNode.TAGGED, notSaved.getTypeHandle())) {
            helper.fail("the not-saved constant was not rebuilt: " + notSaved.getTypeHandle()); return;
        }
        if (notSaved.isSerializationEnabled()) { helper.fail("the not-saved port would be saved"); return; }

        CompoundTag saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
        if (!(valueTag(saved, RetypedPortTestNode.class, "coded") instanceof CompoundTag own) || !"kept".equals(own.getStringOr("own", ""))) {
            helper.fail("saved without the port's codec: " + valueTag(saved, RetypedPortTestNode.class, "coded")); return;
        }
        var reloaded = reload(provider, saved, new TestGraph(), node.getUid());
        if (reloaded == null) { helper.fail("node not found after reload"); return; }
        if (!expect(helper, "reloaded", "kept", reloaded.getInputConstantsById().get("coded"))) return;
        helper.succeed();
    }

    /**
     * A port whose options change its codec or whether it is saved, its type unchanged, keeps its constant and
     * value while the settings follow — so what is saved is what the port now reads back.
     */
    private static void aPortsSettingsFollowItsOptions(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var node = graph.graphModel.createNodeModel(new OptionSettingsTestNode(), new Vector2f(0, 0));
        var p = node.getInputConstantsById().get("p");
        p.setValue("abc");

        setOption(node, OptionSettingsTestNode.CODED, true);
        if (node.getInputConstantsById().get("p") != p) { helper.fail("a settings change replaced the constant"); return; }
        if (p.getCustomCodec() != TypeCodecTestNode.OWN_CODEC) { helper.fail("the codec the option asks for is missing: " + p.getCustomCodec()); return; }
        var saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
        if (!(valueTag(saved, OptionSettingsTestNode.class, "p") instanceof CompoundTag own) || !"abc".equals(own.getStringOr("own", ""))) {
            helper.fail("coded, saved as " + valueTag(saved, OptionSettingsTestNode.class, "p")); return;
        }
        var reloaded = reload(provider, saved, new TestGraph(), node.getUid());
        if (reloaded == null) { helper.fail("node not found after reload"); return; }
        if (!expect(helper, "coded, reloaded", "abc", reloaded.getInputConstantsById().get("p"))) return;

        setOption(node, OptionSettingsTestNode.CODED, false);
        if (p.getCustomCodec() != null) { helper.fail("the codec outlived its option: " + p.getCustomCodec()); return; }
        if (!Objects.equals(StringTag.valueOf("abc"), valueTag(GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), OptionSettingsTestNode.class, "p"))) {
            helper.fail("uncoded, saved as " + valueTag(GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), OptionSettingsTestNode.class, "p")); return;
        }

        setOption(node, OptionSettingsTestNode.NOT_SAVED, true);
        if (p.isSerializationEnabled()) { helper.fail("the not-saved option left the port saved"); return; }
        if (!"abc".equals(p.getValue())) { helper.fail("turning saving off changed the live value: " + p.getValue()); return; }
        var pTag = constantTag(GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), OptionSettingsTestNode.class, "p");
        if (!pTag.contains("type") || pTag.contains("value")) { helper.fail("a not-saved port wrote " + pTag); return; }

        setOption(node, OptionSettingsTestNode.NOT_SAVED, false);
        if (!Objects.equals(StringTag.valueOf("abc"), valueTag(GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), OptionSettingsTestNode.class, "p"))) {
            helper.fail("saved again as " + valueTag(GraphSerializationGameTest.serializeGraph(graph.graphModel, provider), OptionSettingsTestNode.class, "p")); return;
        }

        setOption(node, OptionSettingsTestNode.DEFAULTED, true);
        if (!"dflt".equals(p.getDefaultValue()) || !"abc".equals(p.getValue())) {
            helper.fail("defaulted, the port's default is " + p.getDefaultValue() + " and its value " + p.getValue()); return;
        }
        setOption(node, OptionSettingsTestNode.DEFAULTED, false);
        if ("dflt".equals(p.getDefaultValue())) { helper.fail("the default outlived its option"); return; }
        if (node.getInputConstantsById().get("p") != p) { helper.fail("the constant was replaced on the way"); return; }
        helper.succeed();
    }

    /**
     * A value saved before its port had a codec, in its type's own form, still loads once the port has one — with
     * the type unchanged or changed, and over the port's default — rather than failing and costing the port its
     * wires; saved again, it is in the codec's form. One the codec rejects still fails.
     */
    private static void aValueSavedBeforeThePortHadACodecStillLoads(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var settings = graph.graphModel.createNodeModel(new OptionSettingsTestNode(), new Vector2f(0, 0));
        settings.getInputConstantsById().get("p").setValue("abc");
        var retyped = graph.graphModel.createNodeModel(new RetypedPortTestNode(), new Vector2f(200, 0));
        retyped.getInputConstantsById().get("gains_codec").setValue("x");
        var saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
        if (!setSavedOption(helper, saved, OptionSettingsTestNode.class, OptionSettingsTestNode.CODED, true)) return;
        if (!setSavedOption(helper, saved, OptionSettingsTestNode.class, OptionSettingsTestNode.DEFAULTED, true)) return;
        if (!setSavedOption(helper, saved, RetypedPortTestNode.class, RetypedPortTestNode.OPTION, true)) return;

        var target = new TestGraph();
        GraphSerializationGameTest.deserializeGraph(target.graphModel, saved, provider);
        var loadedSettings = find(target, settings.getUid());
        var loadedRetyped = find(target, retyped.getUid());
        if (loadedSettings == null || loadedRetyped == null) { helper.fail("nodes not found after load"); return; }
        var p = loadedSettings.getInputConstantsById().get("p");
        if (!expect(helper, "the same type", "abc", p)) return;
        if (p.getCustomCodec() != TypeCodecTestNode.OWN_CODEC) { helper.fail("the port's codec is missing: " + p.getCustomCodec()); return; }
        if (!"dflt".equals(p.getDefaultValue())) { helper.fail("the port's default is the save's: " + p.getDefaultValue()); return; }
        var gains = loadedRetyped.getInputConstantsById().get("gains_codec");
        if (!expect(helper, "retyped", "x", gains)) return;
        if (!Objects.equals(RetypedPortTestNode.TAGGED, gains.getTypeHandle()) || gains.getCustomCodec() != TypeCodecTestNode.OWN_CODEC) {
            helper.fail("the retyped port's constant is " + gains.getTypeHandle() + ", " + gains.getCustomCodec()); return;
        }
        var resaved = GraphSerializationGameTest.serializeGraph(target.graphModel, provider);
        if (!(valueTag(resaved, OptionSettingsTestNode.class, "p") instanceof CompoundTag own) || !"abc".equals(own.getStringOr("own", ""))) {
            helper.fail("saved again as " + valueTag(resaved, OptionSettingsTestNode.class, "p")); return;
        }

        // one codec checks both ways, the other only what it reads
        for (var option : new String[] {OptionSettingsTestNode.LIMITED, OptionSettingsTestNode.READ_LIMITED}) {
            for (var value : new String[] {"abc", "toolong"}) {
                var what = "\"" + value + "\" under " + option;
                var limitedGraph = new TestGraph();
                var limited = limitedGraph.graphModel.createNodeModel(new OptionSettingsTestNode(), new Vector2f(0, 0));
                limited.getInputConstantsById().get("p").setValue(value);
                var limitedSaved = GraphSerializationGameTest.serializeGraph(limitedGraph.graphModel, provider);
                if (!setSavedOption(helper, limitedSaved, OptionSettingsTestNode.class, option, true)) return;
                var loaded = reload(provider, limitedSaved, new TestGraph(), limited.getUid());
                if (loaded == null) { helper.fail("node not found after load"); return; }
                var limitedP = loaded.getInputConstantsById().get("p");
                if (value.length() <= 3) {
                    if (!expect(helper, what, value, limitedP)) return;
                    continue;
                }
                if (!limitedP.isDeserializeFailed()) { helper.fail(what + " is not flagged"); return; }
                // as one that could not be read at all: the port's default stands in
                if (!Objects.equals(limitedP.getDefaultValue(), limitedP.getValue())) { helper.fail(what + " still holds " + limitedP.getValue()); return; }
                loaded.getInputsById().get("p").setValue("ok");
                if (!expect(helper, what + ", then set", "ok", limitedP)) return;
            }
        }
        helper.succeed();
    }

    /**
     * A port's default is its definition's, never the save's: a saved default its codec now rejects costs the port
     * nothing.
     */
    private static void aSavedDefaultTheCodecRejectsIsLeftBehind(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var node = graph.graphModel.createNodeModel(new OptionSettingsTestNode(), new Vector2f(0, 0));
        setOption(node, OptionSettingsTestNode.DEFAULTED, true);
        node.getInputConstantsById().get("p").setValue("abc");
        var saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
        if (!"dflt".equals(constantTag(saved, OptionSettingsTestNode.class, "p").getStringOr("defaultValue", ""))) {
            helper.fail("the default was not saved: " + constantTag(saved, OptionSettingsTestNode.class, "p")); return;
        }
        if (!setSavedOption(helper, saved, OptionSettingsTestNode.class, OptionSettingsTestNode.DEFAULTED, false)) return;
        if (!setSavedOption(helper, saved, OptionSettingsTestNode.class, OptionSettingsTestNode.LIMITED, true)) return;

        var loaded = reload(provider, saved, new TestGraph(), node.getUid());
        if (loaded == null) { helper.fail("node not found after load"); return; }
        var p = loaded.getInputConstantsById().get("p");
        if (!expect(helper, "the value", "abc", p)) return;
        if (!Objects.equals(TypeHandles.STRING.getDefaultValue(), p.getDefaultValue())) {
            helper.fail("the port's default is " + p.getDefaultValue()); return;
        }
        helper.succeed();
    }

    /**
     * Nor does a saved default that cannot be read at all, on a port with no builder settings or one that gained a
     * codec since: the value is read, and the default is the definition's. A stale one that can be read is left behind
     * as well.
     */
    private static void aSavedDefaultThatCannotBeReadCostsThePortNothing(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var unreadable = new CompoundTag();
        unreadable.putInt("not", 1);
        for (var coded : new boolean[] {false, true}) {
            for (var savedDefault : new Tag[] {unreadable, StringTag.valueOf("stale")}) {
                var what = (coded ? "gained a codec" : "plain") + ", saved default " + savedDefault;
                var graph = new TestGraph();
                var node = graph.graphModel.createNodeModel(new OptionSettingsTestNode(), new Vector2f(0, 0));
                node.getInputConstantsById().get("p").setValue("abc");
                var saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
                var p = constantTag(saved, OptionSettingsTestNode.class, "p");
                p.put("defaultValue", savedDefault);
                var phase1 = TypeConstant.deserializeConstant(p, provider);
                if (phase1 == null || phase1.isDeserializeFailed() != (savedDefault == unreadable)) {
                    helper.fail(what + ": read on its own as " + (phase1 == null ? null : phase1.isDeserializeFailed())); return;
                }
                if (coded && !setSavedOption(helper, saved, OptionSettingsTestNode.class, OptionSettingsTestNode.CODED, true)) return;

                var loaded = reload(provider, saved, new TestGraph(), node.getUid());
                if (loaded == null) { helper.fail("node not found after load"); return; }
                var loadedP = loaded.getInputConstantsById().get("p");
                if (!expect(helper, what, "abc", loadedP)) return;
                if (!Objects.equals(TypeHandles.STRING.getDefaultValue(), loadedP.getDefaultValue())) {
                    helper.fail(what + ": the port's default is " + loadedP.getDefaultValue()); return;
                }
            }
        }
        helper.succeed();
    }

    /**
     * A port retyped to a type its old constant cannot stand in for keeps the value only as the graph converts it,
     * even one the new type could hold as it is: an "any" port would otherwise hold a value it can neither show
     * nor save.
     */
    private static void aWidenedPortKeepsWhatTheGraphConverts(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        for (var expected : new Object[] {1.5f, 2d}) {
            var graph = expected.equals(1.5f) ? new NarrowingTestGraph() : new TestGraph();
            var where = graph.getClass().getSimpleName();
            var node = graph.graphModel.createNodeModel(new NarrowingPortTestNode(), new Vector2f(0, 0));
            setOption(node, NarrowingPortTestNode.NARROW, true);
            node.getInputConstantsById().get("n").setValue(1.5f);
            var saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
            if (!setSavedOption(helper, saved, NarrowingPortTestNode.class, NarrowingPortTestNode.NARROW, false)) return;

            setOption(node, NarrowingPortTestNode.NARROW, false);
            if (!widened(helper, where + ", in-session", node, expected)) return;
            var target = expected.equals(1.5f) ? new NarrowingTestGraph() : new TestGraph();
            var loaded = reload(provider, saved, target, node.getUid());
            if (loaded == null) { helper.fail("node not found after load"); return; }
            if (!widened(helper, where + ", on load", loaded, expected)) return;
        }
        helper.succeed();
    }

    /**
     * A port narrowed in-session to a type that cannot hold its value takes the graph's adaptation of it, or the
     * port's default when there is none or no value — never the old constant under the old type.
     */
    private static void aValueTheNarrowedPortCannotHoldIsAdaptedInSession(GameTestHelper helper) {
        if (!narrowInSession(helper, new NarrowingTestGraph(), 1.5d, 1.5f)) return;
        if (!narrowInSession(helper, new TestGraph(), 1.5d, 2f)) return;
        if (!narrowInSession(helper, new NarrowingTestGraph(), null, 2f)) return;
        helper.succeed();
    }

    /**
     * The same on load: a graph saved before the port narrowed, by a node whose code has since narrowed it. The
     * saved value is read as what it was saved as, so a float, which cannot read it, does not cost the port its wire.
     */
    private static void aValueTheNarrowedPortCannotHoldIsAdaptedOnLoad(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var source = graph.graphModel.createNodeModel(new EvAccessorFloatNode(), new Vector2f(0, 0));
        var node = graph.graphModel.createNodeModel(new NarrowingPortTestNode(), new Vector2f(200, 0));
        node.getInputConstantsById().get("n").setValue(1.5d);
        graph.graphModel.createWire(node.getInputsById().get("n"), source.getOutputsById().get("out"));
        var saved = GraphSerializationGameTest.serializeGraph(graph.graphModel, provider);
        if (!setSavedOption(helper, saved, NarrowingPortTestNode.class, NarrowingPortTestNode.NARROW, true)) return;

        for (var expected : new Object[] {1.5f, 2f}) {
            var target = expected.equals(1.5f) ? new NarrowingTestGraph() : new TestGraph();
            var where = "loaded into " + target.getClass().getSimpleName();
            var loaded = reload(provider, saved.copy(), target, node.getUid());
            if (loaded == null) { helper.fail("node not found after load"); return; }
            if (!narrowed(helper, where, loaded, expected)) return;
            if (loaded.getInputsById().get("n").getConnectedWires().size() != 1) { helper.fail(where + ": the wire was dropped"); return; }
        }
        helper.succeed();
    }

    /** An option its node's definition retypes is rebuilt like a port, and editing it still redefines the node. */
    private static void aRetypedOptionStillRedefinesTheNode(GameTestHelper helper) {
        var definition = new NarrowingPortTestNode();
        var node = new NarrowingTestGraph().graphModel.createNodeModel(definition, new Vector2f(0, 0));
        var id = NodeOption.PORT_ID_PREFIX + NarrowingPortTestNode.AMOUNT;
        node.getInputConstantsById().get(id).setValue(1.5d);
        definition.narrowAmount = true;
        node.defineNode();

        var amount = node.getInputConstantsById().get(id);
        if (!Objects.equals(TypeHandles.FLOAT, amount.getTypeHandle()) || !Objects.equals(1.5f, amount.getValue())) {
            helper.fail("the option became " + amount.getTypeHandle() + " holding " + amount.getValue()); return;
        }
        var before = definition.definitions;
        amount.notifyListeners();
        if (definition.definitions != before + 1) { helper.fail("editing the retyped option did not redefine the node"); return; }
        helper.succeed();
    }

    /**
     * A port retyped from outside the node's definition is redefined with the node: where the definition agrees the
     * port's constant is rebuilt under the new type with its settings and value, where it does not the definition's
     * type wins, and the options keep redefining the node.
     */
    private static void aPortRetypedFromOutsideTheDefinitionIsRedefined(GameTestHelper helper) {
        var node = new TestGraph().graphModel.createNodeModel(new RetypedPortTestNode(), new Vector2f(0, 0));
        node.getInputConstantsById().get("coded").setValue("kept");
        var optionPort = ((NodeOption) node.getNodeOptionById(RetypedPortTestNode.OPTION)).getPortModel();
        var optionType = optionPort.getDataTypeHandle();
        var codedPort = node.getInputsById().get("coded");
        var notSavedPort = node.getInputsById().get("not_saved");
        // the definition now asks for the tagged type, but nothing has redefined the node yet
        node.getInputConstantsById().get(NodeOption.PORT_ID_PREFIX + RetypedPortTestNode.OPTION).setValue(true);
        try {
            var hook = NodeModel.class.getDeclaredMethod("onPortDataTypeChanged", PortModel.class, TypeHandle.class, TypeHandle.class);
            hook.setAccessible(true);
            codedPort.setDataTypeHandle(RetypedPortTestNode.TAGGED);
            hook.invoke(node, codedPort, TypeHandles.STRING, RetypedPortTestNode.TAGGED);
            notSavedPort.setDataTypeHandle(TypeHandles.INT);
            hook.invoke(node, notSavedPort, RetypedPortTestNode.TAGGED, TypeHandles.INT);
            optionPort.setDataTypeHandle(TypeHandles.STRING);
            hook.invoke(node, optionPort, optionType, TypeHandles.STRING);
        } catch (InvocationTargetException e) {
            helper.fail("the hook threw " + e.getCause()); return;
        } catch (ReflectiveOperationException e) {
            helper.fail("could not reach the hook: " + e); return;
        }
        if (!Objects.equals(RetypedPortTestNode.TAGGED, notSavedPort.getDataTypeHandle()) || !Objects.equals(optionType, optionPort.getDataTypeHandle())) {
            helper.fail("the definition's types did not win: " + notSavedPort.getDataTypeHandle() + ", " + optionPort.getDataTypeHandle()); return;
        }
        var coded = node.getInputConstantsById().get("coded");
        if (!Objects.equals(RetypedPortTestNode.TAGGED, coded.getTypeHandle()) || coded.getCustomCodec() != TypeCodecTestNode.OWN_CODEC
                || !"d".equals(coded.getDefaultValue()) || !"kept".equals(coded.getValue())) {
            helper.fail("the port's constant became " + coded.getTypeHandle() + ", " + coded.getCustomCodec() + ", "
                    + coded.getDefaultValue() + ", " + coded.getValue()); return;
        }
        if (node.getInputConstantsById().get("not_saved").isSerializationEnabled()) { helper.fail("the not-saved port would be saved"); return; }
        setOption(node, RetypedPortTestNode.OPTION, false);
        if (!Objects.equals(TypeHandles.STRING, codedPort.getDataTypeHandle())) {
            helper.fail("the option no longer redefines the node"); return;
        }
        helper.succeed();
    }

    /** A copy holds its own value and keeps the settings: codec, not-saved, default. */
    private static void aCopyHoldsItsOwnValueAndKeepsTheSettings(GameTestHelper helper) {
        var typed = new TypeConstant();
        typed.init(TypeHandles.STRING);
        typed.setValue("original");
        typed.setDefaultValue("fallback");
        typed.setCustomCodec(TypeCodecTestNode.OWN_CODEC);
        typed.setSerializationEnabled(false);
        if (!copyKeeps(helper, "type constant", typed)) return;

        var node = new TestGraph().graphModel.createNodeModel(new RetypedPortTestNode(), new Vector2f(0, 0));
        Object[] field = {"original"};
        var sub = new SubPortCustomConstant(node.getInputsById().get("coded"), () -> field[0], v -> field[0] = v);
        sub.setDefaultValue("fallback");
        sub.setCustomCodec(TypeCodecTestNode.OWN_CODEC);
        sub.setSerializationEnabled(false);
        var copy = sub.copy();
        if (!"original".equals(field[0])) { helper.fail("copying overwrote the original with " + field[0]); return; }
        if (!copyKeeps(helper, "sub-port constant", sub)) return;
        copy.setValue("changed");
        if (!"original".equals(field[0])) { helper.fail("writing the copy wrote the original: " + field[0]); return; }
        if (!"changed".equals(copy.getValue())) { helper.fail("the copy did not take its value: " + copy.getValue()); return; }
        helper.succeed();
    }

    /** A listener that replaces the listeners, as an option redefining its node does, leaves the rest of the notify intact. */
    private static void aListenerMayReplaceTheListenersWhileNotified(GameTestHelper helper) {
        var constant = new TypeConstant();
        constant.init(TypeHandles.STRING);
        int[] calls = new int[3];
        constant.addListener(v -> {
            calls[0]++;
            constant.clearListeners();
            constant.addListener(w -> calls[2]++);
        });
        constant.addListener(v -> calls[1]++);
        try {
            constant.notifyListeners();
        } catch (RuntimeException e) {
            helper.fail("notifying threw " + e); return;
        }
        if (calls[0] != 1 || calls[1] != 1 || calls[2] != 0) {
            helper.fail("calls " + Arrays.toString(calls)); return;
        }
        constant.notifyListeners();
        if (calls[0] != 1 || calls[1] != 1 || calls[2] != 1) {
            helper.fail("after the replacement, calls " + Arrays.toString(calls)); return;
        }
        helper.succeed();
    }

    private static boolean narrowInSession(GameTestHelper helper, TestGraph graph, @Nullable Object value, Object expected) {
        var node = graph.graphModel.createNodeModel(new NarrowingPortTestNode(), new Vector2f(0, 0));
        node.getInputConstantsById().get("n").setValue(value);
        setOption(node, NarrowingPortTestNode.NARROW, true);
        return narrowed(helper, value + " in " + graph.getClass().getSimpleName(), node, expected);
    }

    private static boolean narrowed(GameTestHelper helper, String where, NodeModel node, Object expected) {
        var n = node.getInputConstantsById().get("n");
        if (!Objects.equals(TypeHandles.FLOAT, n.getTypeHandle())) {
            helper.fail(where + ": the constant kept the old type " + n.getTypeHandle()); return false;
        }
        if (n.isDeserializeFailed()) { helper.fail(where + ": flagged deserializeFailed"); return false; }
        if (!Objects.equals(expected, n.getValue())) {
            var got = n.getValue();
            helper.fail(where + ": expected " + expected + ", got " + got + (got == null ? "" : " (" + got.getClass().getSimpleName() + ")")); return false;
        }
        return true;
    }

    private static boolean widened(GameTestHelper helper, String where, NodeModel node, Object expected) {
        var n = node.getInputConstantsById().get("n");
        if (!Objects.equals(NarrowingPortTestNode.NUMBER, n.getTypeHandle())) {
            helper.fail(where + ": the constant kept the old type " + n.getTypeHandle()); return false;
        }
        return expect(helper, where, expected, n);
    }

    private static boolean copyKeeps(GameTestHelper helper, String what, Constant original) {
        var copy = original.copy();
        if (!Objects.equals(original.getValue(), copy.getValue())) { helper.fail(what + " copy holds " + copy.getValue()); return false; }
        if (!"fallback".equals(copy.getDefaultValue())) { helper.fail(what + " copy's default is " + copy.getDefaultValue()); return false; }
        if (copy.getCustomCodec() != TypeCodecTestNode.OWN_CODEC) { helper.fail(what + " copy lost the codec"); return false; }
        if (copy.isSerializationEnabled()) { helper.fail(what + " copy would be saved"); return false; }
        return true;
    }

    private static void setOption(NodeModel node, String option, Object value) {
        var constant = node.getInputConstantsById().get(NodeOption.PORT_ID_PREFIX + option);
        constant.setValue(value);
        constant.notifyListeners();
    }

    private static boolean expect(GameTestHelper helper, String what, Object expected, Constant constant) {
        if (constant == null) { helper.fail(what + ": constant missing"); return false; }
        if (constant.isDeserializeFailed()) { helper.fail(what + ": flagged deserializeFailed"); return false; }
        if (!Objects.equals(expected, constant.getValue())) {
            helper.fail(what + ": expected " + expected + ", got " + constant.getValue()); return false;
        }
        return true;
    }

    @Nullable
    private static CustomNodeModelImpl reload(HolderGetter.Provider provider, CompoundTag saved, TestGraph target, UUID uid) {
        GraphSerializationGameTest.deserializeGraph(target.graphModel, saved, provider);
        return find(target, uid);
    }

    @Nullable
    private static CustomNodeModelImpl find(TestGraph graph, UUID uid) {
        for (var n : graph.graphModel.getNodeModels()) {
            if (n instanceof CustomNodeModelImpl cn && cn.getUid().equals(uid)) return cn;
        }
        return null;
    }

    /** Sets a boolean option in a saved graph, as if the graph had been saved with it. */
    private static boolean setSavedOption(GameTestHelper helper, CompoundTag graphTag, Class<?> nodeClass, String option, boolean value) {
        var tag = constantTag(graphTag, nodeClass, NodeOption.PORT_ID_PREFIX + option);
        if (!(tag.get("value") instanceof ByteTag)) { helper.fail("unexpected option tag " + tag); return false; }
        tag.putBoolean("value", value);
        return true;
    }

    private static Tag valueTag(CompoundTag graphTag, Class<?> nodeClass, String portId) {
        return constantTag(graphTag, nodeClass, portId).get("value");
    }

    private static CompoundTag constantTag(CompoundTag graphTag, Class<?> nodeClass, String portId) {
        var inner = graphTag.contains("_additional") ? graphTag.getCompoundOrEmpty("_additional") : graphTag;
        var nodes = inner.getListOrEmpty("nodes");
        for (int i = 0; i < nodes.size(); i++) {
            var nodeTag = nodes.getCompoundOrEmpty(i);
            if (!nodeClass.getName().equals(nodeTag.getStringOr("nodeClass", ""))) continue;
            return nodeTag.getCompoundOrEmpty("_additional").getCompoundOrEmpty("inputConstants").getCompoundOrEmpty(portId);
        }
        return new CompoundTag();
    }
}
