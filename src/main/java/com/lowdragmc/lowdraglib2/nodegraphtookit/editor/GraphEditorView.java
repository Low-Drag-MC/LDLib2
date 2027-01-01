package com.lowdragmc.lowdraglib2.nodegraphtookit.editor;

import com.google.common.util.concurrent.Runnables;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.editor.resource.IResourcePath;
import com.lowdragmc.lowdraglib2.editor.ui.View;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.utils.CostlyCheck;
import com.lowdragmc.lowdraglib2.gui.ui.utils.IHistoryStack;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphBreadcrumb;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.SubgraphNodeModel;
import lombok.Getter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class GraphEditorView extends View implements SubgraphRegistry.Listener {
    /**
     * Factory used to create every {@link GraphView} this editor owns — the root view and any
     * subgraph-dive views. Defaults to {@link GraphView#GraphView()}; supply a custom factory
     * (via the {@link #GraphEditorView(Supplier) constructor}) to plug in a {@code GraphView}
     * subclass.
     */
    @Getter
    private final Supplier<? extends GraphView> graphViewFactory;
    /** Root graph view — owns the editor's root graph and is always at the bottom of the navigation stack. */
    public final GraphView graphView;
    public final Button saveButton = new Button();
    private final GraphBreadcrumb breadcrumb = new GraphBreadcrumb();

    // runtime
    @Nullable @Getter
    private Graph graph;
    @Nullable @Getter
    private Consumer<CompoundTag> onSaved;
    // todo move to history stack
    private IHistoryStack.HistoryItem savedHistoryPoint;
    /**
     * Resource path that this editor view represents at the <em>root</em> level. Set by the
     * resource provider container when opening the view; used to recognize "another editor just
     * saved my path" broadcasts and reload accordingly.
     */
    @Nullable @Getter
    private IResourcePath rootPath;
    /**
     * Viewing rather than editing — see {@link GraphView#isReadOnly()}. Owned here as well as on the
     * views because it also governs what belongs to the editor rather than the canvas: the save
     * button, dirty tracking, and the save-before-close prompt. Dive views inherit it, so navigating
     * into a subgraph of a read-only graph cannot become a way to edit one.
     */
    @Getter
    private boolean readOnly = false;
    /** Subgraph navigation stack. Bottom entry is always the root level. */
    private final Deque<Level> levelStack = new ArrayDeque<>();
    private final CostlyCheck changeCheck = new CostlyCheck();
    /**
     * Set while we're driving our own save → broadcast. Lets us ignore our own
     * {@link #onExternalGraphSaved} callback so we don't pointlessly self-reload (and lose
     * UI state like selection and viewport).
     */
    private boolean isSavingSelf = false;

    /**
     * One entry in the navigation stack. The root entry has {@code externalPath == null} and
     * {@code graphRef == null} — the root graph is held on the enclosing editor's {@link #graph}.
     * An external dive entry holds its own {@link Graph} instance (loaded via the resolver) and
     * the path it was loaded from.
     */
    private static class Level {
        final GraphView view;
        final Component label;
        /** External path being edited at this level, or {@code null} for root / local-dive levels. */
        @Nullable final IResourcePath externalPath;
        /** Live Graph instance held by an external-dive level; {@code null} for root / local-dive. */
        @Nullable final Graph graphRef;
        /** Its graph as it was loaded or saved last, which tells whether it has been changed. */
        @Nullable CompoundTag savedTag;
        boolean dirty;
        /**
         * Custom save routing for this level, overriding the root resolver. Needed when the dive
         * target lives in a DIFFERENT resource library than the root graph (the root resolver's
         * save would write it into the wrong provider).
         */
        @Nullable BiConsumer<IResourcePath, CompoundTag> saveHandler;

        Level(GraphView view, Component label, @Nullable IResourcePath externalPath, @Nullable Graph graphRef) {
            this.view = view;
            this.label = label;
            this.externalPath = externalPath;
            this.graphRef = graphRef;
        }
    }

    public GraphEditorView() {
        this(GraphView::new);
    }

    /**
     * @param graphViewFactory factory used to create the root view and all subgraph-dive views,
     *                         allowing a custom {@link GraphView} subclass to be plugged in.
     */
    public GraphEditorView(Supplier<? extends GraphView> graphViewFactory) {
        super("editor.view.graph_editor");
        this.graphViewFactory = graphViewFactory;
        this.graphView = graphViewFactory.get();
        addClass("__graph-editor-view__");

        saveButton.setOnClick(e -> notifySaved());
        saveButton.setText("ldlib.gui.editor.menu.save");
        saveButton.setActive(false);

        // graphView fills remaining space
        graphView.layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        });

        setFocusable(true);
        addEventListener(UIEvents.VALIDATE_COMMAND, this::onValidateCommand);
        addEventListener(UIEvents.EXECUTE_COMMAND, this::onExecuteCommand);
        dynamicName = () -> Component.translatable(getName());
        breadcrumb.setOnJump(this::leaveToLevel);
        levelStack.push(new Level(graphView, Component.translatable("graph.breadcrumb.root"), null, null));
        attachOverlayToHeader(graphView);
        addChildren(graphView);
    }

    /** Called by the resource container to inform the view of the path it represents. */
    public void setRootPath(@Nullable IResourcePath path) {
        this.rootPath = path;
    }

    /**
     * Opens this editor as a viewer.
     *
     * <p>Call it before {@link #loadGraph}, for the reason {@link GraphView#setReadOnly} gives.</p>
     *
     * @see #readOnly
     */
    public GraphEditorView setReadOnly(boolean readOnly) {
        if (this.readOnly == readOnly) return this;
        this.readOnly = readOnly;
        for (var level : levelStack) {
            level.view.setReadOnly(readOnly);
        }
        // Hidden rather than disabled: an inactive Save reads as "nothing to save yet", which is a
        // different statement from "this resource is not yours to save".
        saveButton.setDisplay(!readOnly);
        if (readOnly) {
            levelStack.forEach(level -> level.dirty = false);
            refreshSaveButton();
        }
        return this;
    }

    /**
     * Reattaches the saveButton + breadcrumb to a given GraphView's header. The UI framework
     * auto-removes them from any previous parent when re-parented.
     */
    private void attachOverlayToHeader(GraphView view) {
        view.header.select(".__node-graph-view_header-left__").findFirst().ifPresent(e -> e.addChildAt(saveButton, 0));
        view.header.select(".__node-graph-view_header-center__").findFirst().ifPresent(e -> e.addChild(breadcrumb));
    }

    /** Current (topmost) view in the subgraph navigation stack — always non-null after construction. */
    public GraphView getCurrentView() {
        return levelStack.peek().view;
    }

    private Level getCurrentLevel() {
        return levelStack.peek();
    }

    /** The level that is saved when the current one is: a subgraph within a graph is saved along with that. */
    private Level getSavedLevel() {
        for (var level : levelStack) {
            if (level.graphRef != null) return level;
        }
        return levelStack.getLast();
    }

    private boolean isRoot(Level level) {
        return level == levelStack.getLast();
    }

    /**
     * Pushes a new GraphView showing the inner graph of {@code subNode}. The previous level stays
     * in memory (history + viewport preserved) but is detached from the DOM.
     */
    public void enterSubgraph(SubgraphNodeModel subNode) {
        if (subNode == null) return;
        // a graph that is open already, further out, is gone back to: two of it would overwrite each other
        if (subNode.getKind() == SubgraphNodeModel.Kind.EXTERNAL && subNode.getExternalPath() != null) {
            for (var open : levelStack) {
                if (!subNode.getExternalPath().equals(isRoot(open) ? rootPath : open.externalPath)) continue;
                leaveToLevel(depthOf(open));
                return;
            }
        }
        var innerModel = subNode.getSubgraphModel();
        if (!(innerModel instanceof CustomGraphModelImpl custom)) {
            LDLib2.LOGGER.warn("Cannot enter subgraph — inner graph is not resolvable.");
            return;
        }
        var innerGraph = custom.getGraph();
        if (innerGraph == null) return;
        findChanges();

        // Detach old top
        removeChild(getCurrentView());

        // Build new view (via the same factory as the root, so subgraph dives use the custom type too)
        var newView = graphViewFactory.get();
        newView.layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        });
        var nodeTitle = subNode.getTitle();
        var label = nodeTitle == null ? Component.translatable("graph.breadcrumb.subgraph") : nodeTitle;
        // EXTERNAL dive: track path + graph instance so save can write back through resolver
        var externalPath = subNode.getKind() == SubgraphNodeModel.Kind.EXTERNAL
                ? subNode.getExternalPath() : null;
        var graphRef = externalPath != null ? innerGraph : null;

        var level = new Level(newView, label, externalPath, graphRef);
        levelStack.push(level);
        attachOverlayToHeader(newView);
        addChildren(newView);
        newView.setReadOnly(readOnly);
        newView.loadGraph(innerGraph);
        if (externalPath != null) {
            level.savedTag = serialize(level);
        }
        refreshBreadcrumb();
        refreshSaveButton();
    }

    /**
     * Pushes a navigation level editing an EXTERNAL graph that is not backed by a
     * {@link SubgraphNodeModel} — e.g. a node referencing a graph from another resource library
     * (a post-processing pass referencing a fullscreen shader graph). Saving that level routes
     * through {@code saveHandler} (required — the root resolver would write into the wrong
     * library); {@code viewFactory} lets the dive use the target graph type's own view.
     */
    public void enterExternalGraph(Graph innerGraph, Component label, IResourcePath externalPath,
                                   @Nullable Supplier<? extends GraphView> viewFactory,
                                   BiConsumer<IResourcePath, CompoundTag> saveHandler) {
        if (innerGraph == null || externalPath == null) return;
        findChanges();

        removeChild(getCurrentView());

        var newView = (viewFactory != null ? viewFactory : graphViewFactory).get();
        newView.layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        });

        var level = new Level(newView, label, externalPath, innerGraph);
        level.saveHandler = saveHandler;
        levelStack.push(level);
        attachOverlayToHeader(newView);
        addChildren(newView);
        newView.setReadOnly(readOnly);
        newView.loadGraph(innerGraph);
        level.savedTag = serialize(level);
        refreshBreadcrumb();
        refreshSaveButton();
    }

    /** Has the user decide about changes to the graphs that {@link #popToLevel} would leave. */
    public void leaveToLevel(int level) {
        var left = changedLevels().stream().filter(changed -> !isRoot(changed) && depthOf(changed) > level).toList();
        if (left.isEmpty() || getModularUI() == null) {
            popToLevel(level);
            return;
        }
        Dialog.showCancelableCheck("Dialog.notify", "view.save_before_leave.info", save -> {
            left.forEach(save ? this::save : this::revert);
            popToLevel(level);
        }, Runnables.doNothing()).show(getModularUI());
    }

    private int depthOf(Level level) {
        return levelStack.size() - 1 - new ArrayList<>(levelStack).indexOf(level);
    }

    /** Those with a graph of their own that is not as it was saved, the innermost first. */
    private List<Level> changedLevels() {
        if (readOnly) return List.of();
        return levelStack.stream().filter(level -> level.graphRef != null || isRoot(level) && graph != null)
                .filter(level -> level.dirty || !serialize(level).equals(level.savedTag)).toList();
    }

    /** {@link #screenTick} only looks at the level that is open, and not at every tick. */
    private void findChanges() {
        changedLevels().forEach(level -> level.dirty = true);
    }

    private void revert(Level level) {
        if (level.graphRef != null && level.savedTag != null) {
            level.graphRef.graphModel.deserialize(TagValueInput.create(ProblemReporter.Collector.DISCARDING, Platform.getFrozenRegistry(), level.savedTag));
        }
        level.dirty = false;
    }

    /**
     * Pops the navigation stack down to {@code level} (0 = root). No-op if already at that level.
     * Popped levels are discarded (their HistoryStack with them), saved or not: see {@link #leaveToLevel}.
     */
    public void popToLevel(int level) {
        if (level < 0) level = 0;
        if (level >= levelStack.size()) return;
        var depth = levelStack.size() - 1; // index of top
        if (level == depth) return;
        removeChild(getCurrentView());
        while (levelStack.size() - 1 > level) {
            levelStack.pop();
        }
        var target = getCurrentLevel();
        attachOverlayToHeader(target.view);
        addChildren(target.view);
        refreshBreadcrumb();
        refreshSaveButton();
    }

    private void refreshBreadcrumb() {
        var labels = new ArrayList<Component>();
        // Stack iterates top→bottom; collect bottom→top
        var snapshot = new ArrayList<>(levelStack);
        for (int i = snapshot.size() - 1; i >= 0; i--) {
            labels.add(snapshot.get(i).label);
        }
        breadcrumb.setPath(labels);
    }

    public GraphEditorView loadGraph(Graph graph, Consumer<CompoundTag> onSaved) {
        clear();
        this.graph = graph;
        this.onSaved = onSaved;
        // reset stack to root so a fresh open never inherits prior subgraph navigation
        popToLevel(0);
        graphView.loadGraph(graph);
        // Subscribe to external-save broadcasts. Both the GraphModel form (port refresh) and the
        // Listener form (full reload when our root path matches) — the editor needs both.
        SubgraphRegistry.INSTANCE.register(graph.graphModel);
        SubgraphRegistry.INSTANCE.registerListener(this);
        refreshBreadcrumb();
        levelStack.getLast().savedTag = serializeGraph();
        refreshSaveButton();
        return this;
    }

    public CompoundTag serializeGraph() {
        return graph == null ? new CompoundTag() : serialize(graph);
    }

    private CompoundTag serialize(Level level) {
        return level.graphRef == null ? serializeGraph() : serialize(level.graphRef);
    }

    private static CompoundTag serialize(Graph graph) {
        var output = TagValueOutput.createWithContext(ProblemReporter.Collector.DISCARDING, Platform.getFrozenRegistry());
        graph.graphModel.serialize(output);
        return output.buildResult();
    }

    public GraphEditorView clear() {
        if (this.graph != null) {
            SubgraphRegistry.INSTANCE.unregister(this.graph.graphModel);
        }
        SubgraphRegistry.INSTANCE.unregisterListener(this);
        popToLevel(0);
        graphView.loadGraph(null);
        this.graph = null;
        this.onSaved = null;
        clearDirty();
        return this;
    }

    public void markAsDirty() {
        // Nothing on a read-only graph can change, so a "dirty" state here would only be a false
        // asterisk on the tab and a save prompt on close for edits that never happened.
        if (readOnly) return;
        getSavedLevel().dirty = true;
        refreshSaveButton();
    }

    public void clearDirty() {
        getSavedLevel().dirty = false;
        refreshSaveButton();
    }

    /**
     * Saves the graphs that have been changed, of all levels: the root graph via the {@link #onSaved} callback, that of
     * an external dive through the {@link IGraphReferenceResolver#save resolver}. A local dive is part of the graph
     * around it. If there is no change, the graph of the current level is saved as it is.
     */
    public void notifySaved() {
        if (readOnly) return;
        var changed = changedLevels();
        if (changed.isEmpty()) save(getSavedLevel());
        else changed.forEach(this::save);
    }

    private void save(Level level) {
        isSavingSelf = true;
        try {
            if (level.graphRef != null) {
                var tag = serialize(level);
                if (level.saveHandler != null) {
                    // cross-library dive (enterExternalGraph): route around the root resolver
                    level.saveHandler.accept(level.externalPath, level.view.toSave(tag.copy()));
                } else {
                    var resolver = graph != null ? graph.graphModel.getReferenceResolver() : null;
                    if (resolver == null) {
                        LDLib2.LOGGER.warn("Cannot save external subgraph at {}: no resolver bound.", level.externalPath);
                        return;
                    }
                    resolver.save(level.externalPath, level.view.toSave(tag.copy()));
                }
                level.savedTag = tag;
            } else {
                if (graph != null && onSaved != null) {
                    onSaved.accept(graphView.toSave(serializeGraph()));
                }
                level.savedTag = serializeGraph();
            }
            level.dirty = false;
            refreshSaveButton();
        } finally {
            isSavingSelf = false;
        }
    }

    private boolean hasChanges() {
        return levelStack.stream().anyMatch(level -> level.dirty);
    }

    private void refreshSaveButton() {
        saveButton.setActive(hasChanges());
    }

    private boolean canUndo() {
        // Need at least 2 entries: the initial state at the bottom + at least one change
        return getCurrentView().getHistoryStack().getUndoStack().size() > 1;
    }

    private boolean canRedo() {
        return !getCurrentView().getHistoryStack().getRedoStack().isEmpty();
    }

    protected void onValidateCommand(UIEvent event) {
        if (CommandEvents.REDO.equals(event.command) && canRedo()) {
            event.stopPropagation();
        }
        if (CommandEvents.UNDO.equals(event.command) && canUndo()) {
            event.stopPropagation();
        }
    }

    protected void onExecuteCommand(UIEvent event) {
        if (CommandEvents.REDO.equals(event.command) && canRedo()) {
            event.stopPropagation();
            getCurrentView().getHistoryStack().redo();
        }
        if (CommandEvents.UNDO.equals(event.command) && canUndo()) {
            event.stopPropagation();
            getCurrentView().getHistoryStack().undo();
        }
    }

    @Override
    protected void onAdded() {
        super.onAdded();
        if (this.graph != null) {
            graphView.loadGraph(this.graph);
            // Re-subscribe on (re-)attach. Detaching happens on more paths than clear() covers —
            // re-docking a tab goes removeSelf() → addView(), and closing the whole editor screen
            // detaches without ever calling clear(). Both registries are Set-backed, so a
            // duplicate register is a no-op.
            SubgraphRegistry.INSTANCE.register(graph.graphModel);
            SubgraphRegistry.INSTANCE.registerListener(this);
        }
    }

    /**
     * Symmetric with {@link #onAdded()}: a detached editor must not keep receiving external-save
     * broadcasts, and holding it in the registry pins its whole UI tree (node elements, previews,
     * the graph model itself) for the lifetime of the game.
     *
     * <p>Note this does NOT fire when switching tabs — {@code TabView} toggles content visibility
     * rather than detaching it.
     */
    @Override
    protected void onRemoved() {
        super.onRemoved();
        if (this.graph != null) {
            SubgraphRegistry.INSTANCE.unregister(graph.graphModel);
        }
        SubgraphRegistry.INSTANCE.unregisterListener(this);
    }

    @Override
    public void screenTick() {
        super.screenTick();
        var level = getSavedLevel();
        var mui = getModularUI();
        if (level.dirty || readOnly || graph == null || mui == null) return;
        if (changeCheck.run(mui, () -> !serialize(level).equals(level.savedTag))) markAsDirty();
    }

    @Override
    protected Component getViewName() {
        var viewName = super.getViewName();
        if (hasChanges()) {
            return viewName.copy().append(" *");
        }
        return viewName;
    }

    @Override
    protected void onClose() {
        var changed = changedLevels();
        if (changed.isEmpty()) {
            removeSelf();
            return;
        }
        Dialog.showCancelableCheck("Dialog.notify", "view.save_before_close.info", save -> {
            if (!isCanRemove()) return;
            if (save) notifySaved();
            else changed.forEach(this::revert);
            removeSelf();
        }, Runnables.doNothing()).show(getModularUI());
    }

    // ---------------- SubgraphRegistry.Listener ----------------

    /**
     * Another save event just landed for {@code path}. If our root represents the same path,
     * reload it (unless we have unsaved changes — never silently throw those away). Otherwise
     * port refresh is already handled via the GraphModel-mode registration.
     */
    @Override
    public void onExternalGraphSaved(IResourcePath path) {
        if (isSavingSelf) return; // ignore our own broadcast
        if (path == null || rootPath == null || graph == null) return;
        if (!path.equals(rootPath)) return;
        if (!changedLevels().isEmpty()) {
            LDLib2.LOGGER.warn(
                    "External save for {} arrived but this editor has unsaved changes — skipping reload.",
                    path);
            return;
        }
        var resolver = graph.graphModel.getReferenceResolver();
        if (resolver == null) return;
        var fresh = resolver.resolve(path);
        if (fresh == null) return;
        // Preserve the save callback across reload. loadGraph re-registers listener/root,
        // which is idempotent for the Listener set.
        var savedCb = this.onSaved;
        loadGraph(fresh, savedCb);
    }
}
