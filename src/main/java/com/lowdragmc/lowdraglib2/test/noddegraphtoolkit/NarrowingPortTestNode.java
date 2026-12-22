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
 * for a float port, but a double it holds cannot move into a float constant, and the number's saved form is not
 * one a float reads. {@link #narrowAmount} narrows the option {@link #AMOUNT} the same way.
 */
@NodeAttribute(name = "narrowing_port_test", group = "test", graphTypes = {TestGraph.class})
public class NarrowingPortTestNode extends Node {
    public static final String NARROW = "narrow";
    public static final String AMOUNT = "amount";
    public static final TypeHandle NUMBER = TypeHandleHelpers.customType(Number.class, "ldlib2_test:number", "number");

    static {
        TypeHandleHelpers.setCustomCodec(NUMBER, Codec.DOUBLE.fieldOf("n").codec().xmap(d -> (Number) d, Number::doubleValue));
        TypeHandleHelpers.setCustomDefaultValue(NUMBER, () -> 0d);
    }

    public boolean narrowAmount;
    public int definitions;

    @Override
    public Component getDisplayName() {
        return Component.literal("Narrowing Port");
    }

    @Override
    public void onDefineOptions(IOptionDefinitionContext context) {
        super.onDefineOptions(context);
        context.addOption(NARROW, Boolean.class).withDefaultValue(false);
        context.addOption(AMOUNT, narrowAmount ? TypeHandles.FLOAT : NUMBER).withDefaultValue(twoAs(narrowAmount));
    }

    @Override
    public void onDefinePorts(IPortDefinitionContext context) {
        super.onDefinePorts(context);
        definitions++;
        var option = getNodeOptionById(NARROW);
        var narrow = option != null && option.<Boolean>tryGetValue(Boolean.class).result().orElse(false);
        context.addInputPort("n", narrow ? TypeHandles.FLOAT : NUMBER).withDefaultValue(twoAs(narrow)).build();
    }

    // Not a conditional expression: one would promote the float to a double
    private static Object twoAs(boolean narrow) {
        if (narrow) return 2f;
        return 2d;
    }
}
