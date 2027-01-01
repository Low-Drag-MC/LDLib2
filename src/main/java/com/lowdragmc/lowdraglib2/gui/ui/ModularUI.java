package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.MinecraftAccessor;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.holder.DebugScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.gui.ui.debugger.UIDebugger;
import com.lowdragmc.lowdraglib2.gui.ui.debugger.UIDebuggerWindow;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.style.HierarchicalStyleMatcher;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.utils.animation.AnimationEngine;
import com.lowdragmc.lowdraglib2.gui.sync.UISyncManager;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import com.lowdragmc.lowdraglib2.gui.holder.IModularUIHolder;
import com.lowdragmc.lowdraglib2.gui.ui.layout.LayoutProperties;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleEngine;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.lowdragmc.lowdraglib2.gui.LDLibFonts;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.math.Size;
import com.lowdragmc.lowdraglib2.utils.Scope;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.vfyjxf.taffy.geometry.TaffySize;
import dev.vfyjxf.taffy.style.AvailableSpace;
import dev.vfyjxf.taffy.style.TaffyDimension;
import dev.vfyjxf.taffy.style.TaffyPosition;
import dev.vfyjxf.taffy.tree.NodeId;
import dev.vfyjxf.taffy.tree.TaffyTree;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.Util;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.appliedenergistics.yoga.YogaConstants;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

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
@MethodsReturnNonnullByDefault
@KJSBindings
public class ModularUI {
    /**
     * The UI currently handling input or rendering, when that is not the one a caller can reach from
     * its own element tree.
     *
     * @see #active()
     */
    @OnlyIn(Dist.CLIENT)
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
    @OnlyIn(Dist.CLIENT)
    @Nullable
    private ModularUIWidget widget;
    @Nullable
    @OnlyIn(Dist.CLIENT)
    @Getter(onMethod_ = {@OnlyIn(Dist.CLIENT)})
    private Screen screen;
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
    private float layoutWidth = YogaConstants.UNDEFINED, layoutHeight = YogaConstants.UNDEFINED;
    @Getter
    private float leftPos, topPos, width, height;
    @Getter
    private final DragHandler dragHandler = new DragHandler(this);
    @Getter
    private long tickCounter = 0;
    /** How often a button, a key or the wheel has been used on this UI. */
    @Getter
    private long inputCounter = 0;
    @Getter
    private Matrix4f lastDrawPose = new Matrix4f();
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
    private boolean tickWhileRending;
    @Getter @Setter
    private boolean focused;
    @Getter @Setter
    private boolean drawTooltips = true;
    @Getter @Setter
    private boolean drawDrag = true;
    /**
     * Whether this UI draws its tooltips while the cursor carries an item, which only happens on a container screen.
     * {@code false} by default, like in vanilla containers: nothing is drawn next to the carried item, neither a
     * tooltip nor the texture of a running drag. May be changed at any time and applies from the next frame on.
     * {@link #isDrawTooltips()} still has to be {@code true} for tooltips and {@link #isDrawDrag()} for the drag texture.
     */
    @Getter @Setter
    private boolean drawTooltipsWhileCarrying = false;
    @Nullable
    @Getter
    private UIElement lastHoveredElement;
    @Getter
    private final List<UIElement> lastHoveredElements = new ArrayList<>();
    @Getter
    private UIElement lastMouseDownElement;
    @Getter
    private UIElement lastMouseMoveElement;
    @Getter
    private UIElement lastMouseClickElement;
    @Getter
    private UIElement lastMouseDragElement;
    @Getter
    private int lastMouseDownButton = -1, lastMouseClickButton = -1;
    @Getter
    private int lastPressedKeyCode = - 1, lastPressedScanCode = -1, lastPressedModifiers = -1;
    @Getter
    private long lastMouseClickTime;
    @Getter
    private float lastMouseX, lastMouseY, lastMouseDownX, lastMouseDownY;
    @Getter @Nullable
    private UIElement focusedElement = null;
    /** From the root down to it, as it was when it got the focus. */
    private List<UIElement> focusedPath = List.of();
    /** From the one opened first to the one on top. */
    private final List<Popup> openPopups = new ArrayList<>();
    private long gesture;
    private final List<Rect2i> extraAreas = new ArrayList<>();

