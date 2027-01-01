package com.lowdragmc.lowdraglib2.nodegraphtookit.gui;

import com.google.common.base.Predicates;
import com.google.common.collect.Sets;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.SupplierDataSource;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.texture.SDFRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.Popup;
import com.lowdragmc.lowdraglib2.gui.ui.Style;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.PopupFrame;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.editor.ClipboardManager;
import com.lowdragmc.lowdraglib2.editor.keymap.EditorActions;
import net.minecraft.resources.Identifier;
import com.lowdragmc.lowdraglib2.editor.keymap.Keymaps;
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.ui.utils.HistoryStack;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.GraphLogger;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.port.PortType;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphEditorView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphResourceProviderContainer;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.blackboard.Blackboard;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.CreateForeignLocalSubgraphCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.CreateSubgraphFromSelectionCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.ElementRenameColorCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.GraphCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.GraphCommandListener;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.IGraphCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.ImportExternalSubgraphCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.NodeCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.UndoableGraphCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.WireCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.dependency.ElementUpdateVisitor;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.dependency.ModelUpdateVisitor;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.LayoutCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.ItemLibrary;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.layout.GraphLayoutAlgorithm;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.snap.SnapEngine;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.snap.SnapGuide;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.snap.SnapSettings;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.wire.WireRouteStyle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.NodeModelLibraryItem;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.node.NodeElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.wiget.PlacematElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.wiget.StickyNoteElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.*;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.*;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wiget.PlacematModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.IGhostWireModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.PortMigrationResult;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.WireModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.WirePlaceHolder;
import dev.vfyjxf.taffy.style.*;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.nbt.CompoundTag;
import org.apache.commons.lang3.function.Consumers;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;
import org.joml.Vector4f;
import com.mojang.blaze3d.platform.InputConstants;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@ParametersAreNonnullByDefault
public class GraphView extends UIElement {
    public record ElementUpdate(ModelElement element, ElementUpdateVisitor visitor) { }
    public record DragRegionSelection(UIElement selectionRect) {}
    public record DragMove(boolean targetWasSelected, Model target, List<Model> movables) {}

    public final UIElement header = new UIElement();
    public final UIElement canvas = new UIElement();
    public final com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView graphView = new com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView();
    public final ItemLibrary itemLibrary = new ItemLibrary(this);
    public final Blackboard blackboard = new Blackboard(this);
    public final GraphInspector inspector = new GraphInspector(this);
    public final GraphPreview preview = new GraphPreview(this);
    private final UIElement graphLogFooter = new UIElement();
    private final UIElement graphLogHeader = new UIElement();
    private final Label graphLogSummary = new Label();
    private final Label graphLogCount = new Label();
    private final ScrollerView graphLogList = new ScrollerView();

    /**
     * Optional instance-level veto consulted by {@link #dispatchCommand} before a command runs;
     * return {@code false} to block. Layered on top of the graph's own
     * {@link GraphModel#canExecuteCommand} policy (both must allow). For policy tied to the graph
     * definition, override {@link com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph#canExecuteCommand} instead.
     */
    @Nullable @Setter @Getter
    private Predicate<IGraphCommand> commandInterceptor;
    /** Observers notified after a command executes (see {@link #addCommandListener}). */
    private final List<GraphCommandListener> commandListeners = new ArrayList<>();
    /**
     * A view that shows a graph without letting it be changed — what a built-in resource opens as.
     *
     * <p>Enforced at the one place every structural change passes through ({@link #dispatchCommand}),
     * so a mutation added later is read-only-safe by default rather than by being remembered. The rest
     * of what this flag switches off is <em>presentation</em>: interactions whose feedback would be a
     * lie if the command behind them can never land — starting a node drag that would snap back, a
     * context menu of entries that all no-op, an inline value field that accepts a keystroke and
     * discards it.</p>
     *
     * @see #setReadOnly(boolean)
     */
    @Getter
    private boolean readOnly = false;

    /**
     * What copying graph elements puts on the shared {@link ClipboardManager}, so a copy outlives the
     * view it came from and pastes into any graph — a subgraph, another file, or an editable graph
     * from a read-only blueprint. Paste re-reads the tag with the current registries.
     *
     * @param tag    {@link GraphModel.CopyPasteData#tag()} of the copy; never mutated
     * @param anchor top-left of the copied cluster's bounding box, so paste can anchor it at the cursor
     */
    public record CopiedElements(CompoundTag tag, @Nullable Vector2f anchor) {
        public GraphModel.CopyPasteData toPasteData() {
            return new GraphModel.CopyPasteData(tag.copy(), Platform.getFrozenRegistry());
        }
    }

    // runtime
    private boolean requireFitGraph = false;
    @Getter
    private GraphChangeset changeset = new GraphChangeset();
    @Getter
    private final UIElement panelLayer = new UIElement();
    public final DockManager dockManager = new DockManager(this);
    private final Map<String, UIElement> layers = new HashMap<>();
    private final UIElement fallbackLayer = new UIElement();
    @Nullable @Getter
    private Graph graph;
    @Getter
    private final Map<Model, ModelElement> modelElements = new HashMap<>();
    @Getter
    private final Map<UUID, ModelElement> modelElementsByID = new HashMap<>();
    @Getter
    private final Map<UUID, Set<ModelElement>> modelDependencies = new HashMap<>();
    private final List<ElementUpdate> updatePipeline = new ArrayList<>();
    @Getter
    private boolean isUpdateBatching = false;
    private final Set<Model> waitToSelected = new HashSet<>();
    private final Set<Model> waitToDeSelected = new HashSet<>();
    @Getter
    private boolean isSelectionBatching = false;
    @Getter
    private boolean isMenuOpen = false;
    @Getter
    private final Set<Model> selected = Sets.newHashSet();
    @Getter @Nullable
    private Vector4f dragRegionSelection = null; // local rect
    @Getter
    protected boolean isWireDragging = false;
    @Getter
    protected HistoryStack historyStack = new HistoryStack();
    /** The value that was being edited when everything was made anew, by an undo for one. */
    @Nullable
    private OpenPopup reopening;
    private List<GraphLogger.Entry> graphLogEntries = List.of();
    /** The worst entry about each model, which its element shows. */
    private final Map<Model, GraphLogger.Level> graphLogLevels = new HashMap<>();
    private boolean graphLogExpanded = false;

    /** When true, drag-moved and newly-created elements snap their positions to {@link #gridSnapSize}. */
    @Getter
    private boolean snapToGrid = GraphViewPreferences.Entry.DEFAULTS.snapToGrid();
    /** Pixel granularity for snap-to-grid alignment. Runtime-mutable; default 16. */
    @Getter
    private float gridSnapSize = GraphViewPreferences.Entry.DEFAULTS.gridSnapSize();
    /**
     * When true, a drag also lines up with the edges and centres of nearby elements, and draws a
     * guide through whatever it lined up with. Takes precedence over the grid when both are in
     * reach — see {@link SnapEngine}.
     */
    @Getter
    private boolean snapToElements = GraphViewPreferences.Entry.DEFAULTS.snapToElements();
    /**
     * How close an edge has to come before it grabs, and how far away an element may be and still
     * count as something the user is lining up with. Both in <em>screen</em> pixels: they are
     * divided by the canvas zoom before use, so a snap feels the same size at any zoom.
     */
    @Getter @Setter
    private float elementSnapThreshold = 7f;
    @Getter @Setter
    private float elementSnapRange = 600f;
    /** Guides for the drag currently in progress, in canvas content coordinates. */
    @Getter
    private List<SnapGuide> snapGuides = List.of();
    private final SnapGuideElement snapGuideElement = new SnapGuideElement(this);
    /** Empty while nobody has moved a panel, so that a layout nobody chose is not kept either. */
    private List<PanelLayout> panels = List.of();

    /** Guards {@link #savePreferences()} while the remembered setup is being put back on. */
    private boolean applyingPreferences = false;
    /**
     * How every wire in this view is routed. View-wide rather than per wire, like
     * {@link #snapToGrid}: a graph with two wire styles in it reads as a rendering bug.
     *
     * <p>Not pushed to the wires — each {@link WireElement} notices the change on its next draw
     * and rebuilds, which also covers wires created after the change.</p>
     */
    @Getter
    private WireRouteStyle wireRouteStyle = GraphViewPreferences.Entry.DEFAULTS.wireStyle();


    public GraphView() {
        addClass("__node-graph-view__");

        graphView.addClass("__node-graph-view_canvas-view__");
        Style.defaultPipeline(this.graphView.getLayout(), l -> l.widthPercent(100).heightPercent(100));
        Style.defaultPipeline(this.graphView.getGraphViewStyle(), s -> s.maxScale(2f));

        panelLayer.addClass("__node-graph-view_panel-layer__");
        Style.defaultPipeline(this.panelLayer.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE).width(0).height(0));

        // header initial
        header.addClass("__ui-editor-view_header__");
        Style.defaultPipeline(header.getLayout(), l -> l
                .widthPercent(100)
                .height(16)
                .paddingAll(1)
                .flexDirection(FlexDirection.ROW));
        Style.defaultPipeline(header.getStyle(), s -> s.backgroundTexture(Sprites.RECT_SOLID));
        initHeaders();

        // canvas
        canvas.addClass("__node-graph-view_canvas__");
        Style.defaultPipeline(canvas.getLayout(), l -> l.widthPercent(100).flex(1));

