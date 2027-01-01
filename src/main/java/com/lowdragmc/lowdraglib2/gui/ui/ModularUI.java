package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.style.HierarchicalStyleMatcher;
import com.lowdragmc.lowdraglib2.utils.animation.AnimationEngine;
import com.lowdragmc.lowdraglib2.gui.sync.UISyncManager;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import com.lowdragmc.lowdraglib2.gui.ui.layout.LayoutProperties;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleEngine;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.math.Size;
import com.lowdragmc.lowdraglib2.utils.Scope;
import dev.vfyjxf.taffy.geometry.TaffySize;
import dev.vfyjxf.taffy.style.AvailableSpace;
import dev.vfyjxf.taffy.style.TaffyDimension;
import dev.vfyjxf.taffy.style.TaffyPosition;
import dev.vfyjxf.taffy.tree.NodeId;
import dev.vfyjxf.taffy.tree.TaffyTree;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

import org.jetbrains.annotations.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@ParametersAreNonnullByDefault
@KJSBindings
public class ModularUI {
    /**
     * The UI currently handling input or rendering, when that is not the one a caller can reach from
     * its own element tree.
     *
     * @see #active()
     */
    @Nullable
    private static ModularUI activeUI;

    public final UI ui;
    public final UISyncManager syncManager;
    @Nullable
    public final Player player;

    @Setter @Getter @Accessors(fluent = true, chain = true)
    private boolean shouldCloseOnEsc = true;
    @Setter @Getter @Accessors(fluent = true, chain = true)
    private boolean shouldCloseOnKeyInventory = true;
    /**
     * What the screen showing this UI draws behind it. Can be changed while the UI is open. Honoured by
     * {@link ModularUIScreen} and {@link ModularUIContainerScreen}, unless a subclass draws its own background; any
     * other host, such as another mod's screen or an OS window, ignores it.
     */
    @Setter @Getter @Accessors(fluent = true, chain = true)
    private ScreenBackground screenBackground = ScreenBackground.DEFAULT;

    // runtime
    @Getter
    private TaffyTree taffyTree;
    @Getter
    private final StyleEngine styleEngine = new StyleEngine(this);
    @Getter
    private final AnimationEngine animationEngine = new AnimationEngine();
    @Getter
    @Nullable
    private AbstractContainerMenu menu;
    @Getter
    private int screenWidth, screenHeight;
    @Getter
    private float layoutWidth = Float.NaN, layoutHeight = Float.NaN;
    @Getter
    private float leftPos, topPos, width, height;
    @Getter
    private final DragHandler dragHandler = new DragHandler(this);
    @Getter
    private long tickCounter = 0;
    /** How often a button, a key or the wheel has been used on this UI. */
    @Getter
    long inputCounter = 0;
    /**
     * Bumped every time a layout pass changes the tree's geometry, so a cache of anything derived from
     * element positions can tell it is out of date without being told.
     */
    @Getter
    private int layoutGeneration;
    @Getter
    Matrix3x2f lastDrawPose = new Matrix3x2f();
    @Nullable
    Object clientState;
    // Element registry for fast retrieval
    private final List<UIElement> elements = new ArrayList<>();
    private final Map<String, List<UIElement>> elementsById = new ConcurrentHashMap<>();
    private final Map<Class<?>, List<UIElement>> elementsByType = new ConcurrentHashMap<>();
    private final Map<NodeId, UIElement> elementByNode = new HashMap<>();
    private final Set<NodeId> nodesWithNewLayout = new HashSet<>();
    private final Set<NodeId> nodesWithNewGeometry = new HashSet<>();
    private static final AtomicLong LAYOUT_VERSIONS = new AtomicLong();
    // takes a fresh value, unique across UIs, whenever a node's stored layout may have been replaced
    long layoutVersion = LAYOUT_VERSIONS.incrementAndGet();
    private final List<LongConsumer> frameCallbacks = new ArrayList<>();