    // hover tips
    @Nullable
    @Getter
    private List<Component> tooltipTexts;
    @Nullable
    @Getter
    private TooltipComponent tooltipComponent;
    @Nullable
    @OnlyIn(Dist.CLIENT)
    private Font tooltipFont;
    @Getter
    private ItemStack tooltipStack = ItemStack.EMPTY;
    @Getter @Setter
    private boolean allowDebugMode = true;
    @Getter @Setter
    private boolean debugMode = false;
    @Nullable
    private UIDebugger uiDebuggerCache;
    /** A queued {@link #setDebuggerWindowed} — see {@link #applyPendingDebuggerHost}. */
    @Nullable
    private Boolean pendingDebuggerWindowed;
    /** Live UIs drawn inside an element of another UI, see {@link #embedIn}. Global because the host element may move between UIs. */
    private static final Set<ModularUI> EMBEDDED_UIS = new LinkedHashSet<>();
    @Nullable
    private UIElement embeddingHost;
    private String embeddedName = "";
    /**
     * Whether this UI has been torn down and not re-initialised since.
     *
     * <p>The honest answer to "is this still being shown", and not one a caller can work out for
     * itself: a screen pushed under a gui layer is not {@code Minecraft#screen} any more but is very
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

    /// screen only
    @OnlyIn(Dist.CLIENT)
    public void setScreenAndInit(Screen screen) {
        setScreen(screen);
        init(screen.width, screen.height);
    }

    @OnlyIn(Dist.CLIENT)
    public void setScreen(@Nullable Screen screen) {
        this.screen = screen;
    }

    @OnlyIn(Dist.CLIENT)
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

    private void calculateStyleAndLayout() {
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

                extraAreas.clear();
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
     * {@link Screen} behind it. The callback receives {@link Util#getNanos()} sampled once at the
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

    private void runFrameCallbacks() {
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
    @OnlyIn(Dist.CLIENT)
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
            if (screen != null) {
                screen.setFocused(getWidget());
            }
        }

        gesture++;
        if (focusedElement == element) tellPopups(lastFocusedElement);
    }

    /**
     * Whatever was removed while it had the focus, such as a field that is gone once its text is entered, leaves it to
     * what it was in: keys would go nowhere. Asked when there is a key, as an element may only be on the move before.
     */
    private void returnLostFocus() {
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

    @OnlyIn(Dist.CLIENT)
    public void clearFocus() {
        requestFocus(null);
    }

    /**
     * Finds the {@link ModularUI} behind a screen, however it got there — a screen that is itself a
     * holder, a menu-backed {@code AbstractContainerScreen}, or a widget attached to some other
     * screen.
     *
     * <p>Lives here because "is there an LDLib2 UI on screen right now" is a question any mod can
     * need to ask, and answering it means knowing all three attachment routes.
     */
    @OnlyIn(Dist.CLIENT)
    @Nullable
    public static ModularUI of(@Nullable Screen screen) {
        if (screen == null) return null;
        if (screen instanceof IModularUIHolder holder && holder.hasModularUI()) {
            return holder.getModularUI();
        }
        if (screen instanceof AbstractContainerScreen<?> container
                && container.getMenu() instanceof IModularUIHolder holder && holder.hasModularUI()) {
            return holder.getModularUI();
        }
        for (var child : screen.children()) {
            if (child instanceof IModularUIHolder holder && holder.hasModularUI()) {
                return holder.getModularUI();
            }
        }
        return null;
    }

    /**
     * Hit-tests at a GUI-scaled screen position without touching any state.
     *
     * <p>The counterpart to {@link #refreshHoveredElementAtScreen}, which is a mutator: it moves the
     * cached hover and rewrites the {@code __hovered__} class chain. Anything that only wants to
     * <em>ask</em> what is at a point — "can this be clicked?" — must not have to disturb the hover
     * to find out, or its own later assertions end up observing the probe rather than the UI.
     */
    @OnlyIn(Dist.CLIENT)
    @Nullable
    public UIElement hitTestAtScreen(float screenX, float screenY) {
        var local = new Matrix4f(lastDrawPose).invert().transformPosition(new Vector3f(screenX, screenY, 0));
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
    @OnlyIn(Dist.CLIENT)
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
    @OnlyIn(Dist.CLIENT)
    public void refreshHoveredElementAtScreen(float screenX, float screenY) {
        var local = new Matrix4f(lastDrawPose).invert().transformPosition(new Vector3f(screenX, screenY, 0));
        refreshHoveredElement(local.x, local.y);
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
    @OnlyIn(Dist.CLIENT)
    @Nullable
    public static ModularUI active() {
        return activeUI;
    }

    /**
     * Marks {@code ui} as {@link #active()} until the returned scope is closed. Restores the previous
     * value rather than clearing, so nested hosts unwind correctly.
     */
    @OnlyIn(Dist.CLIENT)
    public static Scope scopedActive(@Nullable ModularUI ui) {
        var previous = activeUI;
        activeUI = ui;
        return () -> activeUI = previous;
    }

    /**
     * Routes files dropped onto the window from outside the game to the element under the cursor, as a
     * {@link UIEvents#FILE_DROP} event that bubbles up from it.
     * <p>
     * The cursor position is queried from the window rather than taken from the last mouse move: the
     * operating system does not deliver mouse movement while a drag from another application is in
     * progress, so the cached hover element is whatever was under the cursor before the drag began.
     *
     * @return true if any element handled the drop.
     */
    @OnlyIn(Dist.CLIENT)
    public boolean onFilesDrop(List<File> files) {
        return onFilesDrop(files, UISurface.main());
    }

    /**
     * As {@link #onFilesDrop(List)}, but against a UI that is not hosted in the game window — the
     * cursor has to be queried from that window and scaled by its own size.
     */
    @OnlyIn(Dist.CLIENT)
    public boolean onFilesDrop(List<File> files, UISurface surface) {
        if (files.isEmpty()) return false;
        var x = new double[1];
        var y = new double[1];
        GLFW.glfwGetCursorPos(surface.windowHandle(), x, y);
        var mouseX = x[0] * surface.guiScaledWidth() / surface.screenWidth();
        var mouseY = y[0] * surface.guiScaledHeight() / surface.screenHeight();

        var hit = ui.rootElement.hitTest(mouseX, mouseY);
        if (hit == null) return false;
        var event = UIEvent.create(UIEvents.FILE_DROP);
        event.x = (float) mouseX;
        event.y = (float) mouseY;
        event.droppedFiles = List.copyOf(files);
        event.target = hit.getA();
        UIEventDispatcher.dispatchEvent(event);
        return event.hasHandler;
    }

    @OnlyIn(Dist.CLIENT)
    public void setHoverTooltip(List<Component> tooltipTexts, ItemStack tooltipStack, @Nullable Font tooltipFont, @Nullable TooltipComponent tooltipComponent) {
        this.tooltipTexts = tooltipTexts;
        this.tooltipStack = tooltipStack;
        this.tooltipFont = tooltipFont;
        this.tooltipComponent = tooltipComponent;
    }

    @OnlyIn(Dist.CLIENT)
    public void cleanTooltip() {
        tooltipTexts = null;
        tooltipComponent = null;
        tooltipFont = null;
        tooltipStack = ItemStack.EMPTY;
    }

    @OnlyIn(Dist.CLIENT)
    @Nullable
    public Font getTooltipFont() {
        return tooltipFont;
    }

    /**
     * Tooltips have no element to style them, so they take the root element's {@code font}, which is
     * how an editor's font preference reaches them. Lines naming a font of their own keep it, and so
     * do tooltips an element draws with a {@link Font} of its own.
     */
    @OnlyIn(Dist.CLIENT)
    private List<Component> withRootFont(List<Component> texts) {
        if (tooltipFont != null) return texts;
        var font = ui.rootElement.getStyleBag().getComputed(PropertyRegistry.FONT);
        if (font == null || font.equals(net.minecraft.network.chat.Style.DEFAULT_FONT)) return texts;
        var result = new ArrayList<Component>(texts.size());
        for (var text : texts) {
            result.add(text.getStyle().getFont().equals(net.minecraft.network.chat.Style.DEFAULT_FONT)
                    ? text.copy().withStyle(style -> style.withFont(font)) : text);
        }
        return result;
    }

    @OnlyIn(Dist.CLIENT)
    public ModularUIWidget getWidget() {
        if (widget == null) {
            widget = new ModularUIWidget();
        }
        return widget;
    }

    /**
     * Runs one of the {@link CommandEvents} against this UI, exactly as its key chord would.
     *
     * <p>For a keymap that resolved the chord itself: the action still has to reach whatever holds the
     * selection, and that routing lives in one place.
     *
     * @return true if a handler stopped or claimed it.
     */
    @OnlyIn(Dist.CLIENT)
    public boolean dispatchCommand(String command) {
        return getWidget().dispatchCommand(command, lastPressedKeyCode, lastPressedScanCode, lastPressedModifiers, true);
    }

    @OnlyIn(Dist.CLIENT)
    public List<Rect2i> getGuiExtraAreas() {
        if (extraAreas.isEmpty()) calculateExtraAreas();
        return extraAreas;
    }

    @OnlyIn(Dist.CLIENT)
    private void calculateExtraAreas() {
        extraAreas.clear();
        ui.rootElement.appendExtraAreas(extraAreas);
    }

    /**
     * This UI's debugger, or {@code null} if it has never had one. Creates nothing and enables
     * nothing, unlike {@link #acquireDebugger()} — so asking is never what starts a session.
     */
    @OnlyIn(Dist.CLIENT)
    @Nullable
    public UIDebugger getUiDebugger() {
        return uiDebuggerCache;
    }

    /**
     * Marks this UI as being inspected and returns its debugger, without opening a host for it.
     *
     * <p>{@link #enableDebugger(boolean)} pushes a screen, which is right when the user asks for one
     * but wrong when a host that already exists wants to retarget itself at this UI — a floating
     * window's UI, say. That case needs the debugger, not a second host.
     */
    @OnlyIn(Dist.CLIENT)
    public UIDebugger acquireDebugger() {
        this.debugMode = true;
        if (uiDebuggerCache == null) {
            uiDebuggerCache = new UIDebugger(this);
        }
        return uiDebuggerCache;
    }

    /**
     * Opens or closes a debugger on this UI.
     *
     * <p>It opens where it always has, as a {@link DebugScreen} layered over the game — that is one
     * keypress with nothing else to know. The title bar's window toggle then moves it into an OS
     * window of its own, which is where it stops covering the UI it inspects; see
     * {@link #setDebuggerWindowed}.
     */
    @OnlyIn(Dist.CLIENT)
    public void enableDebugger(boolean debugMode) {
        if (this.debugMode == debugMode) return;
        this.debugMode = debugMode;
        if (debugMode) {
            Minecraft.getInstance().pushGuiLayer(new DebugScreen(acquireDebugger()));
        } else {
            // Both hosts, because either could be the one showing it. Leaving the other open would
            // put a debugger on screen that its own target no longer believes in.
            UIDebuggerWindow.closeFor(this);
            dismissDebugScreen();
        }
    }

    /**
     * Pops the debug screen layer, if the top one is this UI's.
     *
     * <p>Guarded twice over. Only a layer of ours, because something else may have been pushed above
     * it and popping that would be a different screen disappearing; and only the debugger this UI
     * currently owns, because a debug screen that has been retargeted elsewhere is no longer ours to
     * close.
     */
    @OnlyIn(Dist.CLIENT)
    private void dismissDebugScreen() {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof DebugScreen debugScreen && debugScreen.uiDebugger == uiDebuggerCache) {
            minecraft.popGuiLayer();
        }
    }

    /** Whether this UI's debugger is in an OS window of its own rather than layered over the game. */
    @OnlyIn(Dist.CLIENT)
    public boolean isDebuggerWindowed() {
        return UIDebuggerWindow.windowFor(this) != null;
    }

    /**
     * Moves an open debugger between its two hosts, without ending the session.
     *
     * <p>The order matters in both directions and is the whole content of this method: the incoming
     * host adopts the debugger element <em>before</em> the outgoing one goes away, or the outgoing
     * one takes it down with it — popping a gui layer runs {@code removed()} over everything still
     * parented under it.
     *
     * <p>Requesting a window can fail (native fullscreen, a GLFW with no windowing platform), in
     * which case nothing moves and the debugger stays where it is.
     */
    @OnlyIn(Dist.CLIENT)
    public void setDebuggerWindowed(boolean windowed) {
        if (!debugMode || uiDebuggerCache == null || windowed == isDebuggerWindowed()) return;
        var minecraft = Minecraft.getInstance();
        if (windowed) {
            if (!UIDebuggerWindow.openFor(uiDebuggerCache)) return;
            dismissDebugScreen();
        } else {
            minecraft.pushGuiLayer(new DebugScreen(uiDebuggerCache));
            var window = UIDebuggerWindow.windowFor(this);
            if (window != null) {
                window.handOff();
            }
        }
    }

    /**
     * Applies a host switch the debugger's title bar asked for.
     *
     * <p>Called by whichever host is showing it, between frames. The request is queued rather than
     * acted on because it arrives from inside the toggle's own click dispatch, and switching hosts
     * reparents the whole debugger — the toggle's own great-grandparent — out from under it.
     */
    @OnlyIn(Dist.CLIENT)
    public void applyPendingDebuggerHost() {
        var pending = pendingDebuggerWindowed;
        if (pending == null) return;
        pendingDebuggerWindowed = null;
        setDebuggerWindowed(pending);
    }

    /**
     * Asks for a host switch on the next frame.
     *
     * @see #applyPendingDebuggerHost()
     */
    @OnlyIn(Dist.CLIENT)
    public void requestDebuggerWindowed(boolean windowed) {
        pendingDebuggerWindowed = windowed;
    }

    /**
     * Whether the debugger has turned the pointer into an element inspector, in which case presses on
     * this UI select rather than activate.
     */
    @OnlyIn(Dist.CLIENT)
    private boolean isPickingElements() {
        return debugMode && uiDebuggerCache != null && uiDebuggerCache.isFocusMode();
    }

    /**
     * Marks this UI as drawn inside {@code host}, an element of another UI (e.g. the UI editor's simulation canvas),
     * so the debugger can reach it: F3 with focus inside the host targets it and the target pickers list it.
     * The host still draws it and feeds it input. Undone by {@link #onRemoved()}.
     *
     * @param name label shown in the debugger's target picker
     */
    @OnlyIn(Dist.CLIENT)
    public void embedIn(UIElement host, String name) {
        this.embeddingHost = host;
        this.embeddedName = name;
        EMBEDDED_UIS.add(this);
    }

    /** The UI owning the screen or window this one is shown in: itself unless embedded. */
    @OnlyIn(Dist.CLIENT)
    public ModularUI getOutermostUI() {
        var current = this;
        while (current.embeddingHost != null && current.embeddingHost.getModularUI() != null) {
            current = current.embeddingHost.getModularUI();
        }
        return current;
    }

    /** The UIs embedded directly in an element of this one. */
    @OnlyIn(Dist.CLIENT)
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
    @OnlyIn(Dist.CLIENT)
    public void visitEmbeddedUIs(String label, BiConsumer<String, ModularUI> visitor) {
        for (var embedded : getEmbeddedUIs()) {
            var path = label + " / " + embedded.embeddedName;
            visitor.accept(path, embedded);
            embedded.visitEmbeddedUIs(path, visitor);
        }
    }

    /** The UI F3 opens a debugger on: the embedded UI whose host holds focus, otherwise this one. */
    @OnlyIn(Dist.CLIENT)
    private ModularUI debugTargetAtFocus() {
        if (focusedElement == null) return this;
        for (var embedded : getEmbeddedUIs()) {
            if (embedded.allowDebugMode && embedded.embeddingHost.isAncestorOf(focusedElement)) {
                return embedded.debugTargetAtFocus();
            }
        }
        return this;
    }

    @ParametersAreNonnullByDefault
    @MethodsReturnNonnullByDefault
    @OnlyIn(Dist.CLIENT)
    public class ModularUIWidget implements GuiEventListener, NarratableEntry, Renderable, IModularUIHolder {
        private long lastTick;

        @Override
        public ModularUI getModularUI() {
            return ModularUI.this;
        }

        // narration
        @Override
        public NarrationPriority narrationPriority() {
            if (focused) {
                return NarrationPriority.FOCUSED;
            } else {
                return isHovered() ? NarrationPriority.HOVERED : NarrationPriority.NONE;
            }
        }

        @Override
        public void updateNarration(NarrationElementOutput narrationElementOutput) {

        }

        public boolean isHovered() {
            return lastHoveredElement != null;
        }

        @Override
        public boolean isMouseOver(double mouseX, double mouseY) {
            return isHovered();
        }

        @Override
        public ScreenRectangle getRectangle() {
            return new ScreenRectangle(Math.round(leftPos), Math.round(topPos), Math.round(width), Math.round(height));
        }

        /// event handling
        @Override
        public void setFocused(boolean focused) {
            ModularUI.this.setFocused(focused);
        }

        @Override
        public boolean isFocused() {
            return ModularUI.this.isFocused();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            inputCounter++;
            // Picking comes first and swallows the press: in focus mode the pointer is an inspector,
            // and inspecting a button is not supposed to also press it. Handled here rather than in
            // whatever host is showing this UI, because since the debugger became a window of its own
            // it need not be the same host - and both paths arrive through this method.
            if (isPickingElements()) {
                uiDebuggerCache.pickHovered();
                return true;
            }
            gesture++;
            lastMouseDownX = (float) mouseX;
            lastMouseDownY = (float) mouseY;
            lastMouseDownButton = button;
            lastMouseDownElement = getLastHoveredElement();
            if (lastMouseDownElement != null) {
                if (!lastMouseDownElement.isFocusable()) {
                    clearFocus();
                    var structurePath = lastMouseDownElement.getStructurePath();
                    for (int i = structurePath.size() - 1; i >= 0; i--) {
                        var element = structurePath.get(i);
                        if (element.isFocusable()) {
                            if (element.isActiveInHierarchy()) {
                                requestFocus(element);
                            }
                            break;
                        }
                    }
                } else if (lastMouseDownElement.isActiveInHierarchy()) {
                    requestFocus(lastMouseDownElement);
                }
                var event = UIEvent.create(UIEvents.MOUSE_DOWN);
                event.x = (float) mouseX;
                event.y = (float) mouseY;
                event.button = button;
                event.target = lastMouseDownElement;
                UIEventDispatcher.dispatchEvent(event);
                return event.hasHandler;
            } else {
                clearFocus();
            }
            return false;
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            inputCounter++;
            // The other half of the swallowed press. Without it the release still lands, and against
            // whatever element the last real click remembered — which fires a CLICK on it, so
            // inspecting a button you had already pressed once would press it again.
            if (isPickingElements()) return true;
            lastMouseDownButton = -1;
            var releasedElement = getLastHoveredElement();
            if (dragHandler.isDragging()) {
                if (releasedElement != null) {
                    var event = UIEvent.create(UIEvents.DRAG_PERFORM);
                    dispatchDragEvent(mouseX, mouseY, 0, 0, releasedElement, event);
                }
                dragHandler.stopDrag(releasedElement);
            }
            if (releasedElement != null) {
                var event = UIEvent.create(UIEvents.MOUSE_UP);
                event.x = (float) mouseX;
                event.y = (float) mouseY;
                event.button = button;
                event.target = releasedElement;
                UIEventDispatcher.dispatchEvent(event);
                var hasHandler = event.hasHandler;
                if (releasedElement == lastMouseDownElement) {
                    var clickEvent = UIEvent.create(UIEvents.CLICK);
                    clickEvent.x = (float) mouseX;
                    clickEvent.y = (float) mouseY;
                    clickEvent.button = button;
                    clickEvent.target = releasedElement;
                    UIEventDispatcher.dispatchEvent(clickEvent);
                    hasHandler |= clickEvent.hasHandler;
                    if (lastMouseClickElement == releasedElement && button == lastMouseClickButton) {
                        if (Util.getMillis() - lastMouseClickTime < 300) { // 300ms follow HTML5 spec
                            var doubleClickEvent = UIEvent.create(UIEvents.DOUBLE_CLICK);
                            doubleClickEvent.x = (float) mouseX;
                            doubleClickEvent.y = (float) mouseY;
                            doubleClickEvent.button = button;
                            doubleClickEvent.target = releasedElement;
                            UIEventDispatcher.dispatchEvent(doubleClickEvent);
                            hasHandler |= doubleClickEvent.hasHandler;
                            lastMouseClickElement = null;
                        } else {
                            lastMouseClickElement = releasedElement;
                        }
                    } else {
                        lastMouseClickElement = releasedElement;
                    }
                }
                lastMouseClickButton = button;
                lastMouseClickTime = Util.getMillis();
                return hasHandler;
            }
            lastMouseClickButton = button;
            lastMouseClickTime = Util.getMillis();
            return false;
        }

        @Override
        public void mouseMoved(double mouseX, double mouseY) {
            var current = getLastHoveredElement();
            if (current != null) {
                var event = UIEvent.create(UIEvents.MOUSE_MOVE);
                event.x = (float) mouseX;
                event.y = (float) mouseY;
                event.target = current;
                UIEventDispatcher.dispatchEvent(event);
            }
            if (lastMouseMoveElement == null && current != null) {
                lastMouseMoveElement = current;
                triggerMouseEnter(lastMouseMoveElement, mouseX, mouseY);
            } else if (lastMouseMoveElement != null && current == null) {
                triggerMouseLeave(lastMouseMoveElement, mouseX, mouseY);
                lastMouseMoveElement = null;
            } else if (lastMouseMoveElement != null && lastMouseMoveElement != current) {
                triggerMouseLeave(lastMouseMoveElement, mouseX, mouseY);
                triggerMouseEnter(current, mouseX, mouseY);
                lastMouseMoveElement = current;
            }
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            inputCounter++;
            var current = getLastHoveredElement();
            if (current != null) {
                var event = UIEvent.create(UIEvents.MOUSE_WHEEL);
                event.x = (float) mouseX;
                event.y = (float) mouseY;
                event.deltaX = (float) scrollX;
                event.deltaY = (float) scrollY;
                event.target = current;
                UIEventDispatcher.dispatchEvent(event);
                return event.hasHandler;
            }
            return false;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            if (dragHandler.isDragging()) {
                var hasHandler = false;
                var current = getLastHoveredElement();
                if (dragHandler.dragSource != null) {
                    var event = UIEvent.create(UIEvents.DRAG_SOURCE_UPDATE);
                    event.hasBubblePhase = false;
                    event.hasCapturePhase = true;
                    dispatchDragEvent(mouseX, mouseY, dragX, dragY, dragHandler.dragSource, event);
                    hasHandler = event.hasHandler;
                }
                if (current != null) {
                    if (lastMouseDragElement == current) {
                        var event = UIEvent.create(UIEvents.DRAG_UPDATE);
                        dispatchDragEvent(mouseX, mouseY, dragX, dragY, current, event);
                        hasHandler |= event.hasHandler;
                    } else {
                        if (lastMouseDragElement != null) {
                            var event = UIEvent.create(UIEvents.DRAG_LEAVE);
                            event.hasBubblePhase = false;
                            event.relatedTarget = current;
                            dispatchDragEvent(mouseX, mouseY, dragX, dragY, lastMouseDragElement, event);
                        }
                        lastMouseDragElement = current;
                        var event = UIEvent.create(UIEvents.DRAG_ENTER);
                        event.hasBubblePhase = false;
                        dispatchDragEvent(mouseX, mouseY, dragX, dragY, current, event);
                        hasHandler |= event.hasHandler;
                    }
                    return hasHandler;
                } else if (lastMouseDragElement != null) {
                    var event = UIEvent.create(UIEvents.DRAG_LEAVE);
                    event.hasBubblePhase = false;
                    dispatchDragEvent(mouseX, mouseY, dragX, dragY, lastMouseDragElement, event);
                    lastMouseDragElement = null;
                    hasHandler |= event.hasHandler;
                    return hasHandler;
                }
            }
            return false;
        }

        private void dispatchDragEvent(double mouseX, double mouseY, double dragX, double dragY, UIElement current, UIEvent event) {
            event.x = (float) mouseX;
            event.y = (float) mouseY;
            event.deltaX = (float) dragX;
            event.deltaY = (float) dragY;
            // TODO fix dragStartX and dragStartY
            event.dragStartX = lastMouseDownX;
            event.dragStartY = lastMouseDownY;
            event.dragHandler = dragHandler;
            event.target = current;
            UIEventDispatcher.dispatchEvent(event, true, true, false);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            inputCounter++;
            returnLostFocus();
            if (allowDebugMode && keyCode == GLFW.GLFW_KEY_F3) {
                var target = debugTargetAtFocus();
                target.enableDebugger(!target.debugMode);
                // consume it, or the host forwards the same F3 into the embedded UI and toggles it back
                if (target != ModularUI.this) return true;
            }
            // The debugger's own chords, handled here so they work with the pointer over the UI being
            // inspected — which, now that the debugger is a window of its own, is not where its
            // keyboard is. Live only while it is open, so a UI's own F1 is untouched otherwise.
            if (debugMode && uiDebuggerCache != null) {
                if (keyCode == GLFW.GLFW_KEY_F1) {
                    uiDebuggerCache.setFocusMode(!uiDebuggerCache.isFocusMode());
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_F4) {
                    uiDebuggerCache.setRenderUIShaping(!uiDebuggerCache.isRenderUIShaping());
                    return true;
                }
            }
            lastPressedKeyCode = keyCode;
            lastPressedScanCode = scanCode;
            lastPressedModifiers = modifiers;
            var hasHandler = false;
            var command = getCommandType(keyCode);
            if (focusedElement != null) {
                var event = UIEvent.create(UIEvents.KEY_DOWN);
                event.keyCode = keyCode;
                event.scanCode = scanCode;
                event.modifiers = modifiers;
                event.target = focusedElement;
                UIEventDispatcher.dispatchEvent(event);
                hasHandler = event.hasHandler;
                if (keyCode == GLFW.GLFW_KEY_TAB && !event.propagationStopped && !KeyState.isCtrlDown() && !KeyState.isAltDown()
                        && focusNextField(KeyState.isShiftDown())) {
                    return true;
                }
                // This table is the fallback for UIs with no keymap of their own. Once a keymap has seen
                // the key it owns the outcome - whether it ran something, or deliberately has nothing
                // bound to that chord any more - and this table firing as well would either run the
                // action twice or keep a rebound shortcut alive on its old key. Same for a key some
                // element consumed outright.
                if (command != null && !event.propagationStopped && !event.keymapResolved) {
                    hasHandler |= dispatchCommand(command, keyCode, scanCode, modifiers);
                }
                return hasHandler;
            } else if (command != null){
                return dispatchCommand(command, keyCode, scanCode, modifiers);
            }
            return false;
        }

        /**
         * The editor command a key chord maps to, if any.
         *
         * <p>Resolved through {@link KeyState} rather than {@code Screen.isCopy}/{@code hasControlDown}
         * because those read Minecraft's own window handle, and {@code glfwGetKey} is per-window: with
         * a UI focused in any other window they all return false and every shortcut here silently
         * stops working. On the game window {@link KeyState} falls through to the very same calls.
         */
        @Nullable
        protected String getCommandType(int keyCode) {
            var command = KeyState.isCommandChord();
            var commandShift = KeyState.isCtrlDown() && KeyState.isShiftDown() && !KeyState.isAltDown();
            if (KeyState.isCopy(keyCode)) {
                return CommandEvents.COPY;
            } else if (KeyState.isPaste(keyCode)) {
                return CommandEvents.PASTE;
            } else if (KeyState.isCut(keyCode)) {
                return CommandEvents.CUT;
            } else if (KeyState.isSelectAll(keyCode)) {
                return CommandEvents.SELECT_ALL;
            } else if (keyCode == GLFW.GLFW_KEY_Z && command) {
                return CommandEvents.UNDO;
            } else if (keyCode == GLFW.GLFW_KEY_Z && commandShift) {
                return CommandEvents.REDO;
            } else if (keyCode == GLFW.GLFW_KEY_Y && command) {
                return CommandEvents.REDO;
            } else if (keyCode == GLFW.GLFW_KEY_F && command) {
                return CommandEvents.FIND;
            } else if (keyCode == GLFW.GLFW_KEY_S && command) {
                return CommandEvents.SAVE;
            } else if (keyCode == GLFW.GLFW_KEY_D && command) {
                return CommandEvents.DUPLICATE;
            }
            return null;
        }

        /**
         * Runs one of the {@link CommandEvents} against the UI, the way a key chord does.
         *
         * <p>With something focused the command starts there and bubbles, so a handler that acts on it must
         * stop it. With nothing focused the first element to claim it gets it.
         *
         * <p>Public because a keymap resolves its own chords and then needs this exact routing to reach
         * the same handlers a built-in chord would have.
         *
         * @return true if anything handled the command.
         */
        public boolean dispatchCommand(String command, int keyCode, int scanCode, int modifiers) {
            return dispatchCommand(command, keyCode, scanCode, modifiers, false);
        }

        /**
         * @param taken answer whether a handler stopped or claimed it, not whether any listener heard it — which is
         *              what decides if the key press is kept from the game.
         */
        public boolean dispatchCommand(String command, int keyCode, int scanCode, int modifiers, boolean taken) {
            returnLostFocus();
            if (focusedElement != null) {
                var event = createExecuteCommandEvent(command, keyCode, scanCode, modifiers);
                event.target = focusedElement;
                UIEventDispatcher.dispatchEvent(event);
                return taken ? event.propagationStopped : event.hasHandler;
            }
            var event = createValidCommandEvent(command, keyCode, scanCode, modifiers);
            event.target = ui.rootElement;
            var claimed = UIEventDispatcher.dispatchAllChildren(event) && event.currentElement != null;
            var hasHandler = event.hasHandler;
            if (claimed) {
                var executeCommandEvent = createExecuteCommandEvent(command, keyCode, scanCode, modifiers);
                executeCommandEvent.target = event.currentElement;
                UIEventDispatcher.dispatchEvent(executeCommandEvent);
                hasHandler |= executeCommandEvent.hasHandler;
            }
            return taken ? claimed : hasHandler;
        }

        protected UIEvent createValidCommandEvent(String command, int keyCode, int scanCode, int modifiers) {
            var event = UIEvent.create(UIEvents.VALIDATE_COMMAND);
            event.hasBubblePhase = false;
            event.hasCapturePhase = false;
            event.keyCode = keyCode;
            event.scanCode = scanCode;
            event.modifiers = modifiers;
            event.command = command;
            return event;
        }

        protected UIEvent createExecuteCommandEvent(String command, int keyCode, int scanCode, int modifiers) {
            var event = UIEvent.create(UIEvents.EXECUTE_COMMAND);
            event.hasBubblePhase = true;
            event.hasCapturePhase = false;
            event.keyCode = keyCode;
            event.scanCode = scanCode;
            event.modifiers = modifiers;
            event.command = command;
            return event;
        }

        @Override
        public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
            inputCounter++;
            if (focusedElement != null) {
                var event = UIEvent.create(UIEvents.KEY_UP);
                event.keyCode = keyCode;
                event.scanCode = scanCode;
                event.modifiers = modifiers;
                event.target = focusedElement;
                UIEventDispatcher.dispatchEvent(event);
                return event.hasHandler;
            }
            return false;
        }

        @Override
        public boolean charTyped(char codePoint, int modifiers) {
            inputCounter++;
            if (focusedElement != null) {
                var event = UIEvent.create(UIEvents.CHAR_TYPED);
                event.codePoint = codePoint;
                event.modifiers = modifiers;
                event.hasCapturePhase = false;
                event.hasBubblePhase = false;
                event.target = focusedElement;
                UIEventDispatcher.dispatchEvent(event);
                return event.hasHandler;
            }
            return false;
        }

        private void triggerMouseEnter(UIElement element, double mouseX, double mouseY) {
            var event = UIEvent.create(UIEvents.MOUSE_ENTER);
            event.hasBubblePhase = false;
            event.x = (float) mouseX;
            event.y = (float) mouseY;
            event.target = element;
            UIEventDispatcher.dispatchEvent(event);
        }

        private void triggerMouseLeave(UIElement element, double mouseX, double mouseY) {
            var event = UIEvent.create(UIEvents.MOUSE_LEAVE);
            event.hasBubblePhase = false;
            event.x = (float) mouseX;
            event.y = (float) mouseY;
            event.target = element;
            UIEventDispatcher.dispatchEvent(event);
        }

        /// rendering
        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            render(guiGraphics, mouseX, mouseY, partialTick, UISurface.main());
        }

        /**
         * Renders a frame into {@code surface} rather than the game window.
         *
         * <p>The surface is both handed to the {@link GUIContext} — which needs it for the scissor
         * box and for sizing visual layers — and published as {@link UISurface#current()}, for the
         * draw code that only ever receives a {@code GuiGraphics} and so cannot be told directly.
         */
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, UISurface surface) {
            try (var ignored = UISurface.push(surface)) {
                renderFrame(guiGraphics, mouseX, mouseY, partialTick, surface);
            }
        }

