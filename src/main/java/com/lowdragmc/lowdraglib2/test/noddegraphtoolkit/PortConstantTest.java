package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.SubPortCustomConstant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.CustomNodeModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeOption;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Port constants built outside a load: one rebuilt because its port was retyped, and a copy of a sub-port's.
 */
@GameTestHolder(LDLib2.MOD_ID)
public class PortConstantTest {

    /**
     * A port retyped in-session gets a fresh constant under its new handle that keeps the value, and must keep
     * the port's own settings too — its codec, default and not-saved flag — rather than gaining them only at the
     * next load. Until then a save would write the value in the type's format.
     */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aRetypedPortKeepsItsSettings(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var graph = new TestGraph();
        var node = graph.graphModel.createNodeModel(new RetypedPortTestNode(), new Vector2f(0, 0));
        node.getInputConstantsById().get("coded").setValue("kept");

        node.getInputConstantsById().get(NodeOption.PORT_ID_PREFIX + RetypedPortTestNode.OPTION).setValue(true);
        node.defineNode();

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

        CompoundTag saved = graph.graphModel.serializeNBT(provider);
        if (!(codedValueTag(saved) instanceof CompoundTag own) || !"kept".equals(own.getString("own"))) {
            helper.fail("saved without the port's codec: " + codedValueTag(saved)); return;
        }
        var loaded = new TestGraph();
        loaded.graphModel.deserializeNBT(provider, saved);
        CustomNodeModelImpl restored = null;
        for (var n : loaded.graphModel.getNodeModels()) {
            if (n instanceof CustomNodeModelImpl cn && cn.getUid().equals(node.getUid())) restored = cn;
        }
        if (restored == null) { helper.fail("node not found after reload"); return; }
        var reloaded = restored.getInputConstantsById().get("coded");
        if (reloaded == null || reloaded.isDeserializeFailed() || !"kept".equals(reloaded.getValue())) {
            helper.fail("reloaded as " + (reloaded == null ? null : reloaded.getValue())); return;
        }
        helper.succeed();
    }

    /** A copy of a sub-port's constant holds its own value: neither copying nor writing the copy touches the original's field. */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aSubPortConstantCopyLeavesTheOriginalAlone(GameTestHelper helper) {
        var node = new TestGraph().graphModel.createNodeModel(new RetypedPortTestNode(), new Vector2f(0, 0));
        Object[] field = {"original"};
        var constant = new SubPortCustomConstant(node.getInputsById().get("coded"), () -> field[0], v -> field[0] = v);
        constant.setDefaultValue("fallback");

        var copy = constant.copy();
        if (!"original".equals(field[0])) { helper.fail("copying overwrote the original with " + field[0]); return; }
        if (!"original".equals(copy.getValue())) { helper.fail("the copy holds " + copy.getValue()); return; }
        if (!"fallback".equals(copy.getDefaultValue())) { helper.fail("the copy's default is " + copy.getDefaultValue()); return; }
        copy.setValue("changed");
        if (!"original".equals(field[0])) { helper.fail("writing the copy wrote the original: " + field[0]); return; }
        if (!"changed".equals(copy.getValue())) { helper.fail("the copy did not take its value: " + copy.getValue()); return; }
        helper.succeed();
    }

    private static Tag codedValueTag(CompoundTag graphTag) {
        var inner = graphTag.contains("_additional") ? graphTag.getCompound("_additional") : graphTag;
        var nodes = inner.getList("nodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < nodes.size(); i++) {
            var nodeTag = nodes.getCompound(i);
            if (!RetypedPortTestNode.class.getName().equals(nodeTag.getString("nodeClass"))) continue;
            return nodeTag.getCompound("_additional").getCompound("inputConstants").getCompound("coded").get("value");
        }
        return null;
    }
}