    // UI state
    @Getter @Setter
    boolean tickWhileRending;
    @Getter @Setter
    boolean focused;
    @Getter @Setter
    boolean drawTooltips = true;
    @Getter @Setter
    boolean drawDrag = true;
    /**
     * Whether this UI draws its tooltips while the cursor carries an item, which only happens on a container screen.
     * {@code false} by default, like in vanilla containers: nothing is drawn next to the carried item, neither a
     * tooltip nor the texture of a running drag. May be changed at any time and applies from the next frame on.
     * {@link #isDrawTooltips()} still has to be {@code true} for tooltips and {@link #isDrawDrag()} for the drag texture.
     */
    @Getter @Setter
    boolean drawTooltipsWhileCarrying = false;
    @Nullable
    @Getter
    UIElement lastHoveredElement;
    @Getter
    final List<UIElement> lastHoveredElements = new ArrayList<>();
    @Getter
    UIElement lastMouseDownElement;
    @Getter
    UIElement lastMouseMoveElement;
    @Getter
    UIElement lastMouseClickElement;
    @Getter
    UIElement lastMouseDragElement;
    @Getter
    int lastMouseDownButton = -1, lastMouseClickButton = -1;
    @Getter
    int lastPressedKeyCode = - 1, lastPressedShortcutKey = -1, lastPressedModifiers = -1;
    @Getter
    long lastMouseClickTime;
    @Getter
    float lastMouseX, lastMouseY, lastMouseDownX, lastMouseDownY;
    @Getter @Nullable
    UIElement focusedElement = null;
    /** From the root down to it, as it was when it got the focus. */
    private List<UIElement> focusedPath = List.of();
    /** From the one opened first to the one on top. */
    private final List<Popup> openPopups = new ArrayList<>();
    private long gesture;

    @Getter
    private ItemStack tooltipStack = ItemStack.EMPTY;
    @Getter @Setter
    private boolean allowDebugMode = true;
    @Getter @Setter
    private boolean debugMode = false;
    /** Live UIs drawn inside an element of another UI, see {@link #embedIn}. Global because the host element may move between UIs. */
    private static final Set<ModularUI> EMBEDDED_UIS = new LinkedHashSet<>();
    @Nullable
    private UIElement embeddingHost;
    private String embeddedName = "";
    /**
     * Whether this UI has been torn down and not re-initialised since.
     *
     * <p>The honest answer to "is this still being shown", and not one a caller can work out for
     * itself: a screen pushed under a screen layer is not {@code Gui#screen()} any more but is very
     * much still alive, so comparing against that reports every dialog as a teardown.
     */
    @Getter
    private boolean removed;

    public ModularUI(UI ui) {
        this(ui, null);
    }

    public ModularUI(UI ui, @Nullable Player player) {
        this.ui = ui;
        this.player = player;
        this.taffyTree = new TaffyTree();
        this.taffyTree.disableRounding();
        this.taffyTree.setLayoutChangeListener((nodeId, oldLayout, newLayout) -> {
            layoutVersion = LAYOUT_VERSIONS.incrementAndGet();
            nodesWithNewLayout.add(nodeId);
            if (Objects.equals(oldLayout, newLayout)) return;
            nodesWithNewGeometry.add(nodeId);
        });
        this.syncManager = new UISyncManager(this);
        this.styleEngine.addStylesheets(this.ui.getStylesheets());
        this.ui.rootElement.addClass("__root__");
    }

    public static ModularUI of(UI ui) {
        return new ModularUI(ui);
    }

    public static ModularUI of(UI ui, @Nullable Player player) {
        return new ModularUI(ui, player);
    }

    /**
     * Add an element to the registry for fast retrieval.
     * This method is automatically called when elements are added to the UI tree.
     * @param element the element to add to the registry
     */
    public void registerElement(@Nullable UIElement element) {
        if (element == null) return;
        elements.add(element);

        // Add Layout Node
        element.nodeId = taffyTree.newLeaf(element.getTaffyStyle().style);
        layoutVersion = LAYOUT_VERSIONS.incrementAndGet();
        elementByNode.put(element.nodeId, element);
        if (element.getParent() != null) {
            var parentID = element.getParent().nodeId;
            // parent may belong to another tree is invalid
            if (taffyTree.containsNode(parentID)) {
                taffyTree.insertChildAtIndex(parentID, element.getSiblingIndex(), element.nodeId);
            }
        }

        // Register by ID if present and not empty
        String id = element.getId();
        if (!id.isEmpty()) {
            elementsById.computeIfAbsent(id, k -> new ArrayList<>()).add(element);
        }

        // Register by type
        Class<?> elementType = element.getClass();
        elementsByType.computeIfAbsent(elementType, k -> new ArrayList<>()).add(element);

        // Enqueue StyleEngine
        styleEngine.onElementRegister(element);
    }

