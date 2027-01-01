package com.lowdragmc.lowdraglib2.nodegraphtookit.gui.util;

import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.lowdragmc.lowdraglib2.configurator.accessors.EnumAccessor;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorSelectorConfigurator;
import com.lowdragmc.lowdraglib2.configurator.ui.StringConfigurator;
import com.lowdragmc.lowdraglib2.configurator.ui.TextAreaConfigurator;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.VariableDeclarationCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.ModifierFlags;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModelBase;
import lombok.Getter;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Builds the variable-declaration configurator group (name, default value, internal/external
 * subgraph use, description) for a {@link VariableDeclarationModelBase}. Shared by the Blackboard variable
 * property panel and the on-canvas variable node inspector so both edit variables identically.
 */
public final class VariableDeclarationConfigurableHelper {
    private VariableDeclarationConfigurableHelper() {}

    public static IConfigurable build(VariableDeclarationModelBase model, @Nullable GraphView view) {
        return IConfigurable.create(group -> {
            var rename = new StringConfigurator("graph.variable_name", model::getName,
                    model::setName, model.getName(), true);
            var defaultValue = new ConfiguratorGroup("graph.default_value").setCollapse(false);
            model.buildConfigurator(defaultValue);
            var subGraphConfigurator = new ConfiguratorSelectorConfigurator<>(
                    "graph.variable_type",
                    () -> model.getModifiers() == ModifierFlags.NONE ? VariableType.INTERNAL : VariableType.EXTERNAL,
                    type -> {
                        if (view == null) return;
                        view.dispatchCommand(new VariableDeclarationCommands.ChangeVariableModifiersCommand(
                                List.of(model),
                                type == VariableType.INTERNAL ? ModifierFlags.NONE : getDefaultSubgraphPortModifier(model)
                        ));
                    },
                    VariableType.INTERNAL,
                    true,
                    getVariableTypeCandidates(model),
                    VariableType::getSerializedName,
                    (type, configuratorGroup) -> {
                        if (type == VariableType.EXTERNAL) {
                            var portCandidates = getSubGraphPortCandidates(model);
                            configuratorGroup.addConfigurator(EnumAccessor.create(
                                    "graph.flow_direction",
                                    portCandidates,
                                    () -> getSelectedSubGraphPort(model, portCandidates),
                                    io -> {
                                        if (view == null) return;
                                        view.dispatchCommand(new VariableDeclarationCommands.ChangeVariableModifiersCommand(
                                                List.of(model),
                                                toModifier(io)
                                        ));
                                    },
                                    portCandidates.isEmpty() ? SubGraphPort.INPUT : portCandidates.get(0),
                                    true,
                                    SubGraphPort::getIcon
                            ));
                        }
                    }
            );
            var description = new ConfiguratorGroup("graph.variable_description", true);
            description.addConfigurator(new TextAreaConfigurator("",
                    // as it is typed, with the empty lines at its end
                    () -> Arrays.stream(model.getDescription().split("\n", -1)).map(VariableDeclarationModelBase::translated).toArray(String[]::new),
                    lines -> model.setDescription(toStore(model.getDescription(), lines)),
                    new String[]{""}, true));
            group.addConfigurators(rename, defaultValue);
            // a graph that is never another one's subgraph has nothing to choose there
            if (getVariableTypeCandidates(model).size() > 1) group.addConfigurator(subGraphConfigurator);
            group.addConfigurator(description);
        });
    }

    /** Lines that are shown translated stay the keys they are, unless they are changed. */
    private static String toStore(String description, String[] shown) {
        var keys = new HashMap<String, String>();
        for (var line : description.split("\n", -1)) keys.putIfAbsent(VariableDeclarationModelBase.translated(line), line);
        return Arrays.stream(shown).map(line -> keys.getOrDefault(line, line)).collect(Collectors.joining("\n"));
    }

    private static List<VariableType> getVariableTypeCandidates(VariableDeclarationModelBase model) {
        if (getSubGraphPortCandidates(model).isEmpty()) {
            return List.of(VariableType.INTERNAL);
        }
        return Arrays.stream(VariableType.values()).toList();
    }

    private static List<SubGraphPort> getSubGraphPortCandidates(VariableDeclarationModelBase model) {
        var graphModel = model.getGraphModel();
        if (graphModel == null) return List.of();
        var supportedKinds = graphModel.getSupportedSubgraphVariableKinds();
        var candidates = new ArrayList<SubGraphPort>();
        if (supportedKinds.contains(VariableKind.INPUT)) candidates.add(SubGraphPort.INPUT);
        if (supportedKinds.contains(VariableKind.OUTPUT)) candidates.add(SubGraphPort.OUTPUT);
        return candidates;
    }

    private static ModifierFlags getDefaultSubgraphPortModifier(VariableDeclarationModelBase model) {
        var candidates = getSubGraphPortCandidates(model);
        if (candidates.isEmpty()) return ModifierFlags.NONE;
        return toModifier(candidates.get(0));
    }

    private static SubGraphPort getSelectedSubGraphPort(VariableDeclarationModelBase model, List<SubGraphPort> candidates) {
        var modifiers = model.getModifiers();
        var selected = modifiers.hasFlag(ModifierFlags.WRITE) && !modifiers.hasFlag(ModifierFlags.READ)
                ? SubGraphPort.OUTPUT : SubGraphPort.INPUT;
        if (candidates.contains(selected)) return selected;
        return candidates.isEmpty() ? SubGraphPort.INPUT : candidates.get(0);
    }

    private static ModifierFlags toModifier(SubGraphPort io) {
        return io == SubGraphPort.INPUT ? ModifierFlags.READ : ModifierFlags.WRITE;
    }

    private enum VariableType implements StringRepresentable {
        INTERNAL,
        EXTERNAL;

        @Override
        public String getSerializedName() {
            return this == INTERNAL ? "graph.variable_type.internal" : "graph.variable_type.external";
        }
    }

    private enum SubGraphPort implements StringRepresentable {
        INPUT(new TextTexture("I")),
        OUTPUT(new TextTexture("O"));

        @Getter
        public final IGuiTexture icon;

        SubGraphPort(IGuiTexture icon) {
            this.icon = icon;
        }

        @Override
        public String getSerializedName() {
            return this == INPUT ? "input" : "output";
        }
    }
}
