package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.google.common.util.concurrent.Runnables;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.Popup;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.Style;
import com.lowdragmc.lowdraglib2.gui.ui.style.LayoutStyle;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.gui.util.ITreeNode;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.util.Mth;
import org.appliedenergistics.yoga.*;

import javax.annotation.Nonnull;
import org.jetbrains.annotations.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@Accessors(chain = true)
@KJSBindings
public class Menu<K, T> extends UIElement {
    private static final float ARROW = 8, GAP = 2;

    @Configurable(name = "MenuStyle")
    public class MenuStyle extends Style {
        private static final Property<?>[] PROPERTIES = new Property[] {
                PropertyRegistry.NODE_BACKGROUND,
                PropertyRegistry.LEAF_BACKGROUND,
                PropertyRegistry.NODE_HOVER_BACKGROUND,
                PropertyRegistry.LEAF_HOVER_BACKGROUND,
                PropertyRegistry.ARROW,
        };

        public MenuStyle() {
            super(Menu.this);
        }

        @Override
        protected Property<?>[] getProperties() {
            return PROPERTIES;
        }

        public IGuiTexture nodeTexture() {
            return getValueSave(PropertyRegistry.NODE_BACKGROUND);
        }

        public MenuStyle nodeTexture(IGuiTexture texture) {
            set(PropertyRegistry.NODE_BACKGROUND, texture);
            return this;
        }

        public IGuiTexture leafTexture() {
            return getValueSave(PropertyRegistry.LEAF_BACKGROUND);
        }

        public MenuStyle leafTexture(IGuiTexture texture) {
            set(PropertyRegistry.LEAF_BACKGROUND, texture);
            return this;
        }

        public IGuiTexture nodeHoverTexture() {
            return getValueSave(PropertyRegistry.NODE_HOVER_BACKGROUND);
        }

        public MenuStyle nodeHoverTexture(IGuiTexture texture) {
            set(PropertyRegistry.NODE_HOVER_BACKGROUND, texture);
            return this;
        }

        public IGuiTexture leafHoverTexture() {
            return getValueSave(PropertyRegistry.LEAF_HOVER_BACKGROUND);
        }

        public MenuStyle leafHoverTexture(IGuiTexture texture) {
            set(PropertyRegistry.LEAF_HOVER_BACKGROUND, texture);
            return this;
        }

        public IGuiTexture arrowIcon() {
            return getValueSave(PropertyRegistry.ARROW);
        }

        public MenuStyle arrowIcon(IGuiTexture texture) {
            set(PropertyRegistry.ARROW, texture);
            return this;
        }
    }
    public final ITreeNode<K, T> root;
    @Getter
    private final MenuStyle menuStyle = new MenuStyle();
    @Nonnull
    protected UIElementProvider<K> uiProvider;
    @Setter @Nullable
    protected Consumer<ITreeNode<K, T>> onNodeClicked;
    @Setter
    protected boolean autoClose = true;
    /**
     * Whether picking a leaf closes the menu. Turn it off for a menu whose entries toggle something, so
     * several can be ticked in one go; it still closes when it loses focus.
     */
    @Setter
    protected boolean closeOnClick = true;
    @Getter
    protected final Map<ITreeNode<K, T>, UIElement> nodeUIs = new LinkedHashMap<>();
    @Setter
    protected Function<ITreeNode<K, T>, IGuiTexture> textureProvider = node -> DynamicTexture.of(() -> node.isLeaf() ? menuStyle.leafTexture() : menuStyle.nodeTexture());
    @Setter
    protected Function<ITreeNode<K, T>, IGuiTexture> hoverTextureProvider = node -> DynamicTexture.of(() -> node.isLeaf() ? menuStyle.leafHoverTexture() : menuStyle.nodeHoverTexture());
    @Setter
    protected Runnable onClose = Runnables.doNothing();
    // runtime
    @Nullable
    protected Menu<K, T> parentMenu;
    @Nullable
    protected ITreeNode<K, T> openedNode;
    @Nullable
    protected Menu<K, T> opened;
    private boolean closing;
    private boolean openedLeft;
    /** Shown when there are more entries than fit on the screen, which then scroll one by one. */
    private final UIElement up = arrow(Icons.UP_ARROW_NO_BAR, -1), down = arrow(Icons.DOWN_ARROW_NO_BAR, 1);
    /** How high each entry is, once all of them have been laid out. */
    private float @Nullable [] heights;
    private int first, shown;
    private int arrowTicks;

