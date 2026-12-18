package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandleHelpers;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IOptionDefinitionContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import net.minecraft.network.chat.Component;

/**
 * A node whose option retypes its ports between two handles of the same class, so a redefine rebuilds each
 * port's constant under the new handle and carries the value over:
 *
 * <ul>
 *   <li>{@code coded} — the port's own codec and default.</li>
 *   <li>{@code not_saved} — never saved.</li>
 *   <li>{@code gains_codec} — a default, and the port's own codec under the new handle only.</li>
 * </ul>
 */
@NodeAttribute(name = "retyped_port_test", group = "test", graphTypes = {TestGraph.class})
public class RetypedPortTestNode extends Node {
    public static final String OPTION = "tagged";
    public static final TypeHandle TAGGED = TypeHandleHelpers.customType(String.class, "ldlib2_test:tagged", "tagged");

    @Override
    public Component getDisplayName() {
        return Component.literal("Retyped Port");
    }

    @Override
    public void onDefineOptions(IOptionDefinitionContext context) {
        super.onDefineOptions(context);
        context.addOption(OPTION, Boolean.class).withDefaultValue(false);
    }

    @Override
    public void onDefinePorts(IPortDefinitionContext context) {
        super.onDefinePorts(context);
        var option = getNodeOptionById(OPTION);
        var tagged = option != null && option.<Boolean>tryGetValue(Boolean.class).result().orElse(false);
        var type = tagged ? TAGGED : TypeHandles.STRING;

        var coded = context.addInputPort("coded", type);
        coded.withDefaultValue("d");
        coded.withCodec(TypeCodecTestNode.OWN_CODEC);
        coded.build();

        var notSaved = context.addInputPort("not_saved", type);
        notSaved.withoutSerialization();
        notSaved.build();

        var gainsCodec = context.addInputPort("gains_codec", type);
        gainsCodec.withDefaultValue("g");
        if (tagged) gainsCodec.withCodec(TypeCodecTestNode.OWN_CODEC);
        gainsCodec.build();
    }
}
