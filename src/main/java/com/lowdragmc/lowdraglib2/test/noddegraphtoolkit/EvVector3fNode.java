package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;

/** Save-side schema for the port type change tests: a Vector3f port. */
@NodeAttribute(name = "ev_vector3f", group = "test", graphTypes = {TestGraph.class})
public class EvVector3fNode extends Node {
    @Override public Component getDisplayName() { return Component.literal("Ev Vector3f"); }
    @Override public void onDefinePorts(IPortDefinitionContext context) {
        context.addInputPort("port", Vector3f.class).build();
        context.addOutputPort("out", Vector3f.class).build();
    }
}