    public Menu(ITreeNode<K, T> root) {
        this(root, (key) -> new TextElement().setText(key.toString()));
    }

    public Menu(ITreeNode<K, T> root, UIElementProvider<K> uiProvider) {
        this.root = root;
        this.uiProvider = uiProvider;

        getLayout().paddingAll(2);
        getLayout().gapAll(2);
        getLayout().positionType(TaffyPosition.ABSOLUTE);
        getLayout().minWidth(120);
        getStyle().backgroundTexture(Sprites.RECT_SOLID);
        getStyle().zIndex(100);
        setFocusable(true);
        addEventListener(UIEvents.BLUR, this::onBlur, true);
        addEventListener(UIEvents.MOUSE_WHEEL, e -> {
            if (scrollEntries(e.deltaY > 0 ? -1 : 1)) e.stopPropagation();
        });
        Popup.tracked(this, this::close, () -> autoClose);

        initMenu();
        internalSetup();
    }

    @Override
    public String name() {
        return "menu";
    }

    /** This menu or one it opened from is closing, so a submenu must not take focus back on blur. */
    private boolean isClosing() {
        for (var menu = this; menu != null; menu = menu.parentMenu) {
            if (menu.closing) return true;
        }
        return false;
    }

    protected void onBlur(UIEvent event) {
        if (isClosing()) return;
        if (event.relatedTarget != null && this.isAncestorOf(event.relatedTarget)) { // focus on children
            return;
        }

        if (event.target == this) { // lose focus
            if (isSelfOrChildHover() && event.relatedTarget == null) {
                focus();
            } else {
                if (parentMenu != null && getParent() != null && getParent().isSelfOrChildHover()) {
                    focus();
                } else if(autoClose) {
                    close();
                }
            }
        } else { // child lose focus
            if (event.relatedTarget == null && isSelfOrChildHover()) {
                focus();
            } else {
                if(autoClose) {
                    close();
                }
            }
        }
    }

    @Override
    protected void onLayoutChanged() {
        super.onLayoutChanged();
        var mui = getModularUI();
        if (mui != null) {
            fitEntries(mui.getScreenHeight());
            // if outside the screen, move it back to the screen
            var screenWidth = mui.getScreenWidth();
            var screenHeight = mui.getScreenHeight();
            var x = getPositionX();
            var y = getPositionY();
            var width = getSizeWidth();
            var height = getSizeHeight();
            // check head out of screen
            if (y < 0) {
                move(layout -> layout.top(getLayoutY() - y));
            } else if (y + height > screenHeight) {
                move(layout -> layout.top(getLayoutY() + Math.max(-y, screenHeight - (y + height))));
            }
            if (parentMenu != null && getParent() != null) {
                // to the side the menu it opened from went to, unless there is only room on the other
                var entry = getParent();
                var left = entry.getPositionX();
                var right = screenWidth - left - entry.getSizeWidth();
                openedLeft = parentMenu.openedLeft ? left >= width || left > right : right < width && left > right;
                move(layout -> layout.left(openedLeft ? Math.max(-width, -left)
                        : Math.min(entry.getSizeWidth(), screenWidth - width - left)));
            } else if (x < 0) {
                move(layout -> layout.left(getLayoutX() - x));
            } else if (x + width > screenWidth) {
                move(layout -> layout.left(getLayoutX() + Math.max(-x, screenWidth - (x + width))));
            }
        }
    }