    /**
     * Moves an already registered element's id lookup from {@code previousId} to its current id.
     * Called by {@link UIElement#setId} while the element is attached. If the id is still {@code previousId},
     * the element is only made sure to be found by it.
     */
    public void onElementIdChanged(UIElement element, @Nullable String previousId) {
        var id = element.getId();
        if (previousId != null && !previousId.isEmpty() && !previousId.equals(id)) {
            var previous = elementsById.get(previousId);
            if (previous != null) {
                previous.remove(element);
                if (previous.isEmpty()) {
                    elementsById.remove(previousId);
                }
            }
        }
        if (id != null && !id.isEmpty()) {
            var elements = elementsById.computeIfAbsent(id, k -> new ArrayList<>());
            if (!elements.contains(element)) elements.add(element);
        }
    }

    /**
     * Remove an element from the registry.
     * This method is automatically called when elements are removed from the UI tree.
     * @param element the element to remove from the registry
     */
    public void unregisterElement(@Nullable UIElement element) {
        if (element == null) return;

        // Remove StyleEngine
        styleEngine.onElementUnregister(element);

        // Remove by ID if present and not empty
        String id = element.getId();
        if (!id.isEmpty()) {
            List<UIElement> idList = elementsById.get(id);
            if (idList != null) {
                idList.remove(element);
                // Clean up empty lists to avoid memory leaks
                if (idList.isEmpty()) {
                    elementsById.remove(id);
                }
            }
        }

        // Remove by type
        Class<?> elementType = element.getClass();
        List<UIElement> typeList = elementsByType.get(elementType);
        if (typeList != null) {
            typeList.remove(element);
            // Clean up empty lists to avoid memory leaks
            if (typeList.isEmpty()) {
                elementsByType.remove(elementType);
            }
        }

        // Remove Layout Node
        elementByNode.remove(element.nodeId);
        if (element.nodeId != null) {
            if (element.getParent() != null) {
                var parentID = element.getParent().nodeId;
                // parent may already belong to other tree.
                if (parentID != null && taffyTree.containsNode(parentID)) {
                    taffyTree.removeChild(parentID, element.nodeId);
                }
            }
            taffyTree.remove(element.nodeId);
            element.nodeId = null;
            layoutVersion = LAYOUT_VERSIONS.incrementAndGet();
        }

        elements.remove(element);
    }

    public List<UIElement> getAllElements() {
        return Collections.unmodifiableList(elements);
    }

    /**
     * Selects a stream of {@link UIElement} instances that match a given CSS-like selector.
     * The selector is parsed and used to filter the {@link UIElement} objects within the current UI structure.
     *
     * @param selector the CSS-like selector used to match elements
     * @return a stream of {@link UIElement} instances that match the provided selector
     */
    public Stream<UIElement> select(String selector) {
        var match = HierarchicalStyleMatcher.parse(selector);
        return getAllElements().stream().filter(match::matches);
    }

    public <T> Stream<T> select(String selector, Class<T> type) {
        return select(selector).filter(type::isInstance).map(type::cast);
    }

    /**
     * Find the first element by its ID.
     * @param id the ID of the element to find
     * @return the first element with the given ID, or null if not found
     */
    @Nullable
    public UIElement getElementById(@Nullable String id) {
        if (id == null || id.isEmpty()) return null;
        List<UIElement> elements = elementsById.get(id);
        return elements != null && !elements.isEmpty() ? elements.getFirst() : null;
    }

    /**
     * Find all elements by their ID.
     * @param id the ID of the elements to find
     * @return a list of all elements with the given ID (never null, but may be empty)
     */
    public List<UIElement> getElementsById(@Nullable String id) {
        if (id == null || id.isEmpty()) return new ArrayList<>();
        List<UIElement> elements = elementsById.get(id);
        return elements != null ? new ArrayList<>(elements) : new ArrayList<>();
    }

    /**
     * Find the first element by its ID using regex pattern.
     * @param pattern the regex pattern to match element IDs
     * @return the first element with an ID matching the pattern, or null if not found
     */
    @Nullable
    public UIElement getElementByIdRegex(@Nullable String pattern) {
        return getElementByIdPattern(pattern != null ? Pattern.compile(pattern) : null);
    }

    /**
     * Find all elements by their ID using regex pattern.
     * @param pattern the regex pattern to match element IDs
     * @return a list of all elements with IDs matching the pattern (never null, but may be empty)
     */
    public List<UIElement> getElementsByIdRegex(@Nullable String pattern) {
        return getElementsByIdPattern(pattern != null ? Pattern.compile(pattern) : null);
    }

