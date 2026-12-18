package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandleHelpers;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IOptionDefinitionContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;

/**
 * A node whose option narrows its port {@code n} from {@link #NUMBER} to a float: a number constant can stand in
 * for a float port, but a double it holds cannot move into a float constant.
 */
@NodeAttribute(name = "narrowing_port_test", group = "test", graphTypes = {TestGraph.class})
public class NarrowingPortTestNode extends Node {
    public static final String NARROW = "narrow";
    public static final TypeHandle NUMBER = TypeHandleHelpers.customType(Number.class, "ldlib2_test:number", "number");

    static {
        TypeHandleHelpers.setCustomCodec(NUMBER, Codec.DOUBLE.xmap(d -> (Number) d, Number::doubleValue));
        TypeHandleHelpers.setCustomDefaultValue(NUMBER, () -> 0d);
    }

    @Override
    public Component getDisplayName() {
        return Component.literal("Narrowing Port");
    }

    @Override
    public void onDefineOptions(IOptionDefinitionContext context) {
        super.onDefineOptions(context);
        context.addOption(NARROW, Boolean.class).withDefaultValue(false);
    }

    @Override
    public void onDefinePorts(IPortDefinitionContext context) {
        super.onDefinePorts(context);
        var option = getNodeOptionById(NARROW);
        var narrow = option != null && option.<Boolean>tryGetValue(Boolean.class).result().orElse(false);
        context.addInputPort("n", narrow ? TypeHandles.FLOAT : NUMBER).build();
    }
}