        graphView.addEventListener(UIEvents.MOUSE_DOWN, this::onGraphViewMouseDown);
        graphView.addEventListener(UIEvents.MOUSE_UP, this::onGraphViewMouseUp);
        graphView.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onGraphViewDragSourceUpdate);
        graphView.addEventListener(UIEvents.DRAG_END, this::onGraphViewDragEnd);
        graphView.addEventListener(UIEvents.DRAG_PERFORM, this::onGraphViewDragPerform);
        fallbackLayer.addClass("__node-graph-view_fallback-layer__");
        fallbackLayer.setAllowHitTest(false);
        Style.defaultPipeline(fallbackLayer.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE));
        graphView.addContentChild(fallbackLayer);
        setLayers(List.of(PlacematElement.PLACEMAT_LAYER, WireElement.WIRE_LAYER, NodeElement.NODE_LAYER, StickyNoteElement.STICKY_NOTE_LAYER));
        addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onDragSourceUpdate);
        addEventListener(UIEvents.DRAG_END, this::onDragEnd);
        addEventListener(UIEvents.KEY_DOWN, this::onKeyDown);
        addEventListener(UIEvents.VALIDATE_COMMAND, this::onValidateCommand);
        addEventListener(UIEvents.EXECUTE_COMMAND, this::onExecuteCommand);

        setEnforceFocus(Consumers.nop());

        // ItemLibrary is hidden until explicitly shown — popup visibility is state-driven.
        Style.importantPipeline(itemLibrary.getLayout(), l -> l.display(TaffyDisplay.NONE));
        inspector.setHistoryStack(historyStack);

        initPanels();
        initGraphLogFooter();

        addChildren(header, canvas.addChildren(graphView, panelLayer, graphLogFooter));
    }


    protected void initHeaders() {
        // left section
        var leftSection = new UIElement();
        leftSection.addClass("__node-graph-view_header-left__");
        Style.defaultPipeline(leftSection.getLayout(), l -> l.flexDirection(FlexDirection.ROW).heightPercent(100).flex(1));
        var undoBtn = new Button();
        undoBtn.setText("graph.undo").setOnClick(event -> historyStack.undo());
        undoBtn.addClass("__node-graph-view_header-undo__");
        Style.defaultPipeline(undoBtn.getLayout(), l -> l.width(30));
        bindShortcutTooltip(undoBtn, EditorActions.UNDO, "Ctrl+Z");
        var redoBtn = new Button();
        redoBtn.setText("graph.redo").setOnClick(event -> historyStack.redo());
        redoBtn.addClass("__node-graph-view_header-redo__");
        Style.defaultPipeline(redoBtn.getLayout(), l -> l.width(30));
        bindShortcutTooltip(redoBtn, EditorActions.REDO, "Ctrl+Y / Ctrl+Shift+Z");
        leftSection.addChildren(undoBtn, redoBtn);

        // center section
        var centerSection = new UIElement();
        centerSection.addClass("__node-graph-view_header-center__");
        Style.defaultPipeline(centerSection.getLayout(), l -> l.heightPercent(100));

        // right section
        var rightSection = new UIElement();
        rightSection.addClass("__node-graph-view_header-right__");
        Style.defaultPipeline(rightSection.getLayout(), l -> l.flexDirection(FlexDirection.ROW)
                .justifyContent(AlignContent.FLEX_END)
                .gapAll(2)
                .heightPercent(100)
                .flex(1));
        var snapToggle = new Toggle();
        snapToggle.addClass("__node-graph-view_header-snap-toggle__");
        snapToggle.noText()
                .setOn(snapToGrid, false)
                .setOnToggleChanged(this::setSnapToGrid)
                .bindDataSource(SupplierDataSource.of(() -> snapToGrid));
        showIcon(snapToggle, Icons.GRID);
        Style.defaultPipeline(snapToggle.getLayout(), l -> l.width(14).heightPercent(100));
        Style.defaultPipeline(snapToggle.getStyle(), s -> s.tooltips("graph.snap_to_grid"));
        rightSection.addChild(snapToggle);

        var alignToggle = new Toggle();
        alignToggle.addClass("__node-graph-view_header-align-toggle__");
        alignToggle.noText()
                .setOn(snapToElements, false)
                .setOnToggleChanged(this::setSnapToElements)
                .bindDataSource(SupplierDataSource.of(() -> snapToElements));
        showIcon(alignToggle, Icons.MAGNET);
        Style.defaultPipeline(alignToggle.getLayout(), l -> l.width(14).heightPercent(100));
        Style.defaultPipeline(alignToggle.getStyle(), s -> s.tooltips("graph.snap_to_elements"));
        rightSection.addChild(alignToggle);

        var fitBtn = new Button();
        fitBtn.noText().setOnClick(event -> fitGraphChildren());
        fitBtn.addClass("__node-graph-view_header-fit-button__");
        Style.defaultPipeline(fitBtn.getLayout(), l -> l.width(14));
        Style.defaultPipeline(fitBtn.getStyle(), s -> s.tooltips("GraphView.fit", "GraphView.fit.tips"));
        var fitIcon = new UIElement().addClass("__white_icon__");
        fitIcon.addClass("__node-graph-view_header-fit-icon__");
        Style.defaultPipeline(fitIcon.getLayout(), l -> l.heightPercent(100).setAspectRatio(1));
        Style.defaultPipeline(fitIcon.getStyle(), s -> s.backgroundTexture(Icons.PAGE_FIT));
        fitBtn.addChild(fitIcon);
        rightSection.addChild(fitBtn);

        header.addChildren(leftSection, centerSection, rightSection);
    }

    /** What a toggle is for, where a theme would have a check mark. */
    private static void showIcon(Toggle toggle, IGuiTexture texture) {
        Style.defaultPipeline(toggle.getToggleStyle(), style -> style.baseTexture(Sprites.BORDER1_RT1_DARK).hoverTexture(Sprites.BORDER1_RT1));
        Style.importantPipeline(toggle.getToggleStyle(), style -> style.markTexture(IGuiTexture.EMPTY).unmarkTexture(IGuiTexture.EMPTY));
        var icon = new UIElement().addClass("__white_icon__");
        Style.defaultPipeline(icon.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).right(1).bottom(1));
        Style.defaultPipeline(icon.getStyle(), s -> s.backgroundTexture(texture));
        toggle.toggleButton.addChild(icon);
    }

    protected void initPanels() {
        var bbPanel = new GraphPanel(this, blackboard);
        var insPanel = new GraphPanel(this, inspector);
        var prevPanel = new GraphPanel(this, preview);
        Style.defaultPipeline(bbPanel.getLayout(), l -> l.width(160));
        panelLayer.addChildren(bbPanel, insPanel, prevPanel);
        dockManager.register(bbPanel, DockSlot.TOP_LEFT);
        dockManager.register(insPanel, DockSlot.TOP_RIGHT);
        dockManager.register(prevPanel, DockSlot.BOTTOM_RIGHT);
    }

    protected void initGraphLogFooter() {
        graphLogFooter.addClass("__node-graph-view_log-footer__");
        Style.defaultPipeline(graphLogFooter.getLayout(), l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(8)
                .right(8)
                .bottom(8)
                .height(16)
                .paddingAll(3)
                .gapAll(2));
        Style.defaultPipeline(graphLogFooter.getStyle(), s -> s.background(
                new SDFRectTexture()
                        .setRadius(4)
                        .setStroke(0.5f)
                        .setColor(0xCC1E1F22)
                        .setBorderColor(0xAA7F8084)));
        Style.importantPipeline(graphLogFooter.getLayout(), l -> l.display(TaffyDisplay.NONE));
        graphLogFooter.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (!graphLogEntries.isEmpty()) {
                setGraphLogExpanded(!graphLogExpanded);
            }
            event.stopPropagation();
        });

        graphLogHeader.addClass("__node-graph-view_log-header__");
        Style.defaultPipeline(graphLogHeader.getLayout(), l -> l
                .height(10)
                .widthPercent(100)
                .flexDirection(FlexDirection.ROW)
                .alignItems(AlignItems.CENTER)
                .gapAll(4));

        graphLogSummary.addClass("__node-graph-view_log-summary__");
        graphLogSummary.setText(Component.empty());
        Style.defaultPipeline(graphLogSummary.getLayout(), l -> l.flex(1).heightPercent(100));
        Style.defaultPipeline(graphLogSummary.getTextStyle(), s -> s
                .textAlignVertical(Vertical.CENTER)
                .textWrap(TextWrap.HOVER_ROLL)
                .textShadow(false));
        Style.defaultPipeline(graphLogSummary.getStyle(), s -> s.clip(Clip.SCISSOR));

        graphLogCount.addClass("__node-graph-view_log-count__");
        graphLogCount.setText(Component.empty());
        Style.defaultPipeline(graphLogCount.getLayout(), l -> l.width(42).heightPercent(100));
        Style.defaultPipeline(graphLogCount.getTextStyle(), s -> s
                .textAlignVertical(Vertical.CENTER)
                .textWrap(TextWrap.HIDE)
                .textColor(ColorPattern.LIGHT_GRAY.color)
                .textShadow(false));

        graphLogList.addClass("__node-graph-view_log-list__");
        Style.defaultPipeline(graphLogList.getLayout(), l -> l.widthPercent(100).flex(1));
        graphLogList.scrollerStyle(style -> style
                .mode(ScrollerMode.VERTICAL)
                .horizontalScrollDisplay(ScrollDisplay.NEVER)
                .verticalScrollDisplay(ScrollDisplay.AUTO));
        Style.importantPipeline(graphLogList.getLayout(), l -> l.display(TaffyDisplay.NONE));

        graphLogHeader.addChildren(graphLogSummary, graphLogCount);
        graphLogFooter.addChildren(graphLogHeader, graphLogList);
    }

    /**
     * Sets the layer configuration for this {@code GraphEditor} instance using the specified order of layers.
     * Each layer is represented as a {@code UIElement} and will be added to the {@code graphView}.
     *
     * @param layerOrder A list of layer names defining the order in which the layers should exist.
     *                   Layer names should be unique and will be used as IDs for {@code UIElement}.
     * @return The current {@code GraphEditor} instance to allow method chaining.
     */
    public GraphView setLayers(List<String> layerOrder) {
        layers.values().forEach(UIElement::removeSelf);
        layers.clear();
        for (var layerName : layerOrder) {
            var layer = new UIElement();
            // setId is preserved here because getLayer() looks layers up by id-as-key, but we also
            // expose an internal class so stylesheets can target each layer.
            layer.setId(layerName);
            layer.addClass("__node-graph-view_layer__");
            layer.addClass("__node-graph-view_layer-" + layerName.toLowerCase() + "__");
            layer.setAllowHitTest(false);
            Style.defaultPipeline(layer.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE));
            graphView.addContentChild(layer);
            layers.put(layerName, layer);
        }
        // Guides belong over the content, and content children draw in the order they were added —
        // so a layer set installed after construction would otherwise bury them.
        snapGuideElement.removeSelf();
        graphView.addContentChild(snapGuideElement);
        return this;
    }

    /**
     * Retrieves a {@link UIElement} corresponding to the specified layer name.
     * If the layer name is not found or is null/empty, the fallback layer or {@code null} is returned.
     *
     * @param layerName the name of the layer to retrieve; this can be {@code null}.
     * @return the {@link UIElement} for the specified layer name, or {@code null} if the layer is not found or if the input is invalid.
     */
    public @Nullable UIElement getLayer(@Nullable String layerName) {
        if (layerName == null || layerName.isEmpty()) return null;
        return layers.getOrDefault(layerName, fallbackLayer);
    }

    /**
     * Loads a new {@link Graph} into the current {@code GraphView}. If a graph is already loaded,
     * it is cleared before the new graph is added. Updates the user interface elements to reflect
     * the newly loaded graph.
     *
     * @param graph the {@link Graph} to be loaded into the view. This parameter can be {@code null}.
     *              If {@code null}, the view will be cleared and no graph will be loaded.
     * @return the current {@code GraphView} instance to allow method chaining.
     */
    /**
     * Switches this view between authoring and viewing.
     *
     * <p>Set it <em>before</em> {@link #loadGraph}: the inline port editors are built as the UI tree is
     * built and read the flag as they go, so flipping it afterwards leaves the ones already on screen
     * editable until something else rebuilds them.</p>
     *
     * @see #readOnly
     */
    public GraphView setReadOnly(boolean readOnly) {
        if (this.readOnly == readOnly) return this;
        this.readOnly = readOnly;
        // The two panels that author a graph rather than describe it. Left visible, because reading a
        // built-in blueprint's variables and node options is the whole point of being able to open it —
        // an inactive element still draws, it just stops taking input.
        blackboard.setActive(!readOnly);
        inspector.setActive(!readOnly);
        header.select(".__node-graph-view_header-undo__").forEach(e -> e.setActive(!readOnly));
        header.select(".__node-graph-view_header-redo__").forEach(e -> e.setActive(!readOnly));
        return this;
    }

    /**
     * Turns {@code graph}, just serialized for being saved, into what is written: for what is kept with a graph
     * without being a change of it, which would make it unsaved again.
     */
    public CompoundTag toSave(CompoundTag graph) {
        return graph;
    }

    public GraphView loadGraph(@Nullable Graph graph) {
        clearGraph();
        this.graph = graph;
        if (this.graph == null) return this;
        // Before anything is built: the wire style decides how every wire's geometry comes out, and
        // adopting it afterwards would make the first frame show the old one.
        applyPreferences(GraphViewPreferences.get(graph.getClass()));
        this.itemLibrary.onLoadGraph(graph.graphModel);
        // Warm the supported-type probe here, on the thread that owns this graph. It is cached per
        // graph class, so this costs nothing after the first graph of a type — but it decides WHICH
        // thread pays for it, and the blackboard's type picker would otherwise be first, from its
        // background search thread, building models in a graph this view is already ticking.
        // See CustomGraphModelImpl.detectSupportedTypes.
        graph.getSupportTypes();
        buildUITree(this.graph.graphModel);
        requireFitGraph = true;
        // Push initial snapshot so the first command can be undone
        historyStack.clearHistory();
        var provider = Platform.getFrozenRegistry();
        var output = TagValueOutput.createWithContext(ProblemReporter.Collector.DISCARDING, provider);
        graph.graphModel.serialize(output);
        var initialTag = output.buildResult();
        historyStack.pushHistory(Component.translatable("initial"),
                EditAction.of(
                        () -> { graph.graphModel.deserialize(TagValueInput.create(ProblemReporter.Collector.DISCARDING, provider, initialTag)); rebuildGraphUI(); },
                        () -> { graph.graphModel.deserialize(TagValueInput.create(ProblemReporter.Collector.DISCARDING, provider, initialTag)); rebuildGraphUI(); }
                ), null, false);
        refreshGraphLogger();
        return this;
    }

    /**
     * A wire from {@code port} was let go where there is nothing to connect it to.
     *
     * @return whether that was dealt with; otherwise the nodes that fit are offered
     */
    protected boolean dropWireOutside(PortModel port, Vector2f worldPosition) {
        return false;
    }

    public void clearGraph() {
        this.modelElements.clear();
        this.modelElementsByID.clear();
        this.modelDependencies.clear();
        this.selected.clear();
        this.layers.values().forEach(UIElement::clearAllChildren);
        this.isWireDragging = false;
        this.changeset.clear();
        this.inspector.clear();
        this.blackboard.clear();
        this.graphLogEntries = List.of();
        this.graphLogLevels.clear();
        this.graphLogExpanded = false;
        updateGraphLogFooter();
    }

    /**
     * Rebuilds the entire graph UI from the current graph model state.
     * Used after undo/redo to synchronize the UI with the deserialized model.
     */
    public void rebuildGraphUI() {
        if (graph == null) return;
        var rows = popupOwners();
        var open = rows.stream().filter(row -> row.getPopupFrame().isOpen()).findFirst().orElse(null);
        if (open != null) reopening = new OpenPopup(rows.indexOf(open), rows.size(), open.getClass());
        clearGraph();
        graph.graphModel.getCurrentGraphChangeDescription().clear();
        buildUITree(graph.graphModel);
        refreshGraphLogger();
    }

    private record OpenPopup(int row, int rows, Class<?> type) {
    }

    private List<PopupFrame.Owner> popupOwners() {
        return selfAndAllChildren().filter(PopupFrame.Owner.class::isInstance).map(PopupFrame.Owner.class::cast).toList();
    }

    private void reopenPopup() {
        if (reopening == null) return;
        var rows = popupOwners();
        var open = reopening;
        reopening = null;
        if (rows.size() == open.rows && rows.get(open.row).getClass() == open.type) rows.get(open.row).show();
    }

    /**
     * Manually reruns the graph diagnostic hook and refreshes the floating logger footer.
     */
    public void refreshGraphLogger() {
        if (graph == null) {
            graphLogEntries = List.of();
            graphLogLevels.clear();
            graphLogExpanded = false;
            updateGraphLogFooter();
            return;
        }

        var logger = new GraphLogger();
        try {
            graph.graphModel.onGraphChanged(logger);
        } catch (RuntimeException e) {
            LDLib2.LOGGER.error("Graph validation hook failed", e);
            logger.error(Component.literal("Graph validation hook failed: " + e.getMessage()));
        }
        graphLogEntries = logger.getSortedEntries();
        graphLogLevels.clear();
        for (var entry : graphLogEntries) {
            if (entry.context() instanceof Model model) graphLogLevels.putIfAbsent(model, entry.level());
        }
        if (graphLogEntries.isEmpty()) {
            graphLogExpanded = false;
        }
        updateGraphLogFooter();
    }

    /** How bad the worst thing is that {@link Graph#onGraphChanged} logged about {@code model}; null for nothing. */
    public @Nullable GraphLogger.Level getLoggedLevel(Model model) {
        return graphLogLevels.get(model);
    }

    /** What {@link Graph#onGraphChanged} logged about {@code model}, the worst first. */
    public List<GraphLogger.Entry> getLogged(Model model) {
        return graphLogEntries.stream().filter(entry -> entry.context() == model).toList();
    }

    /** Does what a message of the log offers, as one step of the history. */
    public void apply(GraphLogger.Fix fix) {
        dispatchCommand(new UndoableGraphCommand() {
            @Override
            public void execute() {
                fix.change().run();
            }

            @Override
            public Component getCommandName() {
                return fix.name();
            }
        });
    }

    /** Selects {@code model} and brings it to the middle of the canvas. */
    public void reveal(Model model) {
        var element = getModelElement(model);
        if (element == null) return;
        batchSelection(() -> {
            clearAllSelected();
            addSelected(model);
        });
        graphView.centerOn(element.getPositionX() + element.getSizeWidth() / 2f - graphView.getContentX(),
                element.getPositionY() + element.getSizeHeight() / 2f - graphView.getContentY());
    }

    protected void setGraphLogExpanded(boolean expanded) {
        graphLogExpanded = expanded && !graphLogEntries.isEmpty();
        updateGraphLogFooter();
    }

    protected void updateGraphLogFooter() {
        graphLogList.clearAllScrollViewChildren();
        if (graphLogEntries.isEmpty()) {
            graphLogSummary.setText(Component.empty());
            graphLogCount.setText(Component.empty());
            Style.importantPipeline(graphLogFooter.getLayout(), l -> l.display(TaffyDisplay.NONE));
            return;
        }

        var first = graphLogEntries.getFirst();
        // the list says it all once more
        graphLogSummary.setText(graphLogExpanded ? Component.translatable("graph.logger.title") : formatGraphLogEntry(first));
        Style.importantPipeline(graphLogSummary.getTextStyle(), s -> s.textColor(graphLogExpanded ? ColorPattern.LIGHT_GRAY.color : graphLogLevelColor(first.level())));
        graphLogCount.setText(graphLogEntries.size() > 1
                ? Component.translatable("graph.logger.count", graphLogEntries.size())
                : Component.empty());

        float rows = 0;
        if (graphLogExpanded) {
            for (var entry : graphLogEntries) {
                graphLogList.addScrollViewChild(createGraphLogRow(entry));
                rows += graphLogRowHeight(entry);
            }
        }
        float height = graphLogExpanded ? Math.min(96, 28 + rows) : 16;

        Style.importantPipeline(graphLogFooter.getLayout(), l -> l
                .display(TaffyDisplay.FLEX)
                .height(height));
        Style.importantPipeline(graphLogList.getLayout(), l -> l
                .display(graphLogExpanded ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
    }

    /** Between the panels at the bottom, if there is room for it there. */
    private void placeGraphLogFooter() {
        if (!graphLogFooter.isDisplayed()) return;
        float left = widthOf(DockSlot.BOTTOM_LEFT), right = widthOf(DockSlot.BOTTOM_RIGHT);
        boolean fits = canvas.getSizeWidth() - left - right > 160;
        Style.defaultPipeline(graphLogFooter.getLayout(), l -> l.left(fits ? left + 8 : 8).right(fits ? right + 8 : 8));
    }

    private float widthOf(DockSlot corner) {
        var panel = dockManager.getCornerPanel(corner);
        return panel == null || !panel.isDisplayed() ? 0 : panel.getSizeWidth();
    }

    private int graphLogRowHeight(GraphLogger.Entry entry) {
        return entry.fixes().isEmpty() || isReadOnly() ? 12 : 16;
    }

    protected UIElement createGraphLogRow(GraphLogger.Entry entry) {
        var row = new UIElement();
        row.addClass("__node-graph-view_log-row__");
        Style.defaultPipeline(row.getLayout(), l -> l
                .widthPercent(100)
                .height(graphLogRowHeight(entry))
                .paddingAll(1)
                .gapAll(2)
                .alignItems(AlignItems.CENTER)
                .flexDirection(FlexDirection.ROW));

        var label = new Label();
        label.addClass("__node-graph-view_log-row-label__");
        label.setText(formatGraphLogEntry(entry));
        Style.defaultPipeline(label.getLayout(), l -> l.flex(1).heightPercent(100));
        Style.defaultPipeline(label.getTextStyle(), s -> s
                .textAlignVertical(Vertical.CENTER)
                .textWrap(TextWrap.HOVER_ROLL)
                .textColor(graphLogLevelColor(entry.level()))
                .textShadow(false));
        Style.defaultPipeline(label.getStyle(), s -> s.clip(Clip.SCISSOR));
        row.addChild(label);
        if (!isReadOnly()) {
            for (var fix : entry.fixes()) row.addChild(createFixButton(fix));
        }
        if (entry.context() instanceof Model model && getModelElement(model) != null) {
            row.addEventListener(UIEvents.MOUSE_DOWN, event -> {
                reveal(model);
                event.stopPropagation();
            });
        }
        return row;
    }

    /** The button that does what a message of the log offers. */
    public Button createFixButton(GraphLogger.Fix fix) {
        var button = new Button();
        button.addClass("__node-graph-view_log-fix__");
        button.setText(fix.name()).setOnClick(event -> apply(fix));
        button.addEventListener(UIEvents.MOUSE_DOWN, UIEvent::stopPropagation);
        return button;
    }

    protected Component formatGraphLogEntry(GraphLogger.Entry entry) {
        return Component.literal("")
                .append(graphLogLevelComponent(entry.level()))
                .append(Component.literal(": "))
                .append(entry.message());
    }

    protected Component graphLogLevelComponent(GraphLogger.Level level) {
        return switch (level) {
            case ERROR -> Component.translatable("graph.logger.level.error");
            case WARNING -> Component.translatable("graph.logger.level.warning");
            case INFO -> Component.translatable("graph.logger.level.info");
        };
    }

    protected int graphLogLevelColor(GraphLogger.Level level) {
        return switch (level) {
            case ERROR -> ColorPattern.BRIGHT_RED.color;
            case WARNING -> ColorPattern.YELLOW.color;
            case INFO -> ColorPattern.LIGHT_BLUE.color;
        };
    }

    public void fitGraphChildren() {
        fitGraphChildren(15);
    }

    /**
     * Adjusts the graph view to fit all visible and displayed children within its bounds,
     * adding the specified padding around the edges.
     *
     * The method calculates the minimal and maximal bounds of all visible child elements
     * within the graph and resizes the graph view's viewport accordingly, ensuring
     * all elements are fully contained with a margin defined by {@code padding}.
     *
     * @param padding the additional space in pixels to include around the boundaries
     *                of the visible child elements when resizing the graph view.
     *                A positive value increases the margin, while a value of zero
     *                only fits the exact boundaries.
     */
    public void fitGraphChildren(float padding) {
        fit(modelElements.values(), padding);
    }

    /** Brings what is selected into view, or everything if nothing is. */
    public void fitSelection() {
        var chosen = selected.stream().map(this::getModelElement).filter(Objects::nonNull).toList();
        fit(chosen.isEmpty() ? modelElements.values() : chosen, 15);
    }

    protected void fit(Collection<? extends ModelElement> elements, float padding) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        boolean has = false;

        for (var child : elements) {
            if (!child.isDisplayed() || !child.isVisible()) continue;
            float x = child.getPositionX() - graphView.getContentX();
            float y = child.getPositionY() - graphView.getContentY();
            float w = child.getSizeWidth();
            float h = child.getSizeHeight();
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x + w);
            maxY = Math.max(maxY, y + h);
            has = true;
        }

        if (!has) return;

        fitGraph(minX, minY, maxX, maxY, padding);
    }

    public void fitGraph(float minX, float minY, float maxX, float maxY, float padding) {
        minX -= padding; minY -= padding;
        maxX += padding; maxY += padding;

        graphView.fit(minX, minY, maxX, maxY, 0.1f);
    }

    /**
     * Constructs and initializes the UI tree for the provided {@link GraphModel}.
     * This involves creating and adding UI elements for various components such as
     * placeholders, nodes, wires, and placemats, based on the model structure.
     *
     * @param graphModel the {@link GraphModel} containing the data structure
     *                   representing the graph, including placeholders, nodes,
     *                   wires, and placemats. This model is used to generate
     *                   corresponding UI elements.
     */
    protected void buildUITree(GraphModel graphModel) {
        // changes are resolved here
        graphModel.getCurrentGraphChangeDescription().clear();
        // placeholders
        for (var placeholder : graphModel.getPlaceholders()) {
            switch (placeholder) {
                case DeclarationModel declarationModel: continue;
                case WirePlaceHolder wirePlaceHolder:
                    createWireUI(wirePlaceHolder);
                    continue;
                case NodePlaceholder nodePlaceholder:
                    createAndAddModelElement(nodePlaceholder);
                    break;
                default: break;
            }
        }

//        ContentViewContainer.Add(m_MarkersParent);
//        m_MarkersParent.Clear();

        // nodes
        for (var nodeModel : graphModel.getNodeModels()) {
            // GraphModel.removeNode replaces the slot with null instead of compacting the list
            // (so indices stay stable across edits) — same null-slot pattern as wireModels. Skip
            // those gaps before touching the model.
            if (nodeModel == null) continue;
            // skip nodes that require container, e.g., BlockNodeModel
            if (nodeModel.needsContainer()) continue;
            // The preview panel is rendered inside the node element (see NodeElement#buildPreviewPart),
            // so we don't register a separate top-level element for the preview model here.
            createAndAddModelElement(nodeModel);
        }

        // sticky notes
        for (var stickyNoteModel : graphModel.getStickyNoteModels()) {
            createAndAddModelElement(stickyNoteModel);
        }

        // reroute points — before the wires, so a wire's first update already sees the dots it is
        // routed through and hooks their LAYOUT changes. Otherwise a dot dragged straight after a
        // graph rebuild would leave its wires behind.
        for (var reroutePoint : graphModel.getWireReroutePointModels()) {
            createAndAddModelElement(reroutePoint);
        }

        // wire
        int index = 0;
        for (var wire : graphModel.getWireModels()) {
            if (!createWireUI(wire)) {
                LDLib2.LOGGER.warn("wire {} cannot be restored: {}", index, wire);
            }
            index++;
        }

        // placemats
        var placemats = new ArrayList<ModelElement>();
        for (var placematModel : graphModel.getPlacematModels()) {
            var placematUI = createAndAddModelElement(placematModel);
            if (placematUI != null) placemats.add(placematUI);
        }

        // We need to do this after all graph elements are created.
        for (var placemat : placemats) {
            placemat.updateElement(ModelUpdateVisitor.UNSPECIFIED);
        }

        // variables
        blackboard.doCompleteUpdate();
    }

    public UIElement getContentViewContainer() {
        return graphView.contentRoot;
    }

    /**
     * Dispatches a command to be executed on the current graph model.
     * The command is applied only if the graph is not {@code null}.
     *
     * @param command the {@link IGraphCommand} instance to execute. The command cannot be {@code null}.
     * @return {@code true} if the command was successfully dispatched and executed; {@code false} if the graph is {@code null}.
     */
    public boolean dispatchCommand(IGraphCommand command) {
        if (graph == null) return false;
        if (readOnly) return false;
        var graphModel = graph.graphModel;
        // before-veto: the graph's own policy AND the optional instance interceptor must both allow.
        if (!graphModel.canExecuteCommand(command)) return false;
        if (commandInterceptor != null && !commandInterceptor.test(command)) return false;
        command.execute(this, graphModel);
        // post-execute: graph hook first, then registered listeners (copy to tolerate mutation).
        graphModel.onCommandExecuted(command);
        if (!commandListeners.isEmpty()) {
            for (var listener : List.copyOf(commandListeners)) {
                listener.onCommandExecuted(command, this, graphModel);
            }
        }
        refreshGraphLogger();
        return true;
    }

    /** Registers an observer notified after each command executes. */
    public GraphView addCommandListener(GraphCommandListener listener) {
        if (listener != null && !commandListeners.contains(listener)) {
            commandListeners.add(listener);
        }
        return this;
    }

    /** Removes a previously-registered command listener. */
    public boolean removeCommandListener(GraphCommandListener listener) {
        return commandListeners.remove(listener);
    }

    public boolean batchUpdate() {
        var isBatching = isUpdateBatching;
        isUpdateBatching = true;
        return !isBatching;
    }

    public void batchUpdate(Runnable runnable) {
        var isBatching = isUpdateBatching;
        isUpdateBatching = true;
        runnable.run();
        if (!isBatching) {
            endBatchUpdate();
        }
    }

    /**
     * Dispatches an update operation to the specified {@link ModelElement} using the provided
     * {@link ElementUpdateVisitor}. If batch updating is enabled, the update is added to a pipeline
     * of pending updates; otherwise, it is executed immediately.
     *
     * @param element the {@link ModelElement} to update. This parameter cannot be {@code null}.
     * @param visitor the {@link ElementUpdateVisitor} responsible for performing the update logic. This parameter cannot be {@code null}.
     */
    public void dispatchUpdate(ModelElement element, ElementUpdateVisitor visitor) {
        if (isUpdateBatching) {
            updatePipeline.add(new ElementUpdate(element, visitor));
        } else {
            element.updateElement(visitor);
        }
    }

    /**
     * Ends the batch update process and applies all pending updates in the update pipeline.
     *
     * This method transitions {@code isUpdateBatching} to {@code false} after processing
     * all elements in the {@code updatePipeline}. During execution, the pipeline is repeatedly
     * cleared and processed until it becomes empty. Each update task invokes the
     * {@code updateElement} method for the respective {@code element} with its provided
     * {@code visitor}.
     *
     * Ensure that this method is called after invoking corresponding batch-initiating logic
     * to process accumulated updates.
     */
    public void endBatchUpdate() {
        isUpdateBatching = true;
        while (!updatePipeline.isEmpty()) {
            var copied = List.copyOf(updatePipeline);
            updatePipeline.clear();
            copied.forEach(e -> e.element.updateElement(e.visitor));
        }
        isUpdateBatching = false;
    }

    protected void registerModelElement(ModelElement element) {
        if (element.getModel() == null) return;
        modelElements.put(element.getModel(), element);
        modelElementsByID.put(element.getModel().getUid(), element);
    }

    protected void unregisterModelElement(ModelElement element) {
        if (element.getModel() == null) return;
        modelElements.remove(element.getModel());
        modelElementsByID.remove(element.getModel().getUid());
    }

    /**
     * Adds a dependency between a model and a UI.
     */
    public void addModelDependency(UUID uid, ModelElement ui) {
        modelDependencies.computeIfAbsent(uid, u -> new HashSet<>()).add(ui);
    }

    /**
     * Removes a dependency between a model and a UI.
     */
    public void removeModelDependency(UUID uid, ModelElement ui) {
        Optional.ofNullable(modelDependencies.get(uid)).ifPresent(set -> set.remove(ui));
    }

    public Set<ModelElement> getModelDependencies(UUID uid) {
        return modelDependencies.getOrDefault(uid, Collections.emptySet());
    }

    public @Nullable ModelElement getModelElement(@Nullable Model model) {
        return modelElements.get(model);
    }

    public @Nullable ModelElement getModelElement(@Nullable UUID uid) {
        return modelElementsByID.get(uid);
    }

    /**
     * Adds a graph element to the appropriate layer in the graph view.
     *
     * @param element the {@link ModelElement} to add. This can be {@code null}.
     * @return {@code true} if the element was successfully added to the graph view, {@code false} otherwise.
     */
    public boolean addElement(@Nullable ModelElement element) {
        if (element == null) return false;
        var layer = getLayer(element.getLayerName());
        if (layer == null) return false;
        var model = element.getModel();
        element.setGraphView(this);
        layer.addChild(element);
        wireSelectableElement(element);
        if (model instanceof IMovable movable) {
            // position is driven by the model — pin via IMPORTANT.
            Style.importantPipeline(element.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE)
                    .left(movable.getPosition().x)
                    .top(movable.getPosition().y));
        }
        return true;
    }

    /**
     * Wires MOUSE_DOWN selection + drag-to-move for a {@link ModelElement}. Called automatically
     * by {@link #addElement} for top-level graph elements; nested elements (e.g. block nodes
     * inside a context) must call it explicitly because they are not added to a layer.
     */
    public void wireSelectableElement(@Nullable ModelElement element) {
        if (element == null || !element.isSelectable() || element.getModel() == null) return;
        // Elements can opt out of the body-wide handler and wire their own drag handle instead
        // (e.g. PlacematElement drags only via its title bar and lets body clicks region-select).
        if (!element.wantsDefaultMouseWiring()) return;
        element.addEventListener(UIEvents.MOUSE_DOWN, event -> onGraphElementMouseDown(element, event),
                element.isGraphMouseDownCaptured());
    }

    /**
     * Handles a {@code MOUSE_DOWN} on a graph element: updates selection (respecting Ctrl for
     * additive selection) and starts a {@link DragMove} for all selected movables. Extracted from
     * {@link #wireSelectableElement} so opted-out elements (e.g. a placemat's title bar) can reuse the
     * exact same select + drag behavior from their own handle sub-element.
     */
    public void onGraphElementMouseDown(ModelElement element, UIEvent event) {
        var model = element.getModel();
        if (model == null || !element.allowGraphMouseDown(event)) return;
        var tagetWasSelected = isSelected(model);
        batchSelection(() -> {
            // select node
            if (!event.isCtrlDown() && !isSelected(model)) {
                clearAllSelected();
            }
            addSelected(model);
            moveElementTop(element);
        });

        // A drag only ever *looks* like it moved something: the element's position is pinned while
        // dragging and the model is written by the MoveElementsCommand at drag end, which read-only
        // refuses — so the node would snap back. Selection above still works, so a read-only graph can
        // be clicked through and inspected.
        if (readOnly) return;

        // drag movable — include fully contained nodes when dragging a placemat. Filter
        // by the MOVABLE capability so non-movable nodes (e.g. BlockNodeModel) don't
        // start a DragMove that would preempt their own drag-reorder handlers.
        var movablesList = new ArrayList<>(selected.stream()
                .filter(m -> m instanceof IMovable
                        && (!(m instanceof GraphElementModel gem) || gem.isMovable()))
                .toList());
        for (var sel : new ArrayList<>(movablesList)) {
            if (sel instanceof PlacematModel pm) {
                java.util.function.Function<com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.AbstractNodeModel, Vector2f> sizeLookup = node -> {
                    var nodeEl = getModelElement(node);
                    return nodeEl != null ? new Vector2f(nodeEl.getSizeWidth(), nodeEl.getSizeHeight()) : null;
                };
                for (var contained : pm.getContainedNodes(sizeLookup)) {
                    if (contained != null && !movablesList.contains(contained)) {
                        movablesList.add(contained);
                    }
                }
            }
        }
        var movables = List.copyOf(movablesList);
        if (movables.isEmpty()) return;
        var width = 12;
        var height = 12;
        startDrag(new DragMove(tagetWasSelected, model, movables), Icons.MOVE).setDragTexture(- width / 2f, -height / 2f, width, height);
    }

    /**
     * Removes a graph element from the graph view.
     * @param element the {@link ModelElement} to remove. This can be {@code null}.
     * @return {@code true} if the element was successfully removed from the graph view, {@code false} otherwise.
     */
    public boolean removeElement(@Nullable ModelElement element) {
        if (element != null) {
            // remove from selected
            if (selected.contains(element.getModel())) {
                removeSelected(element.getModel());
            }
            var layer = getLayer(element.getLayerName());
            if (layer != null && layer.removeChild(element)) {
                element.clearDependencies();
                element.setGraphView(null);
                return true;
            }
        }
        return false;
    }

    /**
     * Creates a new {@link ModelElement} instance based on the provided model and adds it
     * to the graph view. If the model is already associated with an existing {@link ModelElement},
     * the existing element is returned instead.
     *
     * <br>
     * Besides, it will do {@link ModelElement#doCompleteUpdate()} to initialize the elements.
     *
     * @param model the {@link Model} that serves as the basis for creating
     *              a {@link ModelElement}. This can be an instance of {@link IGraphElementUIModel}.
     *              If {@code null} or if the model fails to create a valid {@link ModelElement},
     *              the method will return {@code null}.
     *
     * @return the created {@link ModelElement}, or an existing instance if one is already
     *         associated with the provided model. Returns {@code null} if the model is not
     *         of a compatible type, if no element could be created, or if an error occurs
     *         during creation.
     */
    @Nullable
    public ModelElement createAndAddModelElement(@Nullable Model model) {
        if (model instanceof IGraphElementUIModel graphElement) {
            var element = modelElements.get(model);
            if (element != null) return element;
            var elementUI = graphElement.createElementUI();
            if (elementUI != null && addElement(elementUI)) {
                elementUI.doCompleteUpdate();
            }
            return elementUI;
        }
        return null;
    }

    public void moveElementTop(ModelElement element) {
        // move to the top of the layer
        var layer = getLayer(element.getLayerName());
        if (layer != null && layer.hasChild(element) && layer.getChildren().size() > (element.getSiblingIndex() + 1)) {
            layer.removeChild(element);
            layer.addChild(element);
        }
    }

    /**
     * Toggles the selection batching state for the current operation.
     * If selection batching is already active, it sets the state to active again
     * and returns {@code false}. If selection batching is inactive, it activates
     * the state and returns {@code true}.
     *
     * @return {@code true} if selection batching was previously inactive and has now been activated,
     *         {@code false} if selection batching was already active.
     */
    public boolean batchSelection() {
        var isBatching = isSelectionBatching;
        isSelectionBatching = true;
        return !isBatching;
    }

    /**
     * Executes the provided {@code Runnable} within a batch selection context.
     * Ensures that selection batching is enabled during execution
     * and disables it afterward if it was not already enabled.
     *
     * @param runnable the {@code Runnable} task to be executed within the batch selection context
     */
    public void batchSelection(Runnable runnable) {
        var isBatching = isSelectionBatching;
        isSelectionBatching = true;
        runnable.run();
        if (!isBatching) {
            endBatchSelection();
        }
    }

    /**
     * Ends the batch selection process and processes changes in selection.
     *
     * This method finalizes the current batch selection operations by handling
     * pending additions and removals of models from the selection. It ensures that:
     * <ul>
     * - Models in the {@code waitToSelected} set are added to the {@code selected} set.
     * - Models in the {@code waitToDeSelected} set are removed from the {@code selected} set.
     * - Calls the {@code onSelectionChanged} method on the corresponding elements of models
     *   whose selection state has been updated.
     * </ul>
     * Once all pending operations are processed, the batching mode is disabled.
     *
     * Note:
     * - The method ensures that no duplicate notifications are triggered for models.
     * - {@code isSelectionBatching} is temporarily set to {@code true} during processing,
     *   and reset to {@code false} once the method completes execution.
     *
     * Dependencies:
     * - {@link Model} represents the model being selected or deselected.
     * - {@code modelElements} is a mapping of models to their corresponding elements
     *   that can respond to selection changes.
     */
    public void endBatchSelection() {
        isSelectionBatching = true;
        var currentSelection = new HashSet<>(selected);
        Set<Model> toNotify = new HashSet<>();
        while (!waitToSelected.isEmpty() || !waitToDeSelected.isEmpty()) {
            if (!waitToSelected.isEmpty()) {
                var copyAdded = List.copyOf(waitToSelected);
                waitToSelected.clear();
                for (var model : copyAdded) {
                    if (!selected.contains(model)) {
                        selected.add(model);
                        toNotify.add(model);
                    }
                }
            }
            if (!waitToDeSelected.isEmpty()) {
                var copyRemoved = List.copyOf(waitToDeSelected);
                waitToDeSelected.clear();
                for (var model : copyRemoved) {
                    if (selected.contains(model)) {
                        selected.remove(model);
                        toNotify.add(model);
                    }
                }
            }
        }
        for (Model model : toNotify) {
            var element = modelElements.get(model);
            if (element != null) {
                element.onSelectionChanged();
            }
        }
        if (!currentSelection.equals(selected)) {
            inspector.clear();
            if (selected.size() == 1) {
                var model = selected.iterator().next();
                var element = modelElements.get(model);
                if (element != null) {
                    element.onSelectionInspect(inspector);
                }
            }
        }
        isSelectionBatching = false;
    }

    public void addSelected(Model model) {
        batchSelection(() -> {
            waitToSelected.add(model);
            waitToDeSelected.remove(model);
        });
    }

    public void removeSelected(Model model) {
        batchSelection(() -> {
            waitToDeSelected.add(model);
            waitToSelected.remove(model);
        });
    }

    public void clearAllSelected() {
        batchSelection(() -> {
            waitToDeSelected.addAll(selected);
            waitToSelected.clear();
        });
    }

    public boolean isSelected(Model nodeModel) {
        return selected.contains(nodeModel);
    }

    /** Selects what a region selection covering the whole canvas would, so the blackboard stays out of it. */
    public void selectAllElements() {
        var everywhere = new Vector4f(-1e9f, -1e9f, 2e9f, 2e9f);
        batchSelection(() -> modelElements.forEach((model, element) -> {
            if (element.isSelectable() && element.canBeRegionSelected(everywhere)) {
                addSelected(model);
            }
        }));
    }

    @Override
    public boolean isSelfOrChildHover() {
        return !isMenuOpen && super.isSelfOrChildHover();
    }

    // region view preferences

    public void setSnapToGrid(boolean value) {
        if (snapToGrid == value) return;
        snapToGrid = value;
        savePreferences();
    }

    public void setGridSnapSize(float value) {
        if (gridSnapSize == value) return;
        gridSnapSize = value;
        savePreferences();
    }

    public void setSnapToElements(boolean value) {
        if (snapToElements == value) return;
        snapToElements = value;
        savePreferences();
    }

    public void setWireRouteStyle(WireRouteStyle value) {
        if (wireRouteStyle == value) return;
        wireRouteStyle = value;
        savePreferences();
    }

    /** Whether the panels are where somebody put them. */
    public boolean arePanelsArranged() {
        return !panels.isEmpty();
    }

    /** Puts the panels where the editor has them at first. */
    public void resetPanels() {
        panels = List.of();
        dockManager.setLayouts(panels);
        savePreferences();
    }

    public GraphViewPreferences.Entry currentPreferences() {
        return new GraphViewPreferences.Entry(snapToGrid, gridSnapSize, snapToElements, wireRouteStyle, panels);
    }

    /**
     * Adopts a remembered setup without writing it back — restoring what is already on disk is not
     * a change, and treating it as one would rewrite the file on every editor open.
     */
    public void applyPreferences(GraphViewPreferences.Entry entry) {
        applyingPreferences = true;
        dockManager.rememberOriginal();
        try {
            setSnapToGrid(entry.snapToGrid());
            setGridSnapSize(entry.gridSnapSize());
            setSnapToElements(entry.snapToElements());
            setWireRouteStyle(entry.wireStyle());
            if (!panels.equals(entry.panels())) {
                panels = entry.panels();
                dockManager.setLayouts(panels);
            }
        } finally {
            applyingPreferences = false;
        }
    }

    /**
     * No-op without a graph: there is nothing to file the setup under, and a view that never gets
     * one — a preview, a widget host — has no preferences worth keeping.
     */
    protected void savePreferences() {
        if (applyingPreferences || graph == null) return;
        GraphViewPreferences.put(graph.getClass(), currentPreferences());
    }

    // endregion

    /**
     * Rounds a single canvas-local point to the snap grid. Returns the input unchanged when snap is
     * disabled. Returns a new {@link Vector2f}; the input is not mutated.
     *
     * <p>For a <em>point</em> — where a new node lands, where a reroute point is inserted — the
     * corner is all there is, so this stays plain grid rounding. Moving an existing element goes
     * through {@link #resolveDragOffset} instead, which knows how big it is and can line its far
     * edge up as readily as its near one.</p>
     */
    public Vector2f snapPosition(Vector2f pos) {
        if (!snapToGrid || gridSnapSize <= 0) return new Vector2f(pos);
        return new Vector2f(
                Math.round(pos.x / gridSnapSize) * gridSnapSize,
                Math.round(pos.y / gridSnapSize) * gridSnapSize);
    }

    /**
     * Turns the raw offset a drag has travelled into the one it should actually be committed at,
     * and records the guides to draw for it.
     *
     * <p>One offset for the whole selection, not one per element: snapping each element on its own
     * pulls them towards different grid lines and quietly changes the distances between them, so
     * dragging a tidy row of nodes used to un-tidy it.</p>
     *
     * @param suppressed the user is holding the override modifier, so place it exactly where the
     *                   cursor is — the escape hatch every editor with snapping needs
     * @return a new offset; {@link #getSnapGuides()} is updated as a side effect
     */
    public Vector2f resolveDragOffset(Collection<Model> movables, Vector2f rawOffset, boolean suppressed) {
        var moving = suppressed ? null : unionContentRect(movables, rawOffset);
        if (moving == null) {
            snapGuides = List.of();
            return new Vector2f(rawOffset);
        }
        var result = SnapEngine.snap(moving, collectSnapTargets(movables), snapSettings());
        snapGuides = result.guides();
        return new Vector2f(rawOffset.x + result.offsetX(), rawOffset.y + result.offsetY());
    }

    public void clearSnapGuides() {
        snapGuides = List.of();
    }

    /** Snap distances are authored in screen pixels; the canvas zoom converts them to content units. */
    protected SnapSettings snapSettings() {
        var scale = Math.max(0.01f, graphView.getScale());
        return new SnapSettings(snapToGrid, gridSnapSize, snapToElements,
                elementSnapThreshold / scale, elementSnapRange / scale);
    }

    /** {@code null} when nothing being dragged has a rectangle yet. */
    protected @Nullable Vector4f unionContentRect(Collection<Model> movables, Vector2f offset) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        var found = false;
        for (var model : movables) {
            var rect = contentRectOf(model);
            if (rect == null) continue;
            found = true;
            minX = Math.min(minX, rect.x);
            minY = Math.min(minY, rect.y);
            maxX = Math.max(maxX, rect.x + rect.z);
            maxY = Math.max(maxY, rect.y + rect.w);
        }
        if (!found) return null;
        return new Vector4f(minX + offset.x, minY + offset.y, maxX - minX, maxY - minY);
    }

    /**
     * Everything a drag may line up with: the placed elements that are not themselves being moved.
     *
     * <p>Wires and reroute points are left out on purpose — a wire has no meaningful edge, and a
     * reroute dot is small enough that snapping to it would read as jitter rather than as
     * alignment.</p>
     */
    protected List<Vector4f> collectSnapTargets(Collection<Model> movables) {
        if (!snapToElements) return List.of();
        var moving = Collections.newSetFromMap(new IdentityHashMap<Model, Boolean>());
        moving.addAll(movables);
        var targets = new ArrayList<Vector4f>();
        for (var model : modelElements.keySet()) {
            if (moving.contains(model)) continue;
            if (!(model instanceof AbstractNodeModel || model instanceof PlacematModel
                    || model instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.wiget.StickyNoteModel)) {
                continue;
            }
            var rect = contentRectOf(model);
            if (rect != null) targets.add(rect);
        }
        return targets;
    }

    /**
     * An element's rectangle in canvas content coordinates: the model's position — which is stable
     * while something else is mid-drag — paired with the size its UI actually measured.
     */
    public @Nullable Vector4f contentRectOf(@Nullable Model model) {
        if (!(model instanceof IMovable movable)) return null;
        var element = modelElements.get(model);
        if (element == null) return null;
        var position = movable.getPosition();
        return new Vector4f(position.x, position.y,
                Math.max(0f, element.getSizeWidth()), Math.max(0f, element.getSizeHeight()));
    }

    protected void onDragSourceUpdate(UIEvent event) {
        if (event.dragHandler.draggingObject instanceof DragMove dragMove) {
            var offset = new Vector2f(event.x - event.dragStartX, event.y - event.dragStartY);
            if (offset.lengthSquared() < 1f) {
                clearSnapGuides();
                for (var model : dragMove.movables) {
                    var ele = modelElements.get(model);
                    if (ele != null && model instanceof IMovable movable) {
                        Style.importantPipeline(ele.getLayout(), l -> l.left(movable.getPosition().x).top(movable.getPosition().y));
                    }
                }
                return;
            }
            var localOffset = getContentViewContainer().getLocalMouseNormal(offset.x, offset.y);
            var snapped = resolveDragOffset(dragMove.movables, localOffset, event.isAltDown());
            for (var model : dragMove.movables) {
                var ele = modelElements.get(model);
                if (ele != null && model instanceof IMovable movable) {
                    var newPos = snapped.add(movable.getPosition(), new Vector2f());
                    Style.importantPipeline(ele.getLayout(), l -> l.left(newPos.x).top(newPos.y));
                }
            }
        }
    }

    protected void onDragEnd(UIEvent event) {
        if (event.dragHandler.draggingObject instanceof DragMove(var targetWasSelected, var target, var movables)) {
            var offset = new Vector2f(event.x - event.dragStartX, event.y - event.dragStartY);
            clearSnapGuides();
            if (offset.lengthSquared() < 1f) {
                // too less drag, back to click
                batchSelection(() -> {
                    if (!event.isCtrlDown()) {
                        clearAllSelected();
                        addSelected(target);
                    } else if (targetWasSelected && event.isCtrlDown() && selected.size() > 1) {
                        removeSelected(target);
                    }
                });
                return;
            }
            var localOffset = getContentViewContainer().getLocalMouseNormal(offset.x, offset.y);
            // Snapped here rather than inside the command: the drag preview the user has been
            // watching was drawn from this same offset, and re-deriving it per element inside the
            // command is what used to let the drop land somewhere the preview never showed.
            var snapped = resolveDragOffset(movables, localOffset, event.isAltDown());
            clearSnapGuides();
            dispatchCommand(new GraphCommands.MoveElementsCommand(new ArrayList<>(movables), snapped));
        }
    }

    /**
     * Shows the chord this button's action currently answers to, resolved when the tooltip is about to
     * be shown rather than written into the button once.
     *
     * <p>Inside an editor that is whatever the user's keymap says, which may not be the default any
     * more; outside one there is no keymap and the UI's built-in chord still applies, which is what
     * {@code fallback} is.
     */
    protected void bindShortcutTooltip(UIElement button, Identifier actionId, String fallback) {
        button.addEventListener(UIEvents.MOUSE_ENTER, event -> {
            var tooltip = Keymaps.shortcutTooltip(button, actionId, fallback);
            button.style(style -> style.tooltips(tooltip));
        }, true);
    }

    protected void onKeyDown(UIEvent event) {
        if (this.isFocused() || panelLayer.getChildren().stream().anyMatch(UIElement::isFocused)) {
            switch (event.keyCode) {
                case InputConstants.KEY_DELETE -> {
                    if (readOnly) event.hasHandler = false;
                    else deleteSelectedElements();
                }
                default -> {
                    if (event.shortcutKey == InputConstants.KEYCODE_F && !event.isCtrlDown() && !event.isShiftDown() && !event.isAltDown()) fitSelection();
                    else event.hasHandler = false;
                }
            }
        } else {
            event.hasHandler = false;
        }
    }

    protected void onValidateCommand(UIEvent event) {
        if (claimsCommand(event.command)) {
            event.stopPropagation();
        }
    }

    /** Executing a claimed command must stop it, or the enclosing {@link GraphEditorView} applies it again. */
    protected boolean claimsCommand(String command) {
        // Copy is the one that still means something read-only: it takes a snapshot out of the graph
        // rather than putting anything into it, which is exactly how you fork a built-in blueprint.
        if (readOnly) {
            return CommandEvents.COPY.equals(command) || CommandEvents.SELECT_ALL.equals(command);
        }
        return switch (command) {
            case CommandEvents.SELECT_ALL, CommandEvents.UNDO, CommandEvents.REDO, CommandEvents.COPY,
                 CommandEvents.CUT, CommandEvents.DUPLICATE, CommandEvents.PASTE, CommandEvents.SAVE -> true;
            default -> false;
        };
    }

    protected void onExecuteCommand(UIEvent event) {
        if (!claimsCommand(event.command)) return;
        event.stopPropagation();
        if (CommandEvents.SELECT_ALL.equals(event.command)) {
            selectAllElements();
            return;
        }
        if (readOnly) {
            if (CommandEvents.COPY.equals(event.command)) {
                copySelectedElements();
            }
            return;
        }
        if (CommandEvents.REDO.equals(event.command)) {
            historyStack.redo();
        } else if (CommandEvents.UNDO.equals(event.command)) {
            historyStack.undo();
        } else if (CommandEvents.COPY.equals(event.command)) {
            copySelectedElements();
        } else if (CommandEvents.CUT.equals(event.command)) {
            cutSelectedElements();
        } else if (CommandEvents.DUPLICATE.equals(event.command)) {
            duplicateSelectedElements();
        } else if (CommandEvents.PASTE.equals(event.command)) {
            pasteElements();
        } else if (CommandEvents.SAVE.equals(event.command)) {
            var editorView = getFirstAncestorOfType(GraphEditorView.class);
            if (editorView != null) editorView.notifySaved();
        }
    }

    protected void onGraphViewMouseDown(UIEvent event) {
        // re-implement it
        // drag with middle / right button
        if (graphView.getGraphViewStyle().allowPan()
                && (event.button == 1 || event.button == 2)
                && graphView.isSelfOrChildHover()
                && graphView.isMouseOverContent(event.x, event.y)) {
            graphView.startDrag(new com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView.DragOffset(graphView.getOffsetX(), graphView.getOffsetY()), null);
        } else if (event.button == 0) {
            if (event.bubbleListeners.size() == 1) {
                // clear selection if click on empty space
                clearAllSelected();
                // start drag selection — transient drag-rect feedback, pinned via IMPORTANT.
                var selectionRect = new UIElement();
                selectionRect.addClass("__node-graph-view_drag-selection__");
                // Pure visual overlay: it must not intercept hover/hit-test from the elements it
                // sweeps over, otherwise their hover highlights flicker as the rect grows.
                selectionRect.setAllowHitTest(false);
                Style.importantPipeline(selectionRect.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE)
                        .width(0)
                        .height(0));
                Style.importantPipeline(selectionRect.getStyle(), s -> s.background(new SDFRectTexture().setStroke(0.5f)
                        .setColor(ColorPattern.T_LIGHT_BLUE.color)
                        .setBorderColor(ColorPattern.LIGHT_BLUE.color)
                ));
                graphView.startDrag(new DragRegionSelection(selectionRect), null);
                graphView.addChild(selectionRect);
            }
        }
        event.stopLaterPropagation();
    }

    protected void onGraphViewMouseUp(UIEvent event) {
        var mui = getModularUI();
        if (event.button == 1 && mui != null) {
            // check if movement is smaller than 1 pixel
            if (new Vector2f(event.x, event.y).sub(mui.getLastMouseDownX(), mui.getLastMouseDownY()).lengthSquared() < 1f) {
                var menu = createMenu(event.x, event.y);
                if (menu.isEmpty()) return;
                isMenuOpen = true;
                var layoutOffset = mui.ui.rootElement.worldToLocalLayoutOffset(new Vector2f(event.x, event.y));
                var contextMenu = new Menu<>(menu.build(), TreeBuilder.Menu::uiProvider)
                        .setHoverTextureProvider(TreeBuilder.Menu::hoverTextureProvider)
                        .setOnNodeClicked(TreeBuilder.Menu::handle)
                        .setOnClose(() -> isMenuOpen = false);
                contextMenu.addClass("__node-graph-view_context-menu__");
                Style.importantPipeline(contextMenu.getLayout(), l -> l.left(layoutOffset.x).top(layoutOffset.y));
                mui.ui.rootElement.addChild(contextMenu);
            }
        }
    }

    protected void onGraphViewDragSourceUpdate(UIEvent event) {
        if (event.dragHandler.getDraggingObject() instanceof DragRegionSelection(var selectionRect)) {
            var minX = Math.min(event.dragStartX, event.x);
            var minY = Math.min(event.dragStartY, event.y);
            var localMouse = graphView.getLocalMouse(minX, minY);
            var width = Math.abs(event.dragStartX - event.x);
            var height = Math.abs(event.dragStartY - event.y);
            var localSize = graphView.getLocalMouseNormal(width, height);
            // Live drag-rect geometry — data-driven.
            float rectLeft = localMouse.x - graphView.getContentX();
            float rectTop = localMouse.y - graphView.getContentY();
            Style.importantPipeline(selectionRect.getLayout(), l -> l
                    .left(rectLeft)
                    .top(rectTop)
                    .width(localSize.x)
                    .height(localSize.y));
            var localGraphMouse = getContentViewContainer().getLocalMouse(minX, minY);
            var localGraphSize = getContentViewContainer().getLocalMouseNormal(width, height);
            dragRegionSelection = new Vector4f(localGraphMouse.x, localGraphMouse.y, localGraphSize.x, localGraphSize.y);
        }
    }

    protected void onGraphViewDragEnd(UIEvent event) {
        if (event.dragHandler.getDraggingObject() instanceof DragRegionSelection(var selectionRect)) {
            selectionRect.removeSelf();
            if (dragRegionSelection != null) {
                batchSelection(() -> {
                    // select all
                    for (var entry : modelElements.entrySet()) {
                        var model = entry.getKey();
                        var element = entry.getValue();
                        if (element.isSelectable() && element.canBeRegionSelected(dragRegionSelection)) {
                            addSelected(model);
                        }
                    }
                });
                this.dragRegionSelection = null;
            }
        }
    }

    protected void onGraphViewDragPerform(UIEvent event) {
        if (!(event.dragHandler.getDraggingObject() instanceof GraphResourceProviderContainer.DraggingGraph draggingGraph)
                || graph == null || !graph.graphModel.allowSubgraphCreation()
                || !graphView.isMouseOverContent(event.x, event.y)) {
            return;
        }

        // Reject self-import: the dragged resource is the same file this editor is currently
        // showing at its root. Anything looser (e.g. a parent file referenced from a child) would
        // require traversing the open editor topology, which is out of scope for v1.
        var editorView = getFirstAncestorOfType(GraphEditorView.class);
        if (editorView != null && editorView.getRootPath() != null
                && editorView.getRootPath().equals(draggingGraph.path())) {
            LDLib2.LOGGER.warn("Rejected subgraph import: cannot import a graph into itself ({}).",
                    draggingGraph.path());
            return;
        }

        // Cross-GraphResource imports are allowed only when the host graph opts in via
        // acceptsSubgraphGraph. GraphResource instances are singletons binding a node-class registry
        // and path scheme, so by default (acceptsSubgraphGraph == false) different resources stay
        // non-interchangeable; a graph that wants cross-type subgraphs overrides the method.
        var resolver = graph.graphModel.getReferenceResolver();
        var hostResource = resolver == null ? null : resolver.getSourceResource();
        if (hostResource != null && hostResource != draggingGraph.graphResource()) {
            var draggedGraph = draggingGraph.graphResource().createGraph();
            if (!graph.acceptsSubgraphGraph(draggedGraph)) {
                LDLib2.LOGGER.warn(
                        "Rejected subgraph import: host graph {} does not accept subgraph type {}.",
                        graph.getClass().getName(), draggedGraph.getClass().getName());
                return;
            }
        }

        // Validated — dispatch the actual import.
        var localPosition = snapPosition(
                getContentViewContainer().worldToLocalLayoutOffset(new Vector2f(event.x, event.y)));
        dispatchCommand(new ImportExternalSubgraphCommand(draggingGraph.path(), localPosition));
    }

    /**
     * Adds an "Add Subgraph" submenu listing every loaded {@link com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphResource} whose graph type is
     * accepted by this host graph via {@link com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph#acceptsSubgraphGraph}.
     * Selecting one creates an empty inline local subgraph of that foreign type plus a node bound to
     * it (via {@link CreateForeignLocalSubgraphCommand}). No-op when the host disallows subgraphs or
     * accepts no foreign types.
     */
    private void appendForeignSubgraphMenu(TreeBuilder.Menu menuBuilder, Vector2f localPosition) {
        if (graph == null || !graph.graphModel.allowSubgraphCreation()) return;
        var editor = getFirstAncestorOfType(com.lowdragmc.lowdraglib2.editor.ui.Editor.class);
        if (editor == null) return;

        // (display name, graph type), deduped by graph class.
        var seen = new java.util.HashSet<Class<?>>();
        var compatible = new java.util.ArrayList<com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphResource<?>>();
        for (var entry : editor.resourceView.getResources().entrySet()) {
            if (!(entry.getKey() instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphResource<?> resource)) continue;
            var sample = resource.createGraph();
            if (sample.getClass() == graph.getClass()) continue; // same-type handled elsewhere
            if (!graph.acceptsSubgraphGraph(sample)) continue;
            if (seen.add(sample.getClass())) compatible.add(resource);
        }
        if (compatible.isEmpty()) return;

        menuBuilder.branch("graph.commands.create_foreign_local_subgraph", branch -> {
            for (var resource : compatible) {
                Class<? extends com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph> type = resource.createGraph().getClass();
                var name = resource.getName();
                branch.leaf(resource.getDisplayName(), () ->
                        dispatchCommand(new CreateForeignLocalSubgraphCommand(type, name, localPosition)));
            }
        });
    }

    protected TreeBuilder.Menu createMenu(float mouseX, float mouseY) {
        var menuBuilder = TreeBuilder.Menu.start();
        // Read-only: every entry below this block either creates or edits something, and
        // dispatchCommand refuses all of it — offering them would be a list of things that silently
        // do nothing.
        //
        // Wire style is the exception, and stays: it is how the graph is *drawn*, not what it holds,
        // so it neither goes through dispatchCommand nor touches the model. Reading a blueprint you
        // are not allowed to change is exactly when you want to re-route its wires to follow them.
        if (readOnly) {
            appendWireStyleMenu(menuBuilder);
            return menuBuilder;
        }
        // Newly-created elements align to the snap grid the same way drag-moved ones do, so the
        // canvas stays grid-consistent regardless of how the user adds content.
        var localPosition = snapPosition(
                getContentViewContainer().worldToLocalLayoutOffset(new Vector2f(mouseX, mouseY)));

        // "Add Node" is always available
        menuBuilder.leaf("graph.commands.add_node", () -> {
            itemLibrary.show(mouseX, mouseY, node -> {
                if (node instanceof NodeModelLibraryItem nodeItem) {
                    dispatchCommand(new NodeCommands.CreateNodeCommand().onGraph(nodeItem, localPosition, null));
                }
            });
        });

        // "Add Subgraph (<type>)" for each cross-type graph this graph accepts — creates an inline
        // local subgraph of that foreign type so the new node IS a subgraph of another graph type.
        appendForeignSubgraphMenu(menuBuilder, localPosition);

        // "Create Sticky Note" is always available
        menuBuilder.leaf(ContextualMenuHelpers.CREATE_STICKY_NOTE_ITEM.getName(), () ->
                dispatchCommand(new GraphCommands.CreateStickyNoteCommand(localPosition))
        );

        // "Create Placemat" is always available
        menuBuilder.leaf(ContextualMenuHelpers.CREATE_PLACEMAT_ITEM.getName(), () ->
                createPlacematFromSelection(localPosition)
        );

        // Paste depends on the clipboard, not the selection — losing the selection must not lose it.
        var copied = getCopiedElements();
        if (copied != null && graph != null && graph.graphModel.canPaste(copied.toPasteData())) {
            menuBuilder.leaf(ContextualMenuHelpers.PASTE_ITEM.getName(), () -> pasteElementsAt(localPosition));
        }

        menuBuilder.crossLine();
        // Both are available with an empty selection: auto layout then arranges the whole graph,
        // and wire style was never about the selection to begin with.
        appendAutoLayoutMenu(menuBuilder);
        appendWireStyleMenu(menuBuilder);
        appendPanelMenu(menuBuilder);

        if (getSelected().isEmpty()) return menuBuilder;

        // Collect selected GraphElementModels
        var selectedModels = getSelected().stream()
                .filter(GraphElementModel.class::isInstance)
                .map(GraphElementModel.class::cast)
                .toList();
        if (selectedModels.isEmpty()) return menuBuilder;

        menuBuilder.crossLine();

        // Get common menu items (intersection) from all selected models, sorted by priority
        var commonItems = getCommonMenuItems(selectedModels);

        // Bind actions and build menu
        for (var item : commonItems) {
            var bound = bindMenuItemAction(item, selectedModels, localPosition);
            if (bound != null) {
                menuBuilder.leaf(bound.getName(), bound::execute);
            }
        }

        // Wire-specific items (only when all selected are wires)
        if (selectedModels.stream().allMatch(WireModel.class::isInstance)) {
            appendWireMenuItems(menuBuilder, selectedModels, localPosition);
        }

        // Context/Block items
        appendContextBlockMenuItems(menuBuilder, selectedModels, mouseX, mouseY);

        return menuBuilder;
    }

    /** Operates on the selection, or on the whole graph when nothing is selected. */
    private void appendAutoLayoutMenu(TreeBuilder.Menu menuBuilder) {
        if (graph == null) return;
        var selection = getSelected().stream()
                .filter(GraphElementModel.class::isInstance)
                .map(GraphElementModel.class::cast)
                .toList();
        menuBuilder.branch("graph.auto_layout", branch -> {
            for (var algorithm : GraphLayoutAlgorithm.values()) {
                branch.leaf(algorithm.getTranslationKey(), () ->
                        dispatchCommand(new LayoutCommands.AutoLayoutCommand(selection, algorithm)));
            }
        });
    }

    /**
     * No graph, no wires to route — and on a read-only view this branch is the whole menu, so
     * leaving it out is what keeps right-click on an empty canvas pure panning.
     */
    private void appendWireStyleMenu(TreeBuilder.Menu menuBuilder) {
        if (graph == null) return;
        menuBuilder.branch("graph.wire_style", branch -> {
            for (var style : WireRouteStyle.values()) {
                var icon = style == wireRouteStyle ? Icons.CHECK : IGuiTexture.EMPTY;
                branch.leaf(icon, style.getTranslationKey(), () -> setWireRouteStyle(style));
            }
        });
    }

    protected final void appendPanelMenu(TreeBuilder.Menu menuBuilder) {
        if (arePanelsArranged()) menuBuilder.leaf("graph.reset_panels", this::resetPanels);
    }

    /**
     * Appends "Add Block" (when a single ContextNodeModel is selected) and
     * "Delete Block" / "Move Up" / "Move Down" (when only sibling BlockNodeModels are selected).
     */
    private void appendContextBlockMenuItems(com.lowdragmc.lowdraglib2.gui.util.TreeBuilder.Menu menuBuilder,
                                             List<GraphElementModel> selectedModels,
                                             float mouseX, float mouseY) {
        // Add Block: shown when the selection is a single context node with at least one
        // compatible block type. Opens the ItemLibrary in block-only mode targeting this context.
        if (selectedModels.size() == 1
                && selectedModels.get(0) instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ContextNodeModel ctxModel) {
            var supported = ctxModel.getSupportBlockClasses();
            if (!supported.isEmpty()) {
                menuBuilder.leaf("graph.add_block", () ->
                        itemLibrary.showBlocksForContext(mouseX, mouseY, ctxModel, item -> {
                            if (item instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.BlockLibraryItem blockItem) {
                                dispatchCommand(new com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.BlockCommands.InsertBlockCommand(
                                        ctxModel, blockItem.getBlockClass(), -1));
                            }
                        }));
            }
        }

        // Block-only single-selection: offer Move Up / Move Down. (Standard "Delete" already
        // routes through removeBlock via GraphModel.removeElements, and the standard menu items
        // — Copy/Cut/Duplicate/Delete — are emitted by the common-items path above.)
        if (selectedModels.size() == 1
                && selectedModels.get(0) instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.BlockNodeModel block) {
            var parent = block.getContextNodeModel();
            if (parent != null) {
                int idx = parent.indexOf(block);
                if (idx > 0) {
                    menuBuilder.leaf("graph.move_block_up", () -> dispatchCommand(
                            new com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.BlockCommands.MoveBlockCommand(parent, idx, idx - 1)));
                }
                if (idx >= 0 && idx < parent.getBlockCount() - 1) {
                    menuBuilder.leaf("graph.move_block_down", () -> dispatchCommand(
                            new com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.BlockCommands.MoveBlockCommand(parent, idx, idx + 1)));
                }
            }
        }
    }

    /** Gets the intersection of menu items from all selected models, sorted by priority. */
    private List<ContextualMenuItem> getCommonMenuItems(List<GraphElementModel> models) {
        var first = new LinkedHashSet<>(models.get(0).getContextualMenuItems());
        for (int i = 1; i < models.size(); i++) {
            var names = models.get(i).getContextualMenuItems().stream()
                    .map(ContextualMenuItem::getName).collect(Collectors.toSet());
            first.removeIf(item -> !names.contains(item.getName()));
        }
        return first.stream().sorted(Comparator.comparingInt(ContextualMenuItem::getPriority)).toList();
    }

    /** Binds a runtime action to a menu item. Returns null if the item is not available. */
    private @Nullable ContextualMenuItem bindMenuItemAction(ContextualMenuItem item,
            List<GraphElementModel> selectedModels, Vector2f localPosition) {
        // Case strings match the translation keys stored in ContextualMenuHelpers — keep them in
        // sync if you rename either side.
        return switch (item.getName()) {
            case "graph.delete" -> {
                if (selectedModels.stream().allMatch(GraphElementModel::isDeletable))
                    yield item.withAction(this::deleteSelectedElements);
                yield null;
            }
            case "graph.frame_selection" -> item.withAction(this::fitSelection);
            case "graph.cut" -> {
                if (selectedModels.stream().allMatch(m -> m.isDeletable() && m.isCopiable()))
                    yield item.withAction(this::cutSelectedElements);
                yield null;
            }
            case "graph.copy" -> {
                if (selectedModels.stream().allMatch(GraphElementModel::isCopiable))
                    yield item.withAction(this::copySelectedElements);
                yield null;
            }
            case "graph.paste" -> null; // already offered by createMenu regardless of selection
            case "graph.paste_as_new" -> null; // TODO
            case "graph.rename" -> {
                if (selectedModels.size() == 1) {
                    var only = selectedModels.get(0);
                    if (only.isRenamable() && only instanceof IHasName) {
                        yield item.withAction(() -> startInlineRenameFor(only));
                    }
                }
                yield null;
            }
            case "graph.duplicate" -> {
                if (selectedModels.stream().allMatch(GraphElementModel::isCopiable))
                    yield item.withAction(this::duplicateSelectedElements);
                yield null;
            }
            case "graph.color_picker" -> {
                if (selectedModels.size() == 1) {
                    var only = selectedModels.get(0);
                    if (only.isColorable() && only instanceof IHasElementColor colored) {
                        yield item.withAction(() -> openColorPopup(localPosition, only, colored));
                    }
                }
                yield null;
            }
            case "graph.create_placemat" -> item.withAction(() -> createPlacematFromSelection(localPosition));
            case "graph.create_subgraph_from_selection" -> {
                // Wires are tolerated (filtered inside the model); nodes need to be copiable;
                // placemats / sticky notes pass through. Final validation (e.g. placemat with
                // non-selected contained node) happens inside extractSelectionToLocalSubgraph.
                if (graph != null && graph.graphModel.allowSubgraphCreation()
                        && !selectedModels.isEmpty()
                        && selectedModels.stream().allMatch(m ->
                                m instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.wire.WireModel
                                        || (m instanceof AbstractNodeModel an && an.isCopiable())
                                        || m instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.wiget.PlacematModel
                                        || m instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.wiget.StickyNoteModel)) {
                    var selection = new ArrayList<>(selectedModels);
                    yield item.withAction(() -> dispatchCommand(new CreateSubgraphFromSelectionCommand(selection)));
                }
                yield null;
            }
            case "graph.align_and_distribute" -> null; // TODO
            // Node-specific items
            case "graph.delete_and_reconnect" -> null; // TODO
            case "graph.edit_subtitle" -> null; // TODO
            case "graph.bypass_node" -> null; // TODO
            case "graph.disable_node" -> null; // TODO
            case "graph.disconnect_all_wires" -> item.withAction(() -> {
                var wiresToDelete = selectedModels.stream()
                        .filter(AbstractNodeModel.class::isInstance)
                        .map(AbstractNodeModel.class::cast)
                        .flatMap(node -> node.getConnectedWires().stream())
                        .distinct()
                        .map(GraphElementModel.class::cast)
                        .toList();
                if (!wiresToDelete.isEmpty()) {
                    dispatchCommand(new GraphCommands.DeleteElementsCommand(wiresToDelete));
                }
            });
            case "graph.toggle_collapse" -> {
                var nodes = selectedModels.stream()
                        .filter(AbstractNodeModel.class::isInstance)
                        .map(AbstractNodeModel.class::cast)
                        .filter(GraphElementModel::isCollapsible)
                        .toList();
                if (nodes.isEmpty()) yield null;
                // Target state mirrors the first node — collapse the whole batch when the first
                // is expanded, expand when the first is already collapsed.
                var target = !nodes.get(0).isCollapsed();
                yield item.withAction(() -> nodes.forEach(n -> n.setCollapsed(target)));
            }
            default -> {
                // If the item already has an action, use it directly
                if (item.getAction() != null) yield item;
                yield null;
            }
        };
    }

    /** Appends wire-specific menu items (e.g., Convert to Portals). */
    private void appendWireMenuItems(TreeBuilder.Menu menuBuilder, List<GraphElementModel> models, Vector2f localPosition) {
        // Reroute point — the menu equivalent of double-clicking the wire. Single wire only: the
        // insertion point is a position on one specific polyline.
        if (models.size() == 1 && models.get(0) instanceof WireModel wire && !(wire instanceof IGhostWireModel)) {
            menuBuilder.leaf("graph.commands.insert_reroute_point", () -> {
                var index = getModelElement(wire) instanceof WireElement wireElement
                        ? wireElement.reroutePointInsertIndex(localPosition)
                        : wire.getReroutePoints().size();
                dispatchCommand(new WireCommands.InsertReroutePointCommand(wire, localPosition, index));
            });
        }

        menuBuilder.leaf("graph.commands.covert_wires_to_portals", () -> {
            var wires = new ArrayList<WireModel>();
            for (var model : models) {
                if (!(model instanceof WireModel wireModel)) return;
                var hasNullOrMissingPort = wireModel.getToPort() == null || wireModel.getFromPort() == null ||
                        wireModel.getToPort().getPortType() == PortType.MISSING_PORT ||
                        wireModel.getFromPort().getPortType() == PortType.MISSING_PORT;
                if (hasNullOrMissingPort) continue;
                wires.add(wireModel);
            }
            var wireData = WireElement.getPortalsWireData(wires, this);
            dispatchCommand(new WireCommands.ConvertWiresToPortalsCommand(wireData));
        });
    }

    @Override
    public void screenTick() {
        // update the graph elements before they tick: a port an option just removed must not tick against its
        // dropped constant
        updateGraphModelChanges();
        super.screenTick();
        placeGraphLogFooter();
        reopenPopup();
        if (dockManager.takeChanged()) {
            panels = dockManager.getLayouts();
            savePreferences();
        }
        if (requireFitGraph) {
            var size = getTaffyLayout().size();
            // make sure it's a valid graph view size
            if (size.width == 0 || size.height == 0) return;
            requireFitGraph = false;
            fitGraphChildren();
        }
    }

    protected void updateGraphModelChanges() {
        if (graph == null) return;
        var graphModel = graph.graphModel;
        var changes = graphModel.flushChanges();
        changeset.addNewModels(changes.getNewModels());
        changeset.addChangedModels(changes.getChangedModels());
        changeset.addDeletedModels(changes.getDeletedModels());
        var somethingChanged = changeset.hasChanges();
        if (somethingChanged) {
            var newPlacemats = new ArrayList<GraphElement<?>>();
            var changedModels = new HashMap<UUID, ChangeHintList>();

            // remove deleted elements
            deleteElementsFromChangeSet(changeset);

            // add new elements
            addElementsFromChangeSet(changeset, newPlacemats);

            //Update new and deleted node containers
            var allModels = new ArrayList<>(changeset.getNewModels());
            allModels.addAll(changeset.getDeletedModels());
            for (var uid : allModels) {
                if (graphModel.getModel(uid) instanceof GraphElementModel model && model.getContainer() instanceof GraphElementModel container) {
                    // Whatever change hint was there is superseded by Unspecified.
                    changedModels.put(container.getUid(), ChangeHintList.UNSPECIFIED);
                }
            }

            // notify changes
            for (var entry : changeset.getChangedModelsAndHints().entrySet()) {
                addChangedModel(changedModels, entry.getKey(), entry.getValue());
            }

            updateChangedModels(changedModels, newPlacemats);
            refreshGraphLogger();
        }

        changeset.clear();
    }

    protected void updateChangedModels(Map<UUID, ChangeHintList> changedModels,
//                                       SimpleChangeset selectionChangeset,
//                                       HashSet<UUID> selectionAlreadyUpdatedModels,
//                                       boolean shouldUpdatePlacematContainer,
                                       List<GraphElement<?>> placemats) {
        // update blackboard
        blackboard.updateModelChanges(changedModels);

        for (var entry : changedModels.entrySet()) {
            var uid = entry.getKey();
            var hints = entry.getValue();
            var element = getModelElement(uid);
//            bool inSelection = selectionChangeset?.ChangedModels.Contains(guid) ?? false;
//            if (inSelection)
//            {
//                selectionAlreadyUpdatedModels.Add(guid);
//            }
            ModelUpdateVisitor viewUpdater;
            if (hints == ChangeHintList.UNSPECIFIED) {
                viewUpdater = ModelUpdateVisitor.UNSPECIFIED;
            } else {
                viewUpdater = new ModelUpdateVisitor(hints);
            }

            if (element != null) {
                dispatchUpdate(element, viewUpdater);
//                if (inSelection) {
//                    UpdateSelectionVisitor.Visitor.Update(ui);
//                }
//                if (ui.parent == PlacematContainer)
//                    shouldUpdatePlacematContainer = true;
            }

            // ToList is needed to bake the dependencies.
            for (var ui : List.copyOf(getModelDependencies(uid))) {
                if (ui instanceof GraphElement<?> e) {
                    var h = changedModels.get(e.getModel().getUid());
                    if (h != null && h.isSupersetOf(hints)) continue;
                }
                dispatchUpdate(ui, viewUpdater);
            }
        }

//        if (shouldUpdatePlacematContainer)
//            PlacematContainer?.UpdateElementsOrder();

        for (var placemat : placemats) {
            dispatchUpdate(placemat, ModelUpdateVisitor.UNSPECIFIED);
        }
    }

    private void addChangedModel(HashMap<UUID, ChangeHintList> changedModels, UUID uid, ChangeHintList changeHints) {
        changedModels.merge(
                uid,
                changeHints,
                ChangeHintList::addRange
        );
    }

    protected void deleteElementsFromChangeSet(GraphChangeset modelChangeSet) {
        for (var uid : modelChangeSet.getDeletedModels()) {
            var element = modelElementsByID.get(uid);
            if (element != null) {
                removeElement(element);
            }

            // notify all tracking element to update
            for (var dependencyElement : List.copyOf(getModelDependencies(uid))) {
                dispatchUpdate(dependencyElement, ModelUpdateVisitor.UNSPECIFIED);
            }
        }
    }

    protected void addElementsFromChangeSet(GraphChangeset modelChangeSet, List<GraphElement<?>> newPlacemats) {
        var newModels = modelChangeSet.getNewModels().stream()
                .map(uid -> graph.graphModel.getModel(uid))
                .filter(Objects::nonNull).toList();

        for (var model : newModels) {
            if (!(model instanceof IGraphElementUIModel)) continue;
            if (model instanceof WireModel
                    || model instanceof PortModel
                    || model instanceof DeclarationModel
                    || model instanceof NodePreviewModel
                    || model instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.BlockNodeModel
            ) continue;

            if (model.getContainer() != graph.graphModel) continue;

            createAndAddModelElement(model);
        }

        for (var model : newModels) {
            if (model instanceof WireModel wireModel) {
                createWireUI(wireModel);
            }
        }

        for (var model : newModels) {
            if (model instanceof PlacematModel) {
                var element = getModelElement(model);
                if (element instanceof GraphElement<?> ge) {
                    newPlacemats.add(ge);
                }
            }
        }

        for (var model : newModels) {
            if (model instanceof NodePreviewModel previewModel) {
                // t.odo preview
//                addElement(previewModel);
            }
        }
    }

    /**
     * Triggers inline rename for {@code model} if its UI element supports it (NodeElement,
     * PlacematElement). Other element types currently have no inline edit affordance, so this
     * is a no-op for them — users can rename them via the inspector when single-selected.
     */
    public void startInlineRenameFor(com.lowdragmc.lowdraglib2.nodegraphtookit.model.GraphElementModel model) {
        var element = modelElements.get(model);
        if (element instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.gui.node.NodeElement nodeElement) {
            if (nodeElement.getNodeTittle() != null) {
                nodeElement.getNodeTittle().startInlineRename();
            }
        } else if (element instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.gui.wiget.PlacematElement placematElement) {
            placematElement.startInlineRename();
        }
    }

    /**
     * Opens a small floating {@link com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector} at
     * {@code localPosition}. Color changes dispatch via {@code SetElementColorCommand} so they
     * land on the undo stack. Loses focus → closes (mirrors the menu lifecycle).
     */
    protected void openColorPopup(Vector2f localPosition,
                                  com.lowdragmc.lowdraglib2.nodegraphtookit.model.GraphElementModel target,
                                  com.lowdragmc.lowdraglib2.nodegraphtookit.model.IHasElementColor colored) {
        var mui = getModularUI();
        if (mui == null) return;

        var colorSelector = new com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector();
        colorSelector.addClass("__node-graph-view_color-popup__");
        colorSelector.addClass("panel_bg");
        Style.defaultPipeline(colorSelector.getStyle(), s -> s.backgroundTexture(Sprites.RECT_SOLID));
        Style.defaultPipeline(colorSelector.getLayout(), l -> l.positionType(TaffyPosition.ABSOLUTE)
                .width(150)
                .paddingAll(4));
        Popup.of(colorSelector, colorSelector::removeSelf);
        colorSelector.setColor(colored.getElementColor(), false);
        colorSelector.setOnColorChangeListener(newColor ->
                dispatchCommand(new ElementRenameColorCommands.SetElementColorCommand(target, newColor)));

        var worldPos = getContentViewContainer().localToWorld(localPosition);
        var rootOffset = mui.ui.rootElement.worldToLocalLayoutOffset(worldPos);
        colorSelector.layout(l -> l.left(rootOffset.x).top(rootOffset.y));
        colorSelector.addEventListener(UIEvents.LAYOUT_CHANGED, e -> colorSelector.adaptPositionToScreen());
        mui.ui.rootElement.addChild(colorSelector);
        colorSelector.focus();
    }

    protected boolean createWireUI(@Nullable WireModel wire) {
        if (wire == null || graph == null)
            return false;

        if (wire.getToPort() != null && wire.getFromPort() != null) {
            createAndAddModelElement(wire);
            return true;
        }

        var missingPorts = wire.addMissingPorts();

        var inputResult = missingPorts.left().result();
        var outputResult = missingPorts.right().result();
        var inputNode = missingPorts.left().nodeModel();
        var outputNode = missingPorts.right().nodeModel();

        if (inputResult == PortMigrationResult.MISSING_PORT_ADDED && inputNode != null) {
            var inputNodeUi = getModelElement(inputNode);
            if (inputNodeUi != null) {
                dispatchUpdate(inputNodeUi, ModelUpdateVisitor.UNSPECIFIED);
            }
        }

        if (outputResult == PortMigrationResult.MISSING_PORT_ADDED && outputNode != null) {
            var outputNodeUi = getModelElement(outputNode);
            if (outputNodeUi != null) {
                dispatchUpdate(outputNodeUi, ModelUpdateVisitor.UNSPECIFIED);
            }
        }

        if (inputResult != PortMigrationResult.MISSING_PORT_FAILURE &&
                outputResult != PortMigrationResult.MISSING_PORT_FAILURE) {
            createAndAddModelElement(wire);
            return true;
        }

        return false;
    }

    private void createPlacematFromSelection(Vector2f localPosition) {
        var movables = getSelected().stream()
                .filter(IMovable.class::isInstance)
                .map(IMovable.class::cast)
                .toList();
        if (movables.isEmpty()) {
            dispatchCommand(new GraphCommands.CreatePlacematCommand("Placemat", localPosition, new Vector2f(200, 150)));
        } else {

            float padding = 20f;
            // The title bar is drawn inside the top of the placemat, so grow the top gap by its
            // height to keep the top-most nodes clear of the title.
            float titleBar = PlacematElement.TITLE_BAR_HEIGHT;
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (var movable : movables) {
                var pos = movable.getPosition();
                var el = getModelElement((GraphElementModel) movable);
                float w = el != null ? el.getSizeWidth() : 0;
                float h = el != null ? el.getSizeHeight() : 0;
                minX = Math.min(minX, pos.x);
                minY = Math.min(minY, pos.y);
                maxX = Math.max(maxX, pos.x + w);
                maxY = Math.max(maxY, pos.y + h);
            }
            var placematPos = new Vector2f(minX - padding, minY - padding - titleBar);
            var placematSize = new Vector2f(maxX - minX + padding * 2, maxY - minY + padding * 2 + titleBar);
            dispatchCommand(new GraphCommands.CreatePlacematCommand("Placemat", placematPos, placematSize));
        }
    }

    public void copySelectedElements() {
        if (graph == null) return;
        var selectedModels = getSelected().stream()
                .filter(GraphElementModel.class::isInstance)
                .map(GraphElementModel.class::cast)
                .filter(GraphElementModel::isCopiable)
                .toList();
        if (selectedModels.isEmpty()) return;
        var data = graph.graphModel.copyElements(selectedModels, Platform.getFrozenRegistry());
        ClipboardManager.INSTANCE.copyDirect(new CopiedElements(data.tag(), computeMovableAnchor(selectedModels)));
    }

    /** The graph elements on the shared clipboard, or {@code null} if it holds something else. */
    @Nullable
    public static CopiedElements getCopiedElements() {
        // checked first: paste() would run whatever supplier another editor left on the clipboard
        if (ClipboardManager.INSTANCE.getClipboardType() != CopiedElements.class) return null;
        return ClipboardManager.INSTANCE.paste() instanceof CopiedElements copied ? copied : null;
    }

    public void cutSelectedElements() {
        copySelectedElements();
        deleteSelectedElements();
    }

    /** Top-left corner of the given elements' bounding box, or {@code null} if none are positioned. */
    @Nullable
    private static Vector2f computeMovableAnchor(List<? extends GraphElementModel> models) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
        boolean found = false;
        for (var model : models) {
            if (model instanceof IMovable movable) {
                var pos = movable.getPosition();
                minX = Math.min(minX, pos.x);
                minY = Math.min(minY, pos.y);
                found = true;
            }
        }
        return found ? new Vector2f(minX, minY) : null;
    }

    /** Paste at the current cursor position (keyboard shortcut path). */
    public void pasteElements() {
        if (graph == null || getCopiedElements() == null) return;
        var mui = getModularUI();
        Vector2f target = null;
        if (mui != null) {
            target = snapPosition(getContentViewContainer()
                    .worldToLocalLayoutOffset(new Vector2f(mui.getLastMouseX(), mui.getLastMouseY())));
        }
        pasteElementsAt(target);
    }

    /**
     * Pastes the clipboard so the copied cluster's top-left lands at {@code targetLocalPosition}
     * (content-local coordinates). Falls back to a fixed offset when no target/anchor is available.
     */
    public void pasteElementsAt(@Nullable Vector2f targetLocalPosition) {
        var copied = getCopiedElements();
        if (graph == null || copied == null) return;
        var data = copied.toPasteData();
        if (!graph.graphModel.canPaste(data)) {
            Dialog.showNotification(Component.translatable("graph.paste.nothing").getString(), 3).show(this);
            return;
        }
        Vector2f offset = targetLocalPosition != null && copied.anchor() != null
                ? new Vector2f(targetLocalPosition).sub(copied.anchor())
                : new Vector2f(50, 50);
        // Same rule as dropping a graph file onto the canvas: a graph may not contain itself.
        var editorView = getFirstAncestorOfType(GraphEditorView.class);
        var selfPath = editorView == null ? null : editorView.getRootPath();
        dispatchCommand(new GraphCommands.PasteElementsCommand(data, offset,
                path -> selfPath == null || !selfPath.equals(path)));
    }

    /** Tells the user which copied nodes a paste left out because this graph cannot take them. */
    public void notifyPasteSkipped(List<Component> skipped) {
        var names = skipped.stream().map(Component::getString).distinct().collect(Collectors.joining(", "));
        Dialog.showNotification(Component.translatable("graph.paste.skipped", skipped.size(), names).getString(), 5)
                .show(this);
    }

    public void duplicateSelectedElements() {
        if (graph == null) return;
        var selectedModels = getSelected().stream()
                .filter(GraphElementModel.class::isInstance)
                .map(GraphElementModel.class::cast)
                .filter(GraphElementModel::isCopiable)
                .toList();
        if (selectedModels.isEmpty()) return;
        var data = graph.graphModel.copyElements(selectedModels, Platform.getFrozenRegistry());
        dispatchCommand(new GraphCommands.PasteElementsCommand(data, new Vector2f(50, 50)));
    }

    public void deleteSelectedElements() {
        deleteSelectedElements(Predicates.alwaysTrue());
    }

    /**
     * Deletes the selected elements in the graph that match the provided {@code filter}.
     * This method filters the selected elements based on their type, deletable status,
     * and the given condition before dispatching a delete command.
     *
     * @param filter a {@link Predicate} that defines the condition to determine which
     *               {@link GraphElementModel} elements should be deleted.
     */
    public void deleteSelectedElements(Predicate<GraphElementModel> filter) {
        dispatchCommand(new GraphCommands.DeleteElementsCommand(getSelected().stream()
                .filter(GraphElementModel.class::isInstance)
                .map(GraphElementModel.class::cast)
                .filter(GraphElementModel::isDeletable)
                .filter(filter)
                .toList()));
    }
}
