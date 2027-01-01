package com.lowdragmc.lowdraglib2.nodegraphtookit.model.node;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.data.Tooltips;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.OptionVisibility;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.port.*;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.WireModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.WireSide;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.node.CollapsibleInOutNodeElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.*;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.Constant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.SubPortCustomConstant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant.TypeConstant;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.NodeDefinitionScope;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.SubPortDefinitionScope;
import lombok.Getter;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeOption.PORT_ID_PREFIX;

/**
 * Node model implementation for user-defined nodes.
 *
 * <p>This model backs a {@link Node} instance and provides the implementation for ports and options.</p>
 */
public abstract class NodeModel extends InputOutputPortsNodeModel implements INodeWithOptions {
    @Getter
    protected Map<String, Constant> inputConstantsById;
    @Getter
    protected PortInfos inputPortInfos;
    @Getter
    protected PortInfos outputPortInfos;

    // runtime
    @Getter
    protected boolean isCurrentlyDefiningNode = false;
    /** @deprecated never set: option constants have always been saved under their prefixed port ids. */
    @Deprecated
    @Getter
    protected boolean nodeOptionConstantsMigrated;
    @Nullable
    private SubPortDefinitionScope<? extends NodeModel> subPortDefinitionScope;

    /**
     * Raw NBT tags captured by {@link #deserializeAdditionalNBT} so that constant values can be
     * re-decoded in the {@link #defineNode()} that follows, once the builder's
     * {@code initializationCallback} has installed the per-port {@code customCodec} /
     * {@code serializationEnabled} on each Constant. Without this second pass, codec-encoded values from disk would never decode
     * (phase 1 has no codec context) and {@code withoutSerialization} ports would retain
     * the typeHandle default instead of the builder default.
     *
     * <p>Entries are removed as they are consumed in {@link #updateConstantForInput}, and the
     * whole map is cleared at the end of {@code defineNode} so subsequent in-session
     * {@code defineNode} calls don't re-apply stale tags.</p>
     */
    @Nullable
    protected transient Map<String, CompoundTag> pendingConstantTags;

    protected NodeModel() {
        inputPortInfos = new PortInfos();
        outputPortInfos = new PortInfos();
        inputConstantsById = new HashMap<>();
    }

    @Override
    public Tag serializeAdditionalNBT(HolderGetter.Provider provider) {
        var tag = new CompoundTag();
        // Serialize inputConstantsById
        var constantsTag = new CompoundTag();
        for (var entry : inputConstantsById.entrySet()) {
            constantsTag.put(entry.getKey(), TypeConstant.serializeConstant(entry.getValue(), provider));
        }
        if (!constantsTag.isEmpty()) {
            tag.put("inputConstants", constantsTag);
        }
        return tag;
    }

    @Override
    public void deserializeAdditionalNBT(Tag tag, HolderGetter.Provider provider) {
        if (tag instanceof CompoundTag compound && compound.contains("inputConstants")) {
            var constantsTag = compound.getCompoundOrEmpty("inputConstants");
            var allKeys = constantsTag.keySet();
            if (allKeys.isEmpty()) return;
            // Phase 1 (legacy, best-effort): produce fresh constants so option values are
            // available to onDefinePorts. Phase 2 runs during defineNode and re-decodes only the
            // constants whose builder has codec / withoutSerialization / explicit default — for
            // stateless ports Phase 1's result is final (see updateConstantForInput).
            pendingConstantTags = new HashMap<>(allKeys.size() * 2);
            for (var key : allKeys) {
                var perConstantTag = constantsTag.getCompoundOrEmpty(key);
                pendingConstantTags.put(key, perConstantTag);
                var constant = TypeConstant.deserializeConstant(perConstantTag, provider);
                if (constant != null) {
                    inputConstantsById.put(key, constant);
                }
            }
        }
    }

    /**
     * Clears all ports from this node.
     */
    public void clearPorts() {
        for (var portModel : inputPortInfos.portsById.values()) {
            if (graphModel != null) {
                graphModel.unregisterPort(portModel);
            }
        }
        for (var portModel : outputPortInfos.portsById.values()) {
            if (graphModel != null) {
                graphModel.unregisterPort(portModel);
            }
        }
        if (graphModel != null) {
            graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.GRAPH_TOPOLOGY);
        }