        private void renderFrame(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, UISurface surface) {
            // update tick
            if (tickWhileRending && Minecraft.getInstance() instanceof MinecraftAccessor accessor) {
                var currentTick = accessor.ldlib2$getClientTickCount();
                if (currentTick != lastTick) {
                    tick();
                    lastTick = currentTick;
                }
            }
            // fix mouse for debugger
            if (isDebugMode() && mouseX == Integer.MAX_VALUE && mouseY == Integer.MAX_VALUE) {
                mouseX = DebugScreen.REAL_MOUSE_POS.x;
                mouseY = DebugScreen.REAL_MOUSE_POS.y;
            }
            animationEngine.updateFrame();

            // Before layout so tree changes made by a callback are laid out in this same frame.
            runFrameCallbacks();

            calculateStyleAndLayout();

            cleanTooltip();

            UIRenderProfiler.beginUIFrame();
            UIDrawBatcher.beginFrame();
            try {
                drawFrame(guiGraphics, mouseX, mouseY, partialTick, surface);
            } finally {
                try {
                    UIDrawBatcher.endFrame();
                } finally {
                    UIRenderProfiler.endUIFrame();
                }
            }
        }

        private void drawFrame(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, UISurface surface) {
            lastDrawPose = new Matrix4f(guiGraphics.pose().last().pose());
            var guiContext = GUIContext.of(ModularUI.this, guiGraphics, mouseX, mouseY, partialTick, surface);

            refreshHoveredElement(guiContext.localMouseX, guiContext.localMouseY);
            ui.rootElement.drawInBackground(guiContext);

            if (lastHoveredElement != null && tooltipTexts == null) {
                var element = lastHoveredElement;
                while (element != null) {
                    var hoverTooltips = element.collectHoverTooltips();
                    if (hoverTooltips != null) {
                        setHoverTooltip(hoverTooltips.tooltipTexts(),
                                Optional.ofNullable(hoverTooltips.tooltipStack()).orElse(ItemStack.EMPTY),
                                hoverTooltips.tooltipFont(),
                                hoverTooltips.tooltipComponent());
                        break;
                    }
                    element = element.getParent();
                }
            }

            guiContext.callPostRendering();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);