    /** Whoever opens a menu may have pinned it to the mouse, which must not hold it outside of the screen. */
    private void move(Consumer<LayoutStyle> by) {
        Style.importantPipeline(getLayout(), by);
    }

    private UIElement arrow(IGuiTexture icon, int by) {
        var arrow = new UIElement().layout(layout -> {
            layout.height(ARROW);
            layout.alignItems(AlignItems.CENTER);
        }).addChild(new UIElement().layout(layout -> layout.width(ARROW).height(ARROW)).style(style -> style.backgroundTexture(icon)));
        arrow.addEventListener(UIEvents.TICK, e -> {
            if (arrow.isSelfOrChildHover() && ++arrowTicks % 3 == 0) scrollEntries(by);
        });
        arrow.addClass("__menu_scroll-arrow__").setDisplay(false);
        return arrow;
    }

    private void fitEntries(float screenHeight) {
        var entries = List.copyOf(nodeUIs.values());
        if (heights == null) {
            if (entries.isEmpty() || getSizeHeight() <= screenHeight) return;
            var measured = new float[entries.size()];
            for (int i = 0; i < measured.length; i++) {
                measured[i] = entries.get(i).getSizeHeight() + GAP;
            }
            heights = measured;
        }
        var room = screenHeight - 2 * (ARROW + GAP) - 4;
        shown = fitting(0, 1, room);
        if (shown == entries.size()) {
            first = 0;
        } else {
            first = Math.min(first, entries.size() - fitting(entries.size() - 1, -1, room));
            shown = fitting(first, 1, room);
        }
        boolean scrolls = shown < entries.size();
        if (scrolls && up.getParent() == null) {
            addChildAt(up, 0);
            addChild(down);
        }
        up.setDisplay(scrolls);
        down.setDisplay(scrolls);
        up.setVisible(first > 0);
        down.setVisible(first + shown < entries.size());
        for (int i = 0; i < entries.size(); i++) {
            entries.get(i).setDisplay(i >= first && i < first + shown);
        }
    }

    private int fitting(int from, int step, float room) {
        int count = 0;
        for (int i = from; i >= 0 && i < heights.length && (room -= heights[i]) >= 0; i += step) count++;
        return Math.max(1, count);
    }

    /** @return whether there are more entries than are shown */
    private boolean scrollEntries(int by) {
        var mui = getModularUI();
        if (mui == null || heights == null || shown >= heights.length) return false;
        var to = Mth.clamp(first + by, 0, heights.length - 1);
        if (to != first) {
            if (opened != null) {
                opened.close();
                opened = null;
                openedNode = null;
                focus();
            }
            first = to;
            fitEntries(mui.getScreenHeight());
        }
        return true;
    }

    @Override
    protected void onAdded() {
        var mui = getModularUI();
        if (mui != null) {
            mui.requestFocus(this);
        }
    }

    public Menu<K, T> setUiProvider(UIElementProvider<K> uiProvider) {
        this.uiProvider = uiProvider;
        clearAllChildren();
        nodeUIs.clear();
        heights = null;
        initMenu();
        return this;
    }

    public Menu<K, T> menuStyle(Consumer<MenuStyle> menuStyle) {
        menuStyle.accept(this.menuStyle);
        return this;
    }

    public void close(){
        if (closing) return;
        closing = true;
        try {
            var entry = this.getParent();
            if (entry != null) {
                entry.removeChild(this);
                // the entry of the menu this one opened from, lifted while it was open
                if (parentMenu != null) entry.style(style -> style.zIndex(0));
            }
            onClose.run();
        } finally {
            closing = false;
        }
    }

    /**
     * Whether an entry can be picked. One that cannot is still shown — dimmed, not lit up under the
     * mouse, and a click on it does nothing and leaves the menu open: Unity's {@code AddDisabledItem},
     * for an entry whose absence would hide that the thing exists ({@link TreeBuilder.Menu#disabledLeaf}).
     */
    protected boolean isEnabled(ITreeNode<K, T> node) {
        return node.getContent() != TreeBuilder.Menu.DISABLED;
    }