        inputPortInfos.clear();
        outputPortInfos.clear();
    }

    /**
     * Changes the node mode.
     * @param modeIndex the index of the mode to change to
     */
    public void changeMode(int modeIndex) {
        // todo node mode
    }

    /**
     * Creates a new {@link NodeDefinitionScope} instance which provides methods to instantiate ports/options on the nodes.
     */
    protected NodeDefinitionScope<? extends NodeModel> createNodeDefinitionScope() {
        return new NodeDefinitionScope<>(this);
    }

    @Override
    public void onCreateNode() {
        super.onCreateNode();
        defineNode();
    }

    /**
     * Defines the node by calling the node's definition methods.
     */
    public void defineNode() {
        isCurrentlyDefiningNode = true;
        try {
            onPreDefineNode();

            inputPortInfos.previousPorts = inputPortInfos.portsById;
            for (var nodeOption : nodeOptions) {
                inputPortInfos.previousPorts.add(nodeOption.portModel);
            }

            outputPortInfos.previousPorts = outputPortInfos.portsById;

            inputPortInfos.orderedVisiblePorts.clear();
            outputPortInfos.orderedVisiblePorts.clear();
            nodeOptions.clear();
            nodeOptionsById.clear();

            inputPortInfos.portsById = new OrderedPorts();
            outputPortInfos.portsById = new OrderedPorts();

            var nodeDefinitionScope = createNodeDefinitionScope();
            onDefineNode(nodeDefinitionScope);

            onDefineSubPorts(inputPortInfos, null);
            onDefineSubPorts(outputPortInfos, null);

            removeObsoleteNodeOptionPorts();
            removeObsoleteWiresAndConstants();
            reconcileTypeConflictWires();
        } finally {
            retypedPortsThisDefine.clear();
            // Drop any pending tags that defineNode didn't consume — e.g. saved ports that no longer
            // exist in the current node definition. Leaving them would cause stale re-decode on the
            // next in-session defineNode.
            pendingConstantTags = null;
            isCurrentlyDefiningNode = false;
        }
    }

    /**
     * @deprecated redefines the whole node: only the node's definition knows a port's constant settings and
     * listeners.
     */
    @Deprecated
    protected void redefinePort(PortModel port) {
        if (!isCurrentlyDefiningNode) {
            defineNode();
        }
    }

    /**
     * Called by {@link #defineNode()} before the port lists are modified.
     */
    protected void onPreDefineNode() {
    }

    protected abstract void onDefineNode(NodeDefinitionScope<? extends NodeModel> scope);

    /**
     * Creates a new {@link SubPortDefinitionScope} instance which provides methods to instantiate sub ports.
     */
    protected SubPortDefinitionScope<? extends NodeModel> createSubPortDefinition() {
        return new SubPortDefinitionScope<>(this);
    }

    protected void onDefineSubPorts(PortInfos portInfos, @Nullable PortModel singlePort) {
        if (graphModel == null) return;

        if (subPortDefinitionScope == null) {
            // reuse
            subPortDefinitionScope = createSubPortDefinition();
        }

        var currentList = new ArrayList<PortModel>();
        var nextList = new ArrayList<PortModel>();

        if (singlePort != null)
            nextList.add(singlePort);
        else
            nextList.addAll(portInfos.portsById.values());

        var portModels = nextList;

        while (!portModels.isEmpty()) {
            currentList.clear();
            subPortDefinitionScope.addedPorts = currentList;

            for (var port : portModels) {
                if (port.getOrientation() == PortOrientation.Horizontal && graphModel.canExpandPort(port)) {
                    port.setExpandable(true);
                    subPortDefinitionScope.parentPort = port;
                    subPortDefinitionScope.refreshMustSpecifySubPorts(); // must be called before ClearSubPorts
                    port.clearSubPorts();
                    graphModel.onDefineSubPorts(subPortDefinitionScope, port);

                    if (subPortDefinitionScope.isMustSpecifySubPorts() && port.getSubPorts().isEmpty()) {
                        LDLib2.LOGGER.error("Sub ports must be specified for port " + port.getUniqueName());
                    }
                    port.setExpanded((portInfos.expandedPortsById).containsKey(port.getUniqueName()));
                } else {
                    port.setExpandable(false);
                    port.clearSubPorts();
                    portInfos.expandedPortsById.remove(port.getUniqueName());
                }
            }
            portModels = currentList;

            var c = currentList;
            currentList = nextList;
            nextList = c;
        }

        //Add sub port in the ordered list at the right place.

        int start, end;

        if( singlePort != null) {
            start = portInfos.portsById.values().indexOf(singlePort);
            end = start + 1;
        } else {
            start = 0;
            end = portInfos.portsById.size();
        }

        for (int i = start; i < end ; ++i) {
            //note: this will add sub port recursively.
            var port = portInfos.portsById.get(i);
            if (!port.getSubPorts().isEmpty()) {
                portInfos.portsById.insertRange(i + 1, port.getSubPorts());
                end += port.getSubPorts().size();
            }
        }
    }

    protected void removeObsoleteNodeOptionPorts() {
        if (inputPortInfos.previousPorts == null) return;
        var removedNodeOptionPorts = new ArrayList<PortModel>();
        // options
        for (var previousInput : inputPortInfos.previousPorts.values()) {
            if (!previousInput.getOptions().hasFlag(PortModelOptions.NODE_OPTION))
                continue;

            if (nodeOptions.stream().noneMatch(o -> o.getPortModel() == previousInput)) {
                if (graphModel != null) {
                    graphModel.unregisterPort(previousInput);
                }
                removedNodeOptionPorts.add(previousInput);
            }
        }

        if (graphModel != null && !removedNodeOptionPorts.isEmpty()) {
            graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.GRAPH_TOPOLOGY);
            graphModel.getCurrentGraphChangeDescription().addDeletedModels(removedNodeOptionPorts);
        }
    }

    protected void removeObsoleteWiresAndConstants() {
        if (inputPortInfos.previousPorts == null) return;
        var removedPortModels = new ArrayList<PortModel>();
        removeObsoletePorts(inputPortInfos, removedPortModels);
        removeObsoletePorts(outputPortInfos, removedPortModels);

        if (graphModel != null && !removedPortModels.isEmpty()) {
            graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.GRAPH_TOPOLOGY);
            graphModel.getCurrentGraphChangeDescription().addDeletedModels(removedPortModels);
        }

        // remove input constants that aren't used
        var idsToDelete = inputConstantsById.keySet().stream()
                .filter(id -> !inputPortInfos.portsById.containsKey(id)
                        && nodeOptions.stream().noneMatch(o -> o.portModel.getUniqueName().equals(id)))
                .toList();
        for (var id : idsToDelete) {
            inputConstantsById.remove(id);
        }

        // remove expanded status for removed ports
        cleanupExpandedPortDictionary(inputPortInfos);
        cleanupExpandedPortDictionary(outputPortInfos);
    }

    /** Reconciles one direction's {@code previousPorts} that the fresh define no longer offers:
     *  a wired real port degrades to a missing placeholder in place (transient source failure must
     *  not destroy authored wires; a later define retypes it back) unless it merely FLIPPED direction
     *  (drop — a same-direction wire is illegal); a wireless one is disconnected and removed; an
     *  existing wired missing port is kept so newly instantiated ports don't overwrite it. */
    private void removeObsoletePorts(PortInfos portInfos, List<PortModel> removedPortModels) {
        if (portInfos.previousPorts == null) return;
        for (var entry : portInfos.previousPorts.entrySet()) {
            if (portInfos.portsById.containsKey(entry.getKey())) continue;
            var portModel = entry.getValue();
            if (!portModel.getOptions().hasFlag(PortModelOptions.NODE_OPTION)
                    && !portModel.portType.equals(PortType.MISSING_PORT)) {
                if (!portModel.getConnectedWires().isEmpty() && !portFlippedDirection(portModel)) {
                    degradeToMissingPort(portModel);
                    portInfos.portsById.add(portModel);
                } else {
                    disconnectPort(portModel);
                    if (graphModel != null) {
                        graphModel.unregisterPort(portModel);
                    }
                    removedPortModels.add(portModel);
                }
            } else if (portModel.portType.equals(PortType.MISSING_PORT) && !portModel.getConnectedWires().isEmpty()) {
                portInfos.portsById.add(portModel);
            }
        }
    }

    /**
     * True when {@code portModel} didn't merely vanish but reappeared in the OPPOSITE direction —
     * i.e. the current define offers a port with the same id on the other side (a variable's IO
     * reversed input⇄output, a subgraph port that flipped). Such a port must not degrade-to-missing:
     * a wire can't legally connect two same-direction ports, so the old wire is dropped instead.
     */
    private boolean portFlippedDirection(PortModel portModel) {
        var opposite = portModel.getDirection() == PortDirection.INPUT ? outputPortInfos : inputPortInfos;
        return opposite.portsById.containsKey(portModel.getUniqueName());
    }

    /** Retype a vanished-but-wired real port into a MISSING placeholder in place — same
     *  PortModel object, so its wires stay attached (the uid re-keys with the type). */
    private void degradeToMissingPort(PortModel portModel) {
        portModel.setDataTypeHandle(TypeHandles.MISSING_PORT);
        portModel.setPortType(PortType.MISSING_PORT);
        if (graphModel != null) {
            graphModel.getCurrentGraphChangeDescription().addChangedModel(portModel, ChangeHint.GRAPH_TOPOLOGY);
        }
    }

    private void cleanupExpandedPortDictionary(PortInfos portInfos) {
        var portsById = portInfos.portsById;
        for (var entry : portInfos.expandedPortsById.entrySet()) {
            var id = entry.getKey();
            if (portsById.containsKey(id)) continue;
            portInfos.expandedPortsById.remove(id);
        }
    }

    /**
     * Deletes all the wires connected to a given port.
     * @param portModel The port model to disconnect.
     */
    protected void disconnectPort(PortModel portModel) {
        if (graphModel != null) {
            var wireModels = graphModel.getWiresForPort(portModel);
            graphModel.deleteWires(wireModels);
        }
    }

    /**
     * Adds an input port to this node.
     */
    public PortModel addInputPort(String portId,
                             TypeHandle dataType,
                             @Nullable PortType portType,
                             @Nullable PortOrientation orientation,
                             @Nullable PortModelOptions options,
                             @Nullable Consumer<Constant> initializationCallback,
                             @Nullable Consumer<Object> setterAction) {
        if (options == null) options = PortModelOptions.NONE;
        if (orientation == null) orientation = PortOrientation.Horizontal;
        if (portType == null) portType = PortType.DEFAULT;
        if (!options.hasFlag(PortModelOptions.NODE_OPTION) && portId.startsWith(PORT_ID_PREFIX)) {
            throw new IllegalArgumentException("Port ID must not start with " + PORT_ID_PREFIX);
        }
        var portModel = reuseOrCreatePortModel(PortDirection.INPUT, orientation,
                portId, portType, dataType, options, inputPortInfos, null);
        updateConstantForInput(portModel, initializationCallback, setterAction);
        return portModel;
    }

    /**
     * Adds a new data input port with no connector on a node.
     */
    public PortModel addNoConnectorInputPort(String portId,
                                             TypeHandle dataType,
                                             @Nullable PortType portType,
                                             @Nullable PortOrientation orientation,
                                             @Nullable PortModelOptions options,
                                             @Nullable Consumer<Constant> initializationCallback,
                                             @Nullable Consumer<Object> setterAction) {
        var portModel = addInputPort(portId, dataType, portType, orientation, options, initializationCallback, setterAction);
        portModel.setPortCapacity(PortCapacity.NONE);
        return portModel;
    }

    /**
     * Adds an output port to this node.
     */
    public PortModel addOutputPort(String portId,
                                   TypeHandle dataType,
                                   @Nullable PortType portType,
                                   @Nullable PortOrientation orientation,
                                   @Nullable PortModelOptions options) {
        if (options == null) options = PortModelOptions.NONE;
        if (orientation == null) orientation = PortOrientation.Horizontal;
        if (portType == null) portType = PortType.DEFAULT;
        return reuseOrCreatePortModel(PortDirection.OUTPUT, orientation, portId, portType, dataType, options, outputPortInfos, null);
    }

    /**
     * Adds a new missing port on a node.
     */
    public PortModel addMissingPort(PortDirection direction,
                                    String portId,
                                    @Nullable PortOrientation orientation) {
        if (direction == PortDirection.INPUT) {
            return addInputPort(portId, TypeHandles.MISSING_PORT, PortType.MISSING_PORT, orientation, PortModelOptions.NO_EMBEDDED_CONSTANT, null, null);
        }
        return addOutputPort(portId, TypeHandles.MISSING_PORT, PortType.MISSING_PORT, orientation, PortModelOptions.NO_EMBEDDED_CONSTANT);
    }

    public PortModel addInputSubPort(PortModel parent,
                                     String portId,
                                     TypeHandle typeHandle,
                                     Supplier<Object> getter,
                                     Consumer<Object> setter,
                                     @Nullable PortModelOptions options) {
        return addInputSubPortWithDelegates(parent, portId, typeHandle, getter, setter, options);
    }

    protected PortModel addInputSubPortWithDelegates(PortModel parent,
                                                     String portId,
                                                     TypeHandle typeHandle,
                                                     Supplier<Object> getter,
                                                     Consumer<Object> setter,
                                                     @Nullable PortModelOptions options) {
        if (!parent.isExpandable()) {
            throw new IllegalArgumentException("Parent port " + parent.getUniqueName() + " must be expandable.");
        }

        if (parent.getDirection() == PortDirection.OUTPUT) {
            throw new IllegalArgumentException("Parent port " + parent.getUniqueName() + " of Port " + portId + " must be an input port.");
        }

        var port = addSubPort(parent, portId, typeHandle, options);
        port.setComputedConstant(new SubPortCustomConstant(port, getter, setter));
        return port;
    }

    public PortModel addSubPort(PortModel parent,
                                   String portId,
                                   TypeHandle dataType,
                                   @Nullable PortModelOptions options) {
        var port = commonAddSubPort(parent, portId, dataType, options);
        port.setComputedConstant(null);
        return port;
    }

    protected PortModel commonAddSubPort(PortModel parent,
                                         String portId,
                                         TypeHandle dataType,
                                         @Nullable PortModelOptions options) {
        if (!parent.isExpandable()) {
            throw new IllegalArgumentException("Parent port " + parent.getUniqueName() + " must be expandable.");
        }

        var portInfos = getPortInfos(parent.getDirection());
        if (options == null) options = PortModelOptions.NONE;
        return reuseOrCreatePortModel(parent.getDirection(), parent.getOrientation(), portId, parent.getPortType(), dataType, options, portInfos, parent);
    }

    /**
     * @deprecated visibility is no longer a single flag, use
     *             {@link #addNodeOption(String, TypeHandle, Tooltips, OptionVisibility, int, Consumer, Consumer)}.
     */
    @Deprecated(since = "1.22")
    public NodeOption addNodeOption(String optionId,
                                    TypeHandle dataType,
                                    @Nullable Tooltips tooltip,
                                    boolean showInInspectorOnly,
                                    int order,
                                    @Nullable Consumer<Constant> initializationCallback,
                                    @Nullable Consumer<Object> setterAction) {
        return addNodeOption(optionId, dataType, tooltip,
                showInInspectorOnly ? OptionVisibility.INSPECTOR_ONLY : OptionVisibility.NODE_AND_INSPECTOR,
                order, initializationCallback, setterAction);
    }

    /**
     * Adds a node option to the node.
     */
    public NodeOption addNodeOption(String optionId,
                                    TypeHandle dataType,
                                    @Nullable Tooltips tooltip,
                                    OptionVisibility visibility,
                                    int order,
                                    @Nullable Consumer<Constant> initializationCallback,
                                    @Nullable Consumer<Object> setterAction) {
        if (dataType.equals(TypeHandles.UNKNOWN) || dataType.equals(TypeHandles.EXECUTION_FLOW) ||
                dataType.equals(TypeHandles.MISSING) || dataType.equals(TypeHandles.MISSING_PORT))
            throw new IllegalArgumentException("Invalid type for node option");

        var portId = PORT_ID_PREFIX + optionId;

        // A node option consists in a no connector port with extra info. We add a prefix to avoid id conflicts with regular ports.
        var noConnectorPort = addNoConnectorInputPort(portId, dataType, PortType.DEFAULT, PortOrientation.Horizontal, PortModelOptions.NODE_OPTION, initializationCallback, setterAction);
        noConnectorPort.setTitle(defaultFieldTitle(optionId));

        // Reapply on every define — the port model may be reused across defineNode passes, so overwrite
        // (including with empty) to avoid inheriting a tooltip from a previous definition.
        noConnectorPort.setTooltips(tooltip == null ? Tooltips.empty() : tooltip);

        var nodeOption = new NodeOption(optionId, noConnectorPort, visibility, order);
        nodeOptions.add(nodeOption);
        nodeOptionsById.put(optionId, nodeOption);
        return nodeOption;
    }

    /** What a port or an option is called until something gives it a title. */
    protected Component defaultFieldTitle(String id) {
        return this instanceof ICustomNodeModel custom && custom.getNode() != null
                ? custom.getNode().getFieldDisplayName(id) : Component.translatable(id);
    }

    /**
     * Updates an input port's constant.
     *
     * @param inputPort               the port to update
     * @param initializationCallback  initialization method for the constant
     * @param setterAction            method called after the constant value changes
     */
    protected void updateConstantForInput(
            PortModel inputPort,
            @Nullable Consumer<Constant> initializationCallback,
            @Nullable Consumer<Object> setterAction
    ) {
        var id = inputPort.getUniqueName();
        if (inputPort.options.hasFlag(PortModelOptions.NO_EMBEDDED_CONSTANT)) {
            inputConstantsById.remove(id);
            if (graphModel != null) {
                graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.UNSPECIFIED);
                return;
            }
        }

        Constant newConstant = null;
        Object carried = null;
        if (inputConstantsById.get(id) instanceof Constant existingConstant) {
            if (graphModel != null) {
                newConstant = graphModel.createConstantValue(inputPort.dataTypeHandle);
            }
            var portDefinitionType = newConstant != null ? newConstant.getType() : inputPort.dataTypeHandle.resolve();

            if (!existingConstant.isAssignableFrom(portDefinitionType)) {
                // incompatible type, remove constant; the new one below keeps its value if the graph can
                // convert it. A saved value that could not be read has nothing to convert.
                inputConstantsById.remove(id);
                if (graphModel != null) {
                    if (!existingConstant.isDeserializeFailed()) {
                        carried = graphModel.adaptConstantValue(existingConstant.getValue(), inputPort.dataTypeHandle);
                    }
                    graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.UNSPECIFIED);
                }
            } else {
                // reuse — under the port's CURRENT type handle. A constant read back from a file
                // carries the handle it was saved under, while the port's comes from the node's code
                // and may have moved on since (a plain string pin that became a typed asset
                // reference); the pin's control is drawn from the constant's handle, so a loaded graph
                // would show the old control. When the handles differ the constant is rebuilt under
                // the port's and takes the value over. Handles from the same declaration compare equal
                // (the id round-trips through the tag), so an unchanged port keeps its constant object.
                Constant kept = existingConstant;
                var pendingTag = pendingConstantTags == null ? null : pendingConstantTags.remove(id);
                var retyped = newConstant != null && !Objects.equals(existingConstant.getTypeHandle(), inputPort.dataTypeHandle);
                // Phase 2 of a load: the builder's settings (codec, serialization, default) are applied
                // and the saved value decoded again under them, still under the saved type; Phase 1 had
                // no builder codec, so a codec-encoded value would never decode otherwise. A value the
                // codec cannot read takes Phase 1's reading, as one saved before the port had the codec.
                // Skipped when the builder adds nothing and Phase 1 read the tag, as its result is then final;
                // a Phase 1 failure may be the saved default's alone, which a port does not keep, so the value is
                // read again then, the reading Phase 1's codec makes of it standing in.
                var tookPhase1Reading = false;
                if (pendingTag != null && (initializationCallback != null || existingConstant.isDeserializeFailed())) {
                    var readValue = existingConstant.isDeserializeFailed()
                            ? TypeConstant.readValue(existingConstant, pendingTag)
                            : existingConstant.getValue();
                    if (initializationCallback != null) {
                        applyBuilderSettings(initializationCallback, existingConstant, id);
                    }
                    tookPhase1Reading = TypeConstant.deserializeValueInto(existingConstant, pendingTag, readValue);
                }
                // The builder's settings for this definition (an option may have changed them) come
                // from a constant built for it; the default is the definition's, never the save's.
                if (newConstant != null && initializationCallback != null) {
                    applyBuilderSettings(initializationCallback, newConstant, id);
                }
                if (retyped) {
                    Object value = existingConstant.getValue();
                    if (value != null && !newConstant.trySetValue(value)) {
                        var adapted = graphModel.adaptConstantValue(value, inputPort.dataTypeHandle);
                        if (adapted != null) {
                            newConstant.trySetValue(adapted);
                        }
                    }
                    // The graph disconnects a port whose saved value could not be read, so the
                    // load's verdict travels with the value.
                    newConstant.setDeserializeFailed(existingConstant.isDeserializeFailed());
                    kept = newConstant;
                    inputConstantsById.put(id, kept);
                    graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.UNSPECIFIED);
                } else if (newConstant != null) {
                    kept.setCustomCodec(newConstant.getCustomCodec());
                    kept.setSerializationEnabled(newConstant.isSerializationEnabled());
                    kept.setDefaultValue(newConstant.getDefaultValue());
                }
                // A reading the port's codec cannot take was rejected by it, not saved before it
                var rejection = tookPhase1Reading ? TypeConstant.codecRejection(kept, kept.getValue()) : null;
                if (rejection != null) {
                    LDLib2.LOGGER.error("Saved value of port '{}' on node {} is one its codec rejects: {}", id, getClass().getSimpleName(), rejection);
                    kept.setValue(kept.getDefaultValue());
                    kept.setDeserializeFailed(true);
                }
                kept.setOwner(inputPort);
                kept.clearListeners();
                if (setterAction != null) {
                    kept.addListener(setterAction);
                }
                return;
            }
        }

        // create new constant if needed
        if (graphModel != null && inputPort.createEmbeddedValueIfNeeded() && !inputPort.getDataTypeHandle().equals(TypeHandles.UNKNOWN)) {
            newConstant = graphModel.createConstantValue(inputPort.dataTypeHandle);
            if (newConstant != null) {
                newConstant.setOwner(inputPort);
                if (initializationCallback != null) {
                    applyBuilderSettings(initializationCallback, newConstant, id);
                }
                if (carried != null) {
                    newConstant.trySetValue(carried);
                }
                newConstant.clearListeners();
                if (setterAction != null) {
                    newConstant.addListener(setterAction);
                }
                inputConstantsById.put(id, newConstant);
                graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.UNSPECIFIED);
            }
        }
    }

    private void applyBuilderSettings(Consumer<Constant> initializationCallback, Constant constant, String portId) {
        try {
            initializationCallback.accept(constant);
        } catch (Exception e) {
            LDLib2.LOGGER.error("Builder initializationCallback threw for port {} of node {}", portId, getClass().getSimpleName(), e);
        }
    }

    /**
     * Searches for a reusable port in the previous ports or the GraphModel. If a reusable port is found, it is returned. Otherwise, null is returned.
     * On return, the port must have the passed direction, type and data type.
     * @return A port that has the passed direction, type and data type.
     */
    @Nullable
    public PortModel getReusablePort(@Nullable OrderedPorts ports,
                                     PortDirection direction,
                                     String portId,
                                     PortType portType,
                                     TypeHandle dataType,
                                     @Nullable PortModel parentPort) {
        var uid = PortModel.computePortUid(this, direction, portId, portType, dataType, parentPort);
        // found a port from graph
        PortModel portModel = null;
        if (graphModel != null && graphModel.getModel(uid) instanceof PortModel found) {
            portModel = found;
        } else if (ports != null && ports.get(PortModel.computeUniqueName(portId, parentPort == null ? null : parentPort.getUniqueName())) instanceof PortModel found) {
            portModel = found;
        }
        if (portModel != null) {
            var oldType = portModel.getDataTypeHandle();
            var wasMissing = portModel.getPortType().equals(PortType.MISSING_PORT);
            portModel.setTitle(defaultFieldTitle(portId));
            portModel.setDataTypeHandle(dataType);
            portModel.setPortType(portType);
            // real→real RETYPE: remember it so reconcileTypeConflictWires can park wires whose
            // expected type is no longer offered (missing→real is a revival, not a retype)
            if (!wasMissing && !portType.equals(PortType.MISSING_PORT)
                    && oldType != null && !oldType.equals(dataType)) {
                retypedPortsThisDefine.add(portModel);
            }
            return portModel;
        }
        return null;
    }

    // ---- type-conflict placeholders ------------------------------------------------------------

    /**
     * Suffix of a type-conflict placeholder's id. Unlike a plain missing port (the port is ABSENT),
     * a type-conflict placeholder coexists with a same-name REAL port whose type no longer fits the
     * wire — "the port matching this wire's type is missing". The suffix avoids the id collision.
     */
    public static final String TYPE_CONFLICT_SUFFIX = "!missing";

    /** Ports whose data type changed during the current defineNode (see getReusablePort). */
    private final List<PortModel> retypedPortsThisDefine = new ArrayList<>();

    /** The parking placeholder for wires whose expected type {@code basePortId} no longer offers. */
    public PortModel getOrCreateTypeConflictPlaceholder(PortDirection direction, String basePortId) {
        var id = basePortId.endsWith(TYPE_CONFLICT_SUFFIX) ? basePortId : basePortId + TYPE_CONFLICT_SUFFIX;
        var infos = getPortInfos(direction);
        if (infos.portsById.get(id) instanceof PortModel existing) return existing;
        return addMissingPort(direction, id, null);
    }

    /**
     * After reconciliation: (a) wires on freshly-retyped ports that no longer satisfy the graph's
     * {@code canAssignTo} move to a type-conflict placeholder (a MISSING_PORT, rendered red — never
     * silently deleted, never left as an illegal connection; the user resolves it). A deliberate
     * DIRECTION flip is handled earlier in removeObsoleteWiresAndConstants (drop). (b) placeholders
     * whose base port offers a compatible type again migrate their wires back and disappear when empty.
     */
    private void reconcileTypeConflictWires() {
        if (graphModel == null) return;
        for (var port : retypedPortsThisDefine) {
            for (var wire : new ArrayList<>(port.getConnectedWires())) {
                var other = wire.getFromPort() == port ? wire.getToPort() : wire.getFromPort();
                if (other == null || other.getPortType().equals(PortType.MISSING_PORT)) continue;
                if (wireTypesCompatible(port, other)) continue;
                var placeholder = getOrCreateTypeConflictPlaceholder(port.getDirection(), port.getPortId());
                rebindWireSide(wire, port, placeholder);
            }
        }
        reviveTypeConflictPlaceholders(inputPortInfos);
        reviveTypeConflictPlaceholders(outputPortInfos);
    }

    private void reviveTypeConflictPlaceholders(PortInfos infos) {
        for (var candidate : new ArrayList<>(infos.portsById.values())) {
            if (!(candidate instanceof PortModel placeholder)
                    || !placeholder.getPortType().equals(PortType.MISSING_PORT)) continue;
            var id = placeholder.getPortId();
            if (!id.endsWith(TYPE_CONFLICT_SUFFIX)) continue;
            var base = infos.portsById.get(id.substring(0, id.length() - TYPE_CONFLICT_SUFFIX.length()));
            if (!(base instanceof PortModel basePort)
                    || basePort.getPortType().equals(PortType.MISSING_PORT)) continue;
            for (var wire : new ArrayList<>(placeholder.getConnectedWires())) {
                var other = wire.getFromPort() == placeholder ? wire.getToPort() : wire.getFromPort();
                if (other == null || other.getPortType().equals(PortType.MISSING_PORT)) continue;
                if (!wireTypesCompatible(basePort, other)) continue;
                rebindWireSide(wire, placeholder, basePort);
            }
            removeUnusedMissingPort(placeholder); // gone once its last wire migrated away
        }
    }

    /** canAssignTo for a wire between {@code endpoint} and {@code other}, resolving dest/src from
     *  {@code endpoint}'s direction. False when there is no graph model. */
    private boolean wireTypesCompatible(PortModel endpoint, PortModel other) {
        if (graphModel == null) return false;
        var toInput = endpoint.getDirection() == PortDirection.INPUT;
        return graphModel.canAssignTo(toInput ? endpoint : other, toInput ? other : endpoint);
    }

    /** Re-point the wire side currently holding {@code current} onto {@code replacement}. */
    private static void rebindWireSide(WireModel wire, PortModel current, PortModel replacement) {
        wire.setPort(wire.getFromPort() == current ? WireSide.FROM : WireSide.TO, replacement);
    }


    /**
     * Reuses an existing port model if a reusable one matching the provided parameters is found.
     * Otherwise, a new port model is created with the given options and parameters. The method also
     * handles registering the port model with the graph model and establishing any required
     * parent-child relationships for hierarchical ports.
     * @return The reused or newly created {@link PortModel} instance.
     */
    protected PortModel reuseOrCreatePortModel(PortDirection direction,
                                               PortOrientation orientation,
                                               String portId,
                                               PortType portType,
                                               TypeHandle dataType,
                                               PortModelOptions options,
                                               PortInfos portInfos,
                                               @Nullable PortModel parentPort) {
        // If a port is added outside onDefineNode, clear the visible ports list to force a rebuild. ( Case of missing ports )
        if (!isCurrentlyDefiningNode) {
            getPortInfos(direction).orderedVisiblePorts.clear();
        }
        // reuse existing ports when ids match, otherwise add port

        var portModelToAdd = getReusablePort(portInfos.previousPorts, direction, portId, portType, dataType, parentPort);
        if (portModelToAdd != null) {
            portModelToAdd.setOptions(options);
        } else {
            portModelToAdd = createPort(direction, orientation, portId, portType, dataType, options, parentPort);
            if (graphModel != null) {
                graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.GRAPH_TOPOLOGY);
                graphModel.getCurrentGraphChangeDescription().addNewModel(portModelToAdd);
            }
        }
        if (graphModel != null) {
            graphModel.registerPort(portModelToAdd);
        }
        if (parentPort != null) {
            parentPort.addSubPort(portModelToAdd);
        }

        if (!options.hasFlag(PortModelOptions.NODE_OPTION) && portModelToAdd.getParentPort() == null) {
            portInfos.portsById.add(portModelToAdd);
        }

        return portModelToAdd;
    }

    /**
     * Creates a new port on the node.
     */
    protected PortModel createPort(PortDirection direction,
                                   PortOrientation orientation,
                                   String portId,
                                   PortType portType,
                                   TypeHandle dataType,
                                   PortModelOptions options,
                                   @Nullable PortModel parentPort) {
        return new PortModel(this, direction, orientation, portId, portType, dataType, options, parentPort);
    }

    public PortInfos getPortInfos(PortDirection direction) {
        return direction == PortDirection.INPUT ? inputPortInfos : outputPortInfos;
    }

    @Override
    public void onPortUniqueNameChanged(PortModel portModel, String oldUniqueName, String newUniqueName) {
        if (portModel.getDirection() == PortDirection.INPUT) {
            inputPortInfos.portsById.changePortName(portModel, oldUniqueName);
            if (inputConstantsById.remove(oldUniqueName) instanceof Constant constant) {
                if (!inputConstantsById.containsKey(newUniqueName)) {
                    inputConstantsById.put(newUniqueName, constant);
                }
            }
            if (inputPortInfos.expandedPortsById.remove(oldUniqueName) instanceof PortModel expandedPort) {
                inputPortInfos.expandedPortsById.putIfAbsent(newUniqueName, expandedPort);
            }
        } else {
            outputPortInfos.portsById.changePortName(portModel, oldUniqueName);

            if (outputPortInfos.expandedPortsById.remove(oldUniqueName) instanceof PortModel expandedPort) {
                outputPortInfos.expandedPortsById.put(newUniqueName, expandedPort);
            }
        }

        if (graphModel != null) {
            graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.UNSPECIFIED);
        }
    }

    @Override
    public boolean removeUnusedMissingPort(PortModel portModel) {
        if (graphModel == null || portModel.getPortType() != PortType.MISSING_PORT || !portModel.getConnectedWires().isEmpty())
            return false;

        graphModel.unregisterPort(portModel);
        var change = graphModel.getCurrentGraphChangeDescription();
        change.addChangedModel(this, ChangeHint.GRAPH_TOPOLOGY);
        // Report the port itself as deleted, not just the node as changed: the GraphView removes a
        // port's UI element only when the port appears in the change set's deleted models. Without
        // this, deleting the last wire of a missing port leaves a stale port element until reload.
        change.addDeletedModel(portModel);
        var portInfos = getPortInfos(portModel.getDirection());
        boolean removed = portInfos.portsById.remove(portModel);
        // Invalidate the cached visible-ports list. InOutPortContainerElement (subgraph nodes)
        // renders from getVisible*ByDisplayOrder, whose orderedVisiblePorts cache is only rebuilt
        // when empty (buildVisiblePorts) — so a removed missing port stays visible until reload
        // otherwise. defineNode / on(Dis)connection clear it for their own edits; a standalone
        // port removal must invalidate it too.
        portInfos.orderedVisiblePorts.clear();
        return removed;
    }

    @Override
    public void onConnection(PortModel selfConnectedPortModel, PortModel otherConnectedPortModel) {
        super.onConnection(selfConnectedPortModel, otherConnectedPortModel);
        getPortInfos(selfConnectedPortModel.getDirection()).orderedVisiblePorts.clear();
    }

    @Override
    public void onDisconnection(PortModel selfConnectedPortModel, PortModel otherConnectedPortModel) {
        super.onDisconnection(selfConnectedPortModel, otherConnectedPortModel);
        // If the disconnected port had one of its ancestor collapsed, it was only visible because it was connected.
        if (!selfConnectedPortModel.areAncestorsExpanded()) {
            getPortInfos(selfConnectedPortModel.getDirection()).orderedVisiblePorts.clear();
            if (graphModel != null) {
                graphModel.getCurrentGraphChangeDescription().addChangedModel(this, ChangeHint.DATA);
            }
        }
    }

    @Override
    protected void onPortDataTypeChanged(PortModel portModel, TypeHandle previousType, TypeHandle dataTypeHandle) {
        // Only the node's definition knows a port's constant settings and listeners, so a port retyped
        // from outside it is redefined with the rest of the node.
        if (!isCurrentlyDefiningNode) {
            defineNode();
        }
    }

    @Override
    public Map<String, PortModel> getInputsById() {
        return inputPortInfos.portsById.getDictionary();
    }

    @Override
    public Map<String, PortModel> getOutputsById() {
        return outputPortInfos.portsById.getDictionary();
    }

    @Override
    public List<PortModel> getInputsByDisplayOrder() {
        return inputPortInfos.portsById.values();
    }

    @Override
    public List<PortModel> getOutputsByDisplayOrder() {
        return outputPortInfos.portsById.values();
    }

    @Override
    public List<PortModel> getVisibleInputsByDisplayOrder() {
        buildVisiblePorts(inputPortInfos);
        return inputPortInfos.orderedVisiblePorts;
    }

    @Override
    public List<PortModel> getVisibleOutputsByDisplayOrder() {
        buildVisiblePorts(outputPortInfos);
        return outputPortInfos.orderedVisiblePorts;
    }

    protected void buildVisiblePorts(PortInfos portInfos) {
        if (portInfos.orderedVisiblePorts.isEmpty() && !portInfos.portsById.isEmpty()) {
            for (var port : portInfos.portsById.values()) {
                if (port.getParentPort() == null || port.areAncestorsExpanded() || port.isConnected())
                    portInfos.orderedVisiblePorts.add(port);
            }
        }
    }

    @Override
    public boolean isAllowSelfConnect() {
        return false;
    }

    @Override
    public IGuiTexture getNodeIcon() {
        return IGuiTexture.EMPTY;
    }

    @Override
    public boolean hasNodePreview() {
        return false;
    }

    @Override
    public @Nullable GraphElement<?> createElementUI() {
        return new CollapsibleInOutNodeElement(this);
    }
}
