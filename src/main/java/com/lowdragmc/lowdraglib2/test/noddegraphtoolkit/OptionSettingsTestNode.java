package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IOptionDefinitionContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.chat.Component;

/** A node whose options change the settings of its port {@code p} while its type stays a string. */
@NodeAttribute(name = "option_settings_test", group = "test", graphTypes = {TestGraph.class})
public class OptionSettingsTestNode extends Node {
    public static final String CODED = "coded";
    public static final String NOT_SAVED = "not_saved";
    public static final String DEFAULTED = "defaulted";
    public static final String LIMITED = "limited";
    /** Reads and writes a string as a plain string does, but only up to three characters. */
    public static final Codec<String> LIMITED_CODEC = Codec.STRING.validate(OptionSettingsTestNode::upToThree);
    public static final String READ_LIMITED = "read_limited";
    /** As {@link #LIMITED_CODEC}, but checking only what it reads: it writes anything. */
    public static final Codec<String> READ_LIMITED_CODEC = Codec.STRING.comapFlatMap(OptionSettingsTestNode::upToThree, s -> s);

    private static DataResult<String> upToThree(String s) {
        return s.length() <= 3 ? DataResult.success(s) : DataResult.error(() -> "longer than 3: " + s);
    }

    @Override
    public Component getDisplayName() {
        return Component.literal("Option Settings");
    }

    @Override
    public void onDefineOptions(IOptionDefinitionContext context) {
        super.onDefineOptions(context);
        context.addOption(CODED, Boolean.class).withDefaultValue(false);
        context.addOption(NOT_SAVED, Boolean.class).withDefaultValue(false);
        context.addOption(DEFAULTED, Boolean.class).withDefaultValue(false);
        context.addOption(LIMITED, Boolean.class).withDefaultValue(false);
        context.addOption(READ_LIMITED, Boolean.class).withDefaultValue(false);
    }

    @Override
    public void onDefinePorts(IPortDefinitionContext context) {
        super.onDefinePorts(context);
        var p = context.addInputPort("p", TypeHandles.STRING);
        if (on(CODED)) {
            p.withCodec(TypeCodecTestNode.OWN_CODEC);
        }
        if (on(NOT_SAVED)) {
            p.withoutSerialization();
        }
        if (on(DEFAULTED)) {
            p.withDefaultValue("dflt");
        }
        if (on(LIMITED)) {
            p.withCodec(LIMITED_CODEC);
        }
        if (on(READ_LIMITED)) {
            p.withCodec(READ_LIMITED_CODEC);
        }
        p.build();
    }

    private boolean on(String option) {
        var model = getNodeOptionById(option);
        return model != null && model.<Boolean>tryGetValue(Boolean.class).result().orElse(false);
    }
}