    protected void initMenu() {
        if (!root.isLeaf()) {
            for (var child : root.getChildren()) {
                var enabled = isEnabled(child);
                var container = new UIElement().layout(layout -> {
                    layout.flexDirection(FlexDirection.ROW);
                    layout.alignItems(AlignItems.CENTER);
                }).style(style -> style.backgroundTexture(textureProvider.apply(child)))
                        // grow rather than flex: a zero basis keeps the menu from widening to its entries
                        .addChild(new UIElement().layout(layout -> {
                            layout.flexGrow(1);
                        }).addChild(uiProvider.apply(child.getKey())))
                        .addEventListener(UIEvents.MOUSE_DOWN, e -> {
                            if (e.button == 0 && enabled) {
                                if (child.isLeaf()) {
                                    if (onNodeClicked != null) {
                                        onNodeClicked.accept(child);
                                    }
                                    if (autoClose && closeOnClick) {
                                        close();
                                    }
                                }
                            }
                        }).addEventListener(UIEvents.MOUSE_ENTER, e -> {
                            if (enabled) {
                                e.currentElement.style(style -> style.backgroundTexture(hoverTextureProvider.apply(child)));
                            }
                            if (!child.isLeaf()) { // open a new menu
                                if (opened != null) {
                                    if (openedNode == child) return;
                                    opened.close();
                                }
                                openedNode = child;
                                opened = new Menu<>(child, uiProvider);
                                opened.parentMenu = this;
                                opened.setAutoClose(autoClose);
                                opened.setCloseOnClick(closeOnClick);
                                opened.getMenuStyle().copyFrom(menuStyle);
                                opened.setTextureProvider(textureProvider);
                                opened.setHoverTextureProvider(hoverTextureProvider);
                                opened.getStyle().copyFrom(this.getStyle());
                                opened.getLayout().alignSelf(AlignItems.FLEX_START);
                                opened.getLayout().left(e.currentElement.getSizeWidth());
                                opened.setOnNodeClicked(node -> {
                                    if (onNodeClicked != null) {
                                        onNodeClicked.accept(node);
                                    }
                                    if (autoClose && closeOnClick){
                                        close();
                                    }
                                });
                                // A submenu is a child of its entry, and siblings paint in order: the entries
                                // below would paint over it where it overlaps this menu, e.g. flipped left at the
                                // screen edge. Lifted, the entry paints after them; close() puts it back.
                                e.currentElement.style(style -> style.zIndex(1));
                                e.currentElement.addChild(opened);
                            } else {
                                if (opened != null) {
                                    opened.close();
                                    openedNode = null;
                                    focus();
                                }
                            }
                        }, true)
                        .addEventListener(UIEvents.MOUSE_LEAVE, e -> {
                            e.currentElement.style(style -> style.backgroundTexture(textureProvider.apply(child)));
                        }, true);
                if (!enabled) {
                    container.addClass("__menu_disabled-node__");
                    greyText(container);
                }
                if (child.isLeaf()) {
                    container.addClass("__menu_leaf-node__");
                } else {
                    container.addClass("__menu_branch-node__");
                    container.addChild(new UIElement().layout(layout -> {
                        layout.width(8);
                        layout.height(8);
                        layout.marginHorizontal(2);
                    }).style(style -> style.backgroundTexture(DynamicTexture.of(menuStyle::arrowIcon))));
                }
                nodeUIs.put(child, container);
                addChild(container);
            }
        }
    }

    /** Dims an entry through its text colour — drawn at an opacity, the entry came out blank. */
    private static void greyText(UIElement element) {
        if (element instanceof TextElement text) {
            text.textStyle(style -> style.textColor(ColorPattern.GRAY.color));
        }
        for (var child : element.getChildren()) {
            greyText(child);
        }
    }

}