    /**
     * Find the first element by its ID using regex pattern with compiled Pattern.
     * This is more efficient when using the same pattern multiple times.
     * @param pattern the compiled regex pattern to match element IDs
     * @return the first element with an ID matching the pattern, or null if not found
     */
    @Nullable
    public UIElement getElementByIdPattern(@Nullable Pattern pattern) {
        if (pattern == null) return null;
        return elementsById.entrySet().stream()
                .filter(entry -> pattern.matcher(entry.getKey()).matches())
                .flatMap(entry -> entry.getValue().stream())
                .findFirst()
                .orElse(null);
    }

    /**
     * Find all elements by their ID using regex pattern with compiled Pattern.
     * This is more efficient when using the same pattern multiple times.
     * @param pattern the compiled regex pattern to match element IDs
     * @return a list of all elements with IDs matching the pattern (never null, but may be empty)
     */
    public List<UIElement> getElementsByIdPattern(@Nullable Pattern pattern) {
        if (pattern == null) return new ArrayList<>();
        return elementsById.entrySet().stream()
                .filter(entry -> pattern.matcher(entry.getKey()).matches())
                .flatMap(entry -> entry.getValue().stream())
                .collect(Collectors.toList());
    }

    /**
     * Find elements by ID using partial matching (contains).
     * @param substring the substring to search for in element IDs
     * @return a list of all elements with IDs containing the substring (never null, but may be empty)
     */
    public List<UIElement> getElementsByIdContains(@Nullable String substring) {
        if (substring == null || substring.isEmpty()) return new ArrayList<>();
        return elementsById.entrySet().stream()
                .filter(entry -> entry.getKey().contains(substring))
                .flatMap(entry -> entry.getValue().stream())
                .collect(Collectors.toList());
    }

