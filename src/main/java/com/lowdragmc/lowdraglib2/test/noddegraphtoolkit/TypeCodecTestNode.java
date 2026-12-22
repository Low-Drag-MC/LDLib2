package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IOptionDefinitionContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandleHelpers;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;

/**
 * Ports of {@link #WIDE}, a type whose own codec carries more than its resolved class:
 *
 * <ul>
 *   <li>{@code plain} — no builder state, so its constant is never touched after phase 1.</li>
 *   <li>{@code defaulted} — a builder default but no codec; the callback must keep the type's.</li>
 *   <li>{@code own_codec} — the port's codec, which wins over the type's.</li>
 * </ul>
 */
@NodeAttribute(name = "type_codec_test", group = "test", graphTypes = {TestGraph.class})
public class TypeCodecTestNode extends Node {
    public static final Codec<Object> WIDE_CODEC = Codec.either(Codec.INT, Codec.STRING).xmap(
            e -> e.map(i -> (Object) i, s -> (Object) s),
            o -> o instanceof Integer i ? Either.left(i) : Either.right(String.valueOf(o)));
    public static final TypeHandle WIDE = TypeHandleHelpers.customType(Integer.class, "ldlib2_test:wide", "wide");

    static {
        TypeHandleHelpers.setCustomCodec(WIDE, WIDE_CODEC);
        TypeHandleHelpers.setCustomDefaultValue(WIDE, () -> 0);
    }

    public static final Codec<Object> OWN_CODEC = Codec.STRING.fieldOf("own").codec()
            .xmap(s -> (Object) s, String::valueOf);

    @Override
    public Component getDisplayName() {
        return Component.literal("Type Codec Test");
    }

    /** An option of the type with a builder default and no codec: its callback must keep the type's codec too. */
    @Override
    public void onDefineOptions(IOptionDefinitionContext context) {
        super.onDefineOptions(context);
        context.addOption("wide_option", WIDE).withDefaultValue(4);
    }

    @Override
    public void onDefinePorts(IPortDefinitionContext context) {
        context.addInputPort("plain", WIDE).build();

        var defaulted = context.addInputPort("defaulted", WIDE);
        defaulted.withDefaultValue(3);
        defaulted.build();

        var own = context.addInputPort("own_codec", WIDE);
        own.withCodec(OWN_CODEC);
        own.build();

        context.addOutputPort("out", Float.class).build();
    }
}