            // Above the UI's own content, below its tooltips - and drawn here, in the inspected UI's
            // frame, because the debugger showing these outlines may well be in a different window.
            if (debugMode && uiDebuggerCache != null) {
                // root-local mouse, the raw one is offset by the host when this UI is embedded
                uiDebuggerCache.renderHostOverlay(guiGraphics, (int) lastMouseX, (int) lastMouseY);
            }

            if (!drawTooltipsWhileCarrying && screen instanceof AbstractContainerScreen<?> containerScreen
                    && !containerScreen.getMenu().getCarried().isEmpty()) {
                return;
            }

            if (drawDrag && dragHandler.isDragging() && dragHandler.dragTexture != null) {
                dragHandler.dragTexture.draw(guiGraphics, lastMouseX, lastMouseY, lastMouseX + dragHandler.offsetX, lastMouseY + dragHandler.offsetY, dragHandler.width, dragHandler.height, partialTick);
            }

            if (drawTooltips && !dragHandler.isDragging() && tooltipTexts != null && !tooltipTexts.isEmpty()) {
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0, 0, 200);
                DrawerHelper.drawTooltip(guiGraphics, (int) lastMouseX, (int) lastMouseY, withRootFont(tooltipTexts), tooltipStack, tooltipComponent, tooltipFont == null ? LDLibFonts.font() : tooltipFont);
                guiGraphics.pose().popPose();
            }

            guiGraphics.flush();
        }

        public void renderUISpacing(UIElement element, GuiGraphics graphics) {
            var transform = element.getLocalToWorldPose();
            graphics.pose().pushPose();
            graphics.pose().setIdentity();
            graphics.pose().mulPose(transform);
            var posX = element.getPositionX();
            var posY = element.getPositionY();
            var sizeX = element.getSizeWidth();
            var sizeY = element.getSizeHeight();
            var marginTop = element.getMarginTop();
            var marginBottom = element.getMarginBottom();
            var marginLeft = element.getMarginLeft();
            var marginRight = element.getMarginRight();
            DrawerHelper.drawSolidRect(graphics, posX - marginLeft, posY - marginTop,
                    sizeX + marginLeft + marginRight, sizeY + marginTop + marginBottom, ColorPattern.T_ORANGE.color);
            DrawerHelper.drawSolidRect(graphics, posX, posY, sizeX, sizeY, 0x80ff0000);
            var paddingX = element.getPaddingX();
            var paddingY = element.getPaddingY();
            var paddingWidth = element.getPaddingWidth();
            var paddingHeight = element.getPaddingHeight();
            DrawerHelper.drawSolidRect(graphics, paddingX, paddingY, paddingWidth, paddingHeight, 0x8000ff00);
            var contentX = element.getContentX();
            var contentY = element.getContentY();
            var contentWidth = element.getContentWidth();
            var contentHeight = element.getContentHeight();
            DrawerHelper.drawSolidRect(graphics, contentX, contentY, contentWidth, contentHeight, 0x800000ff);
            graphics.pose().popPose();
        }

    }

}
