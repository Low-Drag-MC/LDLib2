package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import net.minecraft.network.chat.Component;
import org.joml.Vector3d;

/** Load-side counterpart to {@link EvVector3fNode}: the same port, now a Vector3d. */
@NodeAttribute(name = "ev_vector3d", group = "test", graphTypes = {TestGraph.class})
public class EvVector3dNode extends Node {
    @Override public Component getDisplayName() { return Component.literal("Ev Vector3d"); }
    @Override public void onDefinePorts(IPortDefinitionContext context) {
        context.addInputPort("port", Vector3d.class).build();
        context.addOutputPort("out", Vector3d.class).build();
    }
}