    /**
     * Find elements by ID using prefix matching (starts with).
     * @param prefix the prefix to search for in element IDs
     * @return a list of all elements with IDs starting with the prefix (never null, but may be empty)
     */
    public List<UIElement> getElementsByIdStartsWith(@Nullable String prefix) {
        if (prefix == null || prefix.isEmpty()) return new ArrayList<>();
        return elementsById.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(prefix))
                .flatMap(entry -> entry.getValue().stream())
                .collect(Collectors.toList());
    }

    /**
     * Find elements by ID using suffix matching (ends with).
     * @param suffix the suffix to search for in element IDs
     * @return a list of all elements with IDs ending with the suffix (never null, but may be empty)
     */
    public List<UIElement> getElementsByIdEndsWith(@Nullable String suffix) {
        if (suffix == null || suffix.isEmpty()) return new ArrayList<>();
        return elementsById.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith(suffix))
                .flatMap(entry -> entry.getValue().stream())
                .collect(Collectors.toList());
    }

    /**
     * Find all elements of a specific type.
     * @param type the type of elements to find
     * @return a list of all elements of the given type (never null, but may be empty)
     */
    public <T extends UIElement> List<T> getElementsByType(Class<T> type) {
        List<UIElement> elements = elementsByType.get(type);
        if (elements == null) {
            return new ArrayList<>();
        }
        // Safe cast since we store elements by their actual type
        @SuppressWarnings("unchecked")
        List<T> result = new ArrayList<>((List<T>) elements);
        return result;
    }

    /**
     * Get all registered elements by ID.
     * @return a copy of the ID-to-elements mapping
     */
    public Map<String, List<UIElement>> getAllElementsById() {
        Map<String, List<UIElement>> result = new HashMap<>();
        elementsById.forEach((id, elements) ->
                result.put(id, new ArrayList<>(elements)));
        return result;
    }

    /**
     * Get all registered elements by type.
     * @return a copy of the type-to-elements mapping
     */
    public Map<Class<?>, List<UIElement>> getAllElementsByType() {
        Map<Class<?>, List<UIElement>> result = new HashMap<>();
        elementsByType.forEach((type, elements) ->
                result.put(type, new ArrayList<>(elements)));
        return result;
    }

    /**
     * Check if an element with the given ID exists.
     * @param id the ID to check
     * @return true if at least one element with the given ID exists
     */
    public boolean hasElementWithId(@Nullable String id) {
        if (id == null || id.isEmpty()) return false;
        List<UIElement> elements = elementsById.get(id);
        return elements != null && !elements.isEmpty();
    }

    /**
     * Get the count of elements with the given ID.
     * @param id the ID to count
     * @return the number of elements with the given ID
     */
    public int getElementCountById(@Nullable String id) {
        if (id == null || id.isEmpty()) return 0;
        List<UIElement> elements = elementsById.get(id);
        return elements != null ? elements.size() : 0;
    }

    public void setMenu(@Nullable AbstractContainerMenu menu) {
        this.menu = menu;
        this.ui.rootElement.setFocusable(true);
        this.ui.rootElement._setModularUIInternal(this);
    }

    public void init(int screenWidth, int screenHeight) {
        // A UI can be torn down and stood back up - a preview pane, a recipe viewer - so this is
        // "removed and not since re-initialised", not "was ever removed".
        this.removed = false;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        if (ui.dynamicSize != null) {
            var size = ui.dynamicSize.apply(Size.of(screenWidth, screenHeight));
            ui.rootElement.layout(layout -> {
                layout.width(size.getWidth());
                layout.height(size.getHeight());
            });
        }
        var isRelative = !Optional.ofNullable(ui.rootElement.getStyleBag().computeCandidate(LayoutProperties.POSITION))
                .orElse(TaffyPosition.RELATIVE).isOutOfFlow();
        var width = Optional.ofNullable(ui.rootElement.getStyleBag().computeCandidate(LayoutProperties.WIDTH))
                .orElseGet(TaffyDimension::auto);
        var height = Optional.ofNullable(ui.rootElement.getStyleBag().computeCandidate(LayoutProperties.HEIGHT))
                .orElseGet(TaffyDimension::auto);
        this.width = switch (width.getType()) {
            case PERCENT -> width.getValue() * screenWidth;
            case LENGTH -> width.getValue();
            default -> 0;
        };
        this.height = switch (height.getType()) {
            case PERCENT -> height.getValue() * screenHeight;
            case LENGTH -> height.getValue();
            default -> 0;
        };

        if (width.isPercent()) {
            this.layoutWidth = screenWidth;
        } else {
            this.layoutWidth = Float.NaN;
        }
        if (height.isPercent()) {
            this.layoutHeight = screenHeight;
        } else {
            this.layoutHeight = Float.NaN;
        }

        // we'd better align it to the integer position to avoid a floating point error
        if (this.menu != null && this.ui.rootElement.getModularUI() == this) {
            // have already set
        } else {
            this.ui.rootElement._setModularUIInternal(this);
        }
        this.ui.rootElement.initScreen(screenWidth, screenHeight);
        this.ui.rootElement.markTaffyStyleDirty();
        calculateStyleAndLayout();

        // if dimension is auto, update real sizes after layout calculation
        if (width.isAuto()) {
            this.width = ui.rootElement.getSizeWidth();
            this.leftPos = isRelative ? (screenWidth - this.width) / 2 : ui.rootElement.getTaffyLayout().location().x;
        } else {
            this.leftPos = isRelative ? (screenWidth - this.width) / 2 : ui.rootElement.getTaffyLayout().location().x;
        }
        if (height.isAuto()) {
            this.height = ui.rootElement.getSizeHeight();
            this.topPos = isRelative ? (screenHeight - this.height) / 2 : ui.rootElement.getTaffyLayout().location().y;
        } else {
            this.topPos = isRelative ? (screenHeight - this.height) / 2 : ui.rootElement.getTaffyLayout().location().y;
        }

        this.leftPos = Math.round(this.leftPos);
        this.topPos = Math.round(this.topPos);
        this.ui.rootElement.clearLayoutCache();
    }

    void calculateStyleAndLayout() {
        int dirtyCount = 0;
        while (styleEngine.requireCalculate() || taffyTree.isDirty(ui.rootElement.nodeId)) {
            dirtyCount++;

            // calculate style, not for ever: a style listener may keep changing what is matched
            for (int i = 0; i < 10 && styleEngine.requireCalculate(); i++) {
                styleEngine.calculateStyle();
            }

            if (taffyTree.isDirty(ui.rootElement.nodeId)) {
                taffyTree.computeLayout(ui.rootElement.nodeId, new TaffySize<>(
                        Float.isNaN(layoutWidth) ? AvailableSpace.MAX_CONTENT : AvailableSpace.definite(layoutWidth),
                        Float.isNaN(layoutHeight) ? AvailableSpace.MAX_CONTENT : AvailableSpace.definite(layoutHeight)
                ));

                for (var nodeId : nodesWithNewLayout) {
                    var element = elementByNode.get(nodeId);
                    if (element != null) {
                        var hasGeometryChanged = nodesWithNewGeometry.contains(nodeId);
                        if (hasGeometryChanged) {
                            element.invalidateSubtreeBounds();
                        }
                        element.onLayoutChanged(hasGeometryChanged);
                    }
                }
                nodesWithNewLayout.clear();
                nodesWithNewGeometry.clear();
                // whatever was derived from the old geometry (the recipe viewers' extra areas) is stale now
                layoutGeneration++;
            }

            if (dirtyCount >= 10) {
                if (isDebugMode() || Platform.isDevEnv()) {
                    LDLib2.LOGGER.warn("UI layout is dirty for more than 10 times per frame, please check your style / layout code.");
                }
                break;
            }
        }
    }

    /**
     * Registers a callback to run once per rendered frame, just before style and layout settle, so
     * tree changes it makes are laid out in that same frame.
     *
     * <p>Frames are not ticks: this fires at the render rate, and also for a UI that has no
     * screen behind it. The callback receives {@link Util#getNanos()} sampled once at the
     * top of the frame, shared by every callback in it. A callback may add or remove callbacks,
     * including itself, while it runs.
     *
     * @see #removeFrameCallback
     */
    public void addFrameCallback(LongConsumer callback) {
        frameCallbacks.add(callback);
    }

    public void removeFrameCallback(LongConsumer callback) {
        frameCallbacks.remove(callback);
    }

    /** Called by the frame driver ({@link ModularUIWidget}) before style and layout settle. */
    void runFrameCallbacks() {
        if (frameCallbacks.isEmpty()) return;
        var nanos = Util.getNanos();
        // Copied: callbacks may register or unregister callbacks during the walk.
        for (var callback : List.copyOf(frameCallbacks)) {
            callback.accept(nanos);
        }
    }

    public void tick() {
        ui.rootElement.screenTick();
        tickCounter++;
    }

    public void tickServer() {
        ui.rootElement.serverTick();
        syncManager.tick();
        tickCounter++;
    }

    /**
     * Called when the UI is removed.
     * This method can be overridden to perform cleanup tasks.
     * <p>
     * The root element is only torn down if it still belongs to this UI: one that has been moved into
     * another {@link ModularUI} (a screen, an OS window) lives on there.
     */
    public void onRemoved() {
        if (clientState != null) {
            ModularUIClientAccess.releaseTextInput(this);
        }
        removed = true;
        EMBEDDED_UIS.remove(this);
        var owner = ui.rootElement.getModularUI();
        if (owner == null || owner == this) {
            ui.rootElement.onRemoved();
        }
        styleEngine.dispose();
    }

    /**
     * Request focus to the given element.
     * This will trigger FocusOut event on the old focused element and FocusIn event on the new focused element.
     * @param element the element to focus, or null to clear focus
     */
    public void requestFocus(@Nullable UIElement element) {
        if (focusedElement == element) return;

        if (focusedElement != null) {
            var focusOut = UIEvent.create(UIEvents.FOCUS_OUT);
            focusOut.target = focusedElement;
            focusOut.relatedTarget = element;
            UIEventDispatcher.dispatchEvent(focusOut, true, true, false);
        }

        if (element != null) {
            var focusIn = UIEvent.create(UIEvents.FOCUS_IN);
            focusIn.target = element;
            focusIn.relatedTarget = focusedElement;
            UIEventDispatcher.dispatchEvent(focusIn, true, true, false);
        }

        var lastFocusedElement = focusedElement;
        focusedElement = element;
        focusedPath = element == null ? List.of() : List.copyOf(element.getStructurePath());

        if (lastFocusedElement != null) {
            lastFocusedElement.removeClass("__focused__");
            var blur = UIEvent.create(UIEvents.BLUR);
            blur.target = lastFocusedElement;
            blur.relatedTarget = focusedElement;
            blur.hasBubblePhase = false;
            UIEventDispatcher.dispatchEvent(blur);
        }

        if (focusedElement != null) {
            focusedElement.addClass("__focused__");
            var focus = UIEvent.create(UIEvents.FOCUS);
            focus.target = focusedElement;
            focus.relatedTarget = lastFocusedElement;
            focus.hasBubblePhase = false;
            UIEventDispatcher.dispatchEvent(focus);
        }

        // Only a UI that has been shown on a client has client state, so this never reaches client
        // classes from a server-side instance.
        if (clientState != null) {
            ModularUIClientAccess.syncTextInput(this);
        }

        gesture++;
        if (focusedElement == element) tellPopups(lastFocusedElement);
    }

    /**
     * Whatever was removed while it had the focus, such as a field that is gone once its text is entered, leaves it to
     * what it was in: keys would go nowhere. Asked when there is a key, as an element may only be on the move before.
     */
    void returnLostFocus() {
        if (focusedElement == null || focusedElement.getModularUI() == this) return;
        for (var element : focusedPath.reversed()) {
            if (element.getModularUI() == this && element.isFocusable() && element.isActiveInHierarchy()) {
                requestFocus(element);
                return;
            }
        }
        clearFocus();
    }

    private void tellPopups(@Nullable UIElement from) {
        var to = focusedElement;
        for (int i = openPopups.size() - 1; i >= 0; i--) {
            if (i < openPopups.size()) openPopups.get(i).focusMoved(from, to);
            // whoever took it has told the rest
            if (focusedElement != to) return;
        }
    }

    List<Popup> openPopups() {
        return openPopups;
    }

    /** The innermost popup that is open and has the element in it. */
    @Nullable
    public Popup popupOf(@Nullable UIElement element) {
        Popup found = null;
        if (element == null) return null;
        for (var popup : openPopups) {
            if (popup.owns(element) && (found == null || found.element.isAncestorOf(popup.element))) found = popup;
        }
        return found;
    }

    /** Whether Esc is for a popup that is open and not for the screen. */
    public boolean isEscapeTaken() {
        for (var popup : openPopups) {
            if (popup.takesEscape() && popup.contains(focusedElement)) return true;
        }
        return false;
    }

    /**
     * Counts what the user does: a press of the mouse with the drag that follows, and what is typed into one field, are
     * one gesture each. A history merges the changes of one gesture into one step.
     */
    public long getGesture() {
        return gesture;
    }

    /** What changes from here on is a step of its own, e.g. because of a key that acts right away. */
    public void nextGesture() {
        gesture++;
    }

    /**
     * Gives the focus to the text field after (or before) the focused one, in the popup, dialog or else the whole UI it
     * is in, and selects its text.
     *
     * @return false if there is no other
     */
    public boolean focusNextField(boolean backwards) {
        if (!(focusedElement instanceof TextField from)) return false;
        var popup = popupOf(from);
        while (popup != null && popup.element == from) popup = popup.outer();
        var fields = new ArrayList<TextField>();
        collectFields(popup == null ? ui.rootElement : popup.element, fields);
        int at = fields.indexOf(from);
        if (at < 0 || fields.size() < 2) return false;
        var next = fields.get(Math.floorMod(at + (backwards ? -1 : 1), fields.size()));
        next.focus();
        next.selectAll();
        for (var parent = next.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof ScrollerView scroller) scroller.scrollToChild(next);
        }
        return true;
    }

    private static void collectFields(UIElement element, List<TextField> fields) {
        if (!element.isDisplayed() || !element.isVisible() || !element.isActive()) return;
        if (element instanceof TextField field) fields.add(field);
        for (var child : element.getChildren()) {
            collectFields(child, fields);
        }
    }

    public void clearFocus() {
        requestFocus(null);
    }

    /**
     * The UI currently dispatching input or rendering, or {@code null} outside of one.
     *
     * <p>Needed because some UI can be reached from more than one host: an {@code Editor} owns its
     * views, but a view torn off into its own window is rendered by a different {@code ModularUI},
     * and anything the editor spawns for it — a context menu, a dialog — has to be parented into
     * <em>that</em> one or it appears in the wrong window. Callers that have an element in hand
     * should prefer {@code element.getModularUI()}; this is the fallback for the ones that do not.
     */
    @Nullable
    public static ModularUI active() {
        return activeUI;
    }

    /**
     * Marks {@code ui} as {@link #active()} until the returned scope is closed. Restores the previous
     * value rather than clearing, so nested hosts unwind correctly.
     */
    public static Scope scopedActive(@Nullable ModularUI ui) {
        var previous = activeUI;
        activeUI = ui;
        return () -> activeUI = previous;
    }

    /**
     * Hit-tests at a GUI-scaled screen position without touching any state.
     *
     * <p>The counterpart to {@link #refreshHoveredElementAtScreen}, which is a mutator: it moves the
     * cached hover and rewrites the {@code __hovered__} class chain. Anything that only wants to
     * <em>ask</em> what is at a point — "can this be clicked?" — must not have to disturb the hover
     * to find out, or its own later assertions end up observing the probe rather than the UI.
     */
    @Nullable
    public UIElement hitTestAtScreen(float screenX, float screenY) {
        var local = new Matrix3x2f(lastDrawPose).invert().transformPosition(new Vector2f(screenX, screenY));
        var hit = ui.rootElement.hitTest(local.x, local.y);
        return hit == null ? null : hit.getA();
    }

    /**
     * Hit-tests at the given position and updates the cached hover element plus the {@code __hovered__}
     * class chain. Called once per frame from {@code ModularUIWidget#render}.
     *
     * <p>Exposed because every mouse method on {@code ModularUIWidget} routes to
     * {@link #getLastHoveredElement()} rather than hit-testing itself. Anything that synthesises input
     * outside the normal cursor pipeline — a test harness, a scripted tutorial, a remote driver — has to
     * move the logical cursor here first, or the event resolves against whatever was hovered last frame.
     *
     * @param localMouseX mouse x in root-element local space, i.e. screen space run back through the
     *                    inverse of {@link #getLastDrawPose()} (see {@code GUIContext#refreshLocalMouse})
     * @param localMouseY mouse y in the same space
     */
    public void refreshHoveredElement(float localMouseX, float localMouseY) {
        lastMouseX = localMouseX;
        lastMouseY = localMouseY;

        var hoverElement = ui.rootElement.hitTest(lastMouseX, lastMouseY);
        var newHoveredElement = hoverElement == null ? null : hoverElement.getA();
        if (lastHoveredElements.isEmpty() ||
                newHoveredElement != null && !newHoveredElement.getStructurePath().equals(lastHoveredElements)) {
            var hoveredElements = newHoveredElement == null ? List.<UIElement>of() : newHoveredElement.getStructurePath();
            for (var element : lastHoveredElements) {
                if (!hoveredElements.contains(element)) {
                    element.removeClass("__hovered__");
                }
            }

            lastHoveredElements.clear();
            lastHoveredElements.addAll(hoveredElements);
            for (var element : lastHoveredElements) {
                element.addClass("__hovered__");
            }
        }

        lastHoveredElement = newHoveredElement;
    }

    /**
     * Maps a GUI-scaled screen position into the root element's local space and refreshes the hover
     * from it. This is the inverse of the transform {@code GUIContext} applies each frame.
     */
    public void refreshHoveredElementAtScreen(float screenX, float screenY) {
        var local = new Matrix3x2f(lastDrawPose).invert().transformPosition(new Vector2f(screenX, screenY));
        refreshHoveredElement(local.x, local.y);
    }

    // Tooltip/widget/rendering methods are in ModularUIClientAccess and ModularUIWidget (extracted from here)

    /**
     * Marks this UI as drawn inside {@code host}, an element of another UI (e.g. the UI editor's simulation canvas),
     * so the debugger can reach it: F12 with focus inside the host targets it and the target pickers list it.
     * The host still draws it and feeds it input. Undone by {@link #onRemoved()}.
     *
     * @param name label shown in the debugger's target picker
     */
    public void embedIn(UIElement host, String name) {
        this.embeddingHost = host;
        this.embeddedName = name;
        EMBEDDED_UIS.add(this);
    }

    /** The UI owning the screen or window this one is shown in: itself unless embedded. */
    public ModularUI getOutermostUI() {
        var current = this;
        while (current.embeddingHost != null && current.embeddingHost.getModularUI() != null) {
            current = current.embeddingHost.getModularUI();
        }
        return current;
    }

    /** The UIs embedded directly in an element of this one. */
    public List<ModularUI> getEmbeddedUIs() {
        var result = new ArrayList<ModularUI>();
        for (var embedded : EMBEDDED_UIS) {
            if (!embedded.removed && embedded.embeddingHost != null && embedded.embeddingHost.getModularUI() == this) {
                result.add(embedded);
            }
        }
        return result;
    }

    /** Visits every UI embedded in this one, however deeply, labelled by its path from {@code label}, e.g. {@code "Game Window / Simulation"}. */
    public void visitEmbeddedUIs(String label, BiConsumer<String, ModularUI> visitor) {
        for (var embedded : getEmbeddedUIs()) {
            var path = label + " / " + embedded.embeddedName;
            visitor.accept(path, embedded);
            embedded.visitEmbeddedUIs(path, visitor);
        }
    }

    /** The UI the debugger key opens a debugger on: the embedded UI whose host holds focus, otherwise this one. */
    ModularUI debugTargetAtFocus() {
        if (focusedElement == null) return this;
        for (var embedded : getEmbeddedUIs()) {
            if (embedded.allowDebugMode && embedded.embeddingHost.isAncestorOf(focusedElement)) {
                return embedded.debugTargetAtFocus();
            }
        }
        return this;
    }

}
