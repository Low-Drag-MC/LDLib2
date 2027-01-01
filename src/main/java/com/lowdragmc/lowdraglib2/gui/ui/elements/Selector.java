package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSetter;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.Popup;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.Style;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.DelegatingUIElementRenderer;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.gui.util.UISoundUtils;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.syncdata.annotation.SkipPersistedValue;
import com.lowdragmc.lowdraglib2.utils.XmlUtils;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import lombok.Getter;
import lombok.experimental.Accessors;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import org.jetbrains.annotations.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@Accessors(chain = true)
@KJSBindings
@LDLRegister(name = "selector", group = "basic", registry = "ldlib2:ui_element")
public class Selector<T> extends BindableUIElement<T> {
    /** From how many entries on they can be filtered. */
    private static final int FILTER_FROM = 12;

    @Configurable(name = "SelectorStyle")
    public class SelectorStyle extends Style {
        private static final Property<?>[] PROPERTIES = new Property[] {
                PropertyRegistry.FOCUS_OVERLAY,
                PropertyRegistry.MAX_ITEM,
                PropertyRegistry.VIEW_HEIGHT,
                PropertyRegistry.SHOW_OVERLAY,
                PropertyRegistry.CLOSE_AFTER_SELECT,
        };

        protected SelectorStyle() {
            super(Selector.this);
            setDefault(PropertyRegistry.FOCUS_OVERLAY, Sprites.RECT_RD_T_SOLID);
        }

        public static void init() {
            PropertyRegistry.MAX_ITEM.addListener(Selector.SelectorStyle::onPropertyChanged);
            PropertyRegistry.VIEW_HEIGHT.addListener(Selector.SelectorStyle::onPropertyChanged);
            PropertyRegistry.SHOW_OVERLAY.addListener(Selector.SelectorStyle::onPropertyChanged);
        }

        private static <T> void onPropertyChanged(UIElement element, Property<T> property, @Nullable T oldValue, @Nullable T newValue) {
            if (element instanceof Selector<?> selector) {
                selector.onSelectorStyleChanged();
            }
        }

        @Override
        protected Property<?>[] getProperties() {
            return PROPERTIES;
        }

        public IGuiTexture focusOverlay() {
            return getValueSave(PropertyRegistry.FOCUS_OVERLAY);
        }

        public SelectorStyle focusOverlay(IGuiTexture texture) {
            set(PropertyRegistry.FOCUS_OVERLAY, texture);
            return this;
        }

        public int maxItemCount() {
            return getValueSave(PropertyRegistry.MAX_ITEM);
        }

        public SelectorStyle maxItemCount(int maxItemCount) {
            set(PropertyRegistry.MAX_ITEM, maxItemCount);
            return this;
        }

        /** The most the list of more than {@link #maxItemCount()} entries is high; 0 for as much as there is room for. */
        public float scrollerViewHeight() {
            return getValueSave(PropertyRegistry.VIEW_HEIGHT);
        }

        public SelectorStyle scrollerViewHeight(float height) {
            set(PropertyRegistry.VIEW_HEIGHT, height);
            return this;
        }

        public boolean showOverlay() {
            return getValueSave(PropertyRegistry.SHOW_OVERLAY);
        }

        public SelectorStyle showOverlay(boolean showOverlay) {
            set(PropertyRegistry.SHOW_OVERLAY, showOverlay);
            return this;
        }

        public boolean closeAfterSelect() {
            return getValueSave(PropertyRegistry.CLOSE_AFTER_SELECT);
        }

        public SelectorStyle closeAfterSelect(boolean closeAfterSelect) {
            set(PropertyRegistry.CLOSE_AFTER_SELECT, closeAfterSelect);
            return this;
        }
    }

    public final UIElement display;
    public final UIElement preview;
    public final UIElement buttonIcon;
    public final UIElement dialog;
    /** Above the entries when there are many of them. */
    public final TextField filterField;
    public final UIElement listView;
    public final ScrollerView scrollerView;
    @Getter
    private final SelectorStyle selectorStyle = new SelectorStyle();
    @Getter
    private List<T> candidates = List.of();
    private UIElementProvider<T> candidateUIProvider = UIElementProvider.text(value -> Component.translatable(value == null ? "---" : value.toString()));
    @Getter
    @Nullable
    private T value = null;

    // editor support
    @Configurable(name = "EditorCandidates")
    private final List<String> editorCandidates = new ArrayList<>();
    @Configurable(name = "DefaultValue")
    private String defaultValue = "";

    // runtime
    protected final Map<T, Button> candidateButtons = new HashMap<>();
    // the anchor's on-screen position when the dialog was last positioned; used to close the dialog
    // if the selector moves (e.g. an ancestor ScrollerView scrolls) so it never lingers detached.
    private float dialogAnchorX, dialogAnchorY;
    private final Map<T, UIElement> candidateRows = new LinkedHashMap<>();
    /** Those that match what was typed. */
    private final List<UIElement> foundRows = new ArrayList<>();
    /** The entry Enter picks, moved by the arrow keys. */
    @Nullable
    private UIElement pointed;

    public Selector() {
        getLayout().height(14);
        getStyle().backgroundTexture(Sprites.RECT_RD_LIGHT);
        addEventListener(UIEvents.MOUSE_DOWN, this::onMouseDown);
        this.preview = new UIElement().layout(layout -> {
            layout.justifyContent(AlignContent.CENTER);
            layout.heightPercent(100);
            layout.flex(1);
        }).setOverflowVisible(false);

        this.buttonIcon = new UIElement();
        this.buttonIcon
                .layout(layout -> {
                    layout.width(14);
                    layout.height(14);
                    layout.marginLeft(2);
                })
                .style(style -> style.backgroundTexture(Icons.DOWN_ARROW_NO_BAR));
        this.display = new UIElement()
                .layout(layout -> {
                    layout.flexDirection(FlexDirection.ROW);
                    layout.alignItems(AlignItems.CENTER);
                    layout.paddingAll(2);
                    layout.paddingLeft(4);
                    layout.heightPercent(100);
                    layout.widthPercent(100);
                })
                .addChildren(preview, buttonIcon);

        this.filterField = new TextField();
        this.filterField.textFieldStyle(style -> style.placeholder(Component.translatable("ldlib.gui.selector.filter")));
        this.filterField.layout(layout -> layout.height(14).marginAll(2).marginBottom(0));
        this.filterField.setTextResponder(this::filter);
        this.filterField.setDisplay(false);

        this.dialog = new UIElement();
        this.dialog
                .layout(layout -> {
                    layout.heightAuto();
                    layout.positionType(TaffyPosition.ABSOLUTE);
                })
                .addChildren(filterField, listView = new UIElement().layout(layout -> layout.paddingAll(2)), scrollerView = new ScrollerView())
                .style(style -> style.zIndex(1).backgroundTexture(Sprites.RECT_DARK))
                .addEventListener(UIEvents.LAYOUT_CHANGED, e -> this.updateDialogPosition())
                .addEventListener(UIEvents.KEY_DOWN, this::onDialogKeyDown)
                .stopInteractionEventsPropagation();

        Popup.of(dialog, this::hide).toggledBy(this);

        scrollerView.verticalScroller.headButton.setDisplay(false);
        scrollerView.verticalScroller.tailButton.setDisplay(false);
        scrollerView.horizontalScroller.headButton.setDisplay(false);
        scrollerView.horizontalScroller.tailButton.setDisplay(false);
        scrollerView.viewPort.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        scrollerView.viewPort.layout(layout -> layout.paddingAll(2));
        scrollerView.layout(layout -> layout.setFlexGrow(1));
        scrollerView.setDisplay(false);
        scrollerView.viewContainer.addEventListener(UIEvents.LAYOUT_CHANGED, this::onScrollViewLayoutChanged);
        addChildren(display);

        this.dialog.addClass("__selector_dialog__");
        this.preview.addClass("__selector_preview__");
        this.buttonIcon.addClass("__selector_button-icon__");
        this.listView.addClass("__selector_list-view__");
        this.scrollerView.addClass("__selector_scroller-view__");
        this.filterField.addClass("__selector_filter__");

        internalSetup();
        this.dialog.markAsInternal();
    }

    public Selector<T> setCandidates(List<T> candidates) {
        this.candidates = candidates;
        setupDialog();
        return this;
    }

    public Selector<T> setCandidateUIProvider(UIElementProvider<T> candidateUIProvider) {
        this.candidateUIProvider = candidateUIProvider;
        setupDialog();
        return this;
    }

    private void setupDialog() {
        candidateButtons.clear();
        candidateRows.clear();
        pointed = null;
        filterField.setDisplay(isFiltered());
        listView.clearAllChildren();
        scrollerView.clearAllScrollViewChildren();
        if (candidates.size() <= selectorStyle.maxItemCount()) {
            // list view
            scrollerView.setDisplay(false);
            listView.setDisplay(true);
            for (T candidate : candidates) {
                listView.addChild(createItemUI(candidate));
            }
        } else {
            // scroller view
            listView.setDisplay(false);
            scrollerView.setDisplay(true);
            for (T candidate : candidates) {
                scrollerView.addScrollViewChild(createItemUI(candidate));
            }
            fitScrollerView();
        }
        filter(filterField.getText());
        setSelected(this.value, false, true);
    }

    private UIElement createItemUI(T candidate) {
        var candidateUI = new UIElement().layout(layout -> layout.widthPercent(100));
        var overlayButton = new Button();
        overlayButton.buttonStyle(style -> style.baseTexture(IGuiTexture.EMPTY)
                        .hoverTexture(selectorStyle.showOverlay() ? ColorPattern.T_GRAY.rectTexture() : IGuiTexture.EMPTY)
                        .pressedTexture(selectorStyle.showOverlay() ? ColorPattern.T_GRAY.rectTexture() : IGuiTexture.EMPTY))
                .setOnClick(e -> {
                    setSelected(candidate);
                    if (selectorStyle.closeAfterSelect()) {
                        hide();
                    }
                })
                .noText()
                .layout(layout -> {
                    layout.positionType(TaffyPosition.ABSOLUTE);
                    layout.heightPercent(100);
                    layout.widthPercent(100);
                })
                .setId("selector#overlayButton");
        candidateUI.addChild(candidateUIProvider.apply(candidate).addChild(overlayButton));
        candidateButtons.put(candidate, overlayButton);
        candidateRows.put(candidate, candidateUI);
        return candidateUI;
    }

    /** As high as its entries, as far as there is room. */
    private void fitScrollerView() {
        if (!scrollerView.isDisplayed()) return;
        // the field above the list would go up and down with every letter typed
        if (!filterField.getText().isEmpty() && dialog.getPositionY() < getPositionY()) return;
        var given = selectorStyle.scrollerViewHeight();
        var room = getModularUI() == null ? 120 : Popup.roomBeside(this) - (isFiltered() ? 16 : 0);
        var content = scrollerView.getContainerHeight();
        var height = given > 0 ? Math.min(given, room) : Math.min(room, content > 0 ? content + 4 : candidates.size() * 11 + 4);
        scrollerView.layout(layout -> layout.height(Math.max(height, 20)));
    }

    private void filter(String text) {
        boolean all = text.isBlank();
        var words = text.toLowerCase(Locale.ROOT).trim().split("\\s+");
        point(null);
        foundRows.clear();
        candidateRows.forEach((candidate, row) -> {
            boolean found = all || matches((textOf(row) + " " + candidate).toLowerCase(Locale.ROOT), words);
            row.setDisplay(found);
            if (found) foundRows.add(row);
        });
        if (!all) step(1);
        fitScrollerView();
    }

    private static boolean matches(String shown, String[] words) {
        return Arrays.stream(words).allMatch(shown::contains);
    }

    private static String textOf(UIElement element) {
        var text = new StringBuilder();
        element.selfAndAllChildren().forEach(child -> {
            if (child instanceof TextElement label) text.append(label.getText().getString()).append(' ');
        });
        return text.toString();
    }

    private void point(@Nullable UIElement row) {
        if (pointed != null) pointed.style(style -> style.overlayTexture(IGuiTexture.EMPTY));
        pointed = row;
        if (row == null) return;
        row.style(style -> style.overlayTexture(ColorPattern.T_GRAY.rectTexture()));
        if (scrollerView.isDisplayed()) scrollerView.scrollToChild(row);
    }

    private void step(int by) {
        if (foundRows.isEmpty()) return;
        var at = foundRows.indexOf(pointed == null ? candidateRows.get(value) : pointed);
        point(foundRows.get(at < 0 ? (by > 0 ? 0 : foundRows.size() - 1) : Math.floorMod(at + by, foundRows.size())));
    }

    protected void onDialogKeyDown(UIEvent event) {
        switch (event.keyCode) {
            case GLFW.GLFW_KEY_UP -> step(-1);
            case GLFW.GLFW_KEY_DOWN -> step(1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (pointed == null) return;
                for (var entry : candidateRows.entrySet()) {
                    if (entry.getValue() != pointed) continue;
                    setSelected(entry.getKey());
                    if (selectorStyle.closeAfterSelect()) hide();
                    break;
                }
            }
            default -> {
                return;
            }
        }
        event.stopPropagation();
    }

    public Selector<T> setSelected(T value) {
        return setSelected(value, true);
    }

    public Selector<T> setSelected(T value, boolean notify) {
        return setSelected(value, notify, false);
    }

    private Selector<T> setSelected(@Nullable T value, boolean notify, boolean force) {
        if (!force && this.value == value) return this;
        return setValue(value, notify);
    }

    @Override
    public Selector<T> setValue(@Nullable T value, boolean notify) {
        // update overlay button style
        var currentValue = candidateButtons.get(this.value);
        if (currentValue != null) {
            currentValue.buttonStyle(style -> style.baseTexture(IGuiTexture.EMPTY));
        }
        this.value = value;
        var button = candidateButtons.get(value);
        if (button != null) {
            button.buttonStyle(style -> style.baseTexture(selectorStyle.showOverlay() ? ColorPattern.T_GRAY.rectTexture() : IGuiTexture.EMPTY));
        }
        // update preview
        this.preview.clearAllChildren();
        var candidateUI = candidateUIProvider.apply(value);
        Style.defaultPipeline(candidateUI.getLayout(), layout -> layout.maxWidthPercent(100));
        this.preview.addChild(candidateUI);

        // notify
        if (notify) {
            notifyListeners();
        }
        return this;
    }

    public Selector<T> setOnValueChanged(Consumer<T> onValueChanged) {
        registerValueListener(onValueChanged);
        return this;
    }

    ///  events
    protected void onMouseDown(UIEvent event) {
        if (event.button == 0 && isActiveInHierarchy()) {
            if (isOpen()) {
                hide();
            } else {
                show();
            }
            UISoundUtils.playButtonClickSound();
        }
    }

    protected void onScrollViewLayoutChanged(UIEvent event) {
        fitScrollerView();
    }

    public Selector<T> selectorStyle(Consumer<SelectorStyle> style) {
        style.accept(getSelectorStyle());
        return this;
    }

    protected void onSelectorStyleChanged() {
        setupDialog();
    }

    /// Logic
    private boolean isFiltered() {
        return candidates.size() >= FILTER_FROM;
    }

    public boolean isOpen() {
        return this.dialog.getParent() != null;
    }

    protected void updateDialogPosition() {
        var mui = getModularUI();
        if (mui != null) {
            Popup.dropDown(dialog, this, isFiltered() ? 80 : 50);
            this.dialogAnchorX = getPositionX();
            this.dialogAnchorY = getPositionY();
        }
    }

    @Override
    public void screenTick() {
        super.screenTick();
        // Close the dropdown if the selector moved on screen since it was opened (e.g. an ancestor
        // ScrollerView scrolled). The dialog is anchored to root and isn't clipped by the scroller, so
        // rather than let it float detached we dismiss it - matching native <select> / Menu behavior.
        // Scrolling inside the dropdown's own list does not move the selector, so it stays open then.
        if (isOpen() && (Math.abs(getPositionX() - dialogAnchorX) > 0.5f || Math.abs(getPositionY() - dialogAnchorY) > 0.5f)) {
            hide();
        }
    }

    public void show() {
        if (this.isOpen()) {
            return;
        }
        var mui = getModularUI();
        if (mui != null) {
            var root = mui.ui.rootElement;
            filterField.setText("", false);
            filter("");
            root.addChild(dialog);
            fitScrollerView();
            this.updateDialogPosition();
            (isFiltered() ? filterField : dialog).focus();
            if (scrollerView.isDisplayed()) scrollerView.scrollToChildDelayed(candidateRows.get(value));
        }
    }

    public void hide() {
        var parent = this.dialog.getParent();
        if (parent != null) {
            point(null);
            parent.removeChild(this.dialog);
        }
    }

    /// Editor + Xml
    @Override
    public void beforeDeserialize() {
        super.beforeDeserialize();
        this.editorCandidates.clear();
        this.defaultValue = "";
    }

    @SkipPersistedValue(field = "editorCandidates")
    private boolean skipEditorCandidates(List<String> editorCandidates) {
        return editorCandidates.isEmpty();
    }

    @SkipPersistedValue(field = "defaultValue")
    private boolean skipDefaultValue(String defaultValue) {
        return defaultValue.isEmpty();
    }

    @Override
    public void afterDeserialize() {
        super.afterDeserialize();
        if (!editorCandidates.isEmpty()) {
            setCandidates((List) editorCandidates);
        }
        if (!defaultValue.isEmpty()) {
            setValue((T) defaultValue, false);
        }
    }

    @ConfigSetter(field = "defaultValue")
    private void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
        setValue((T) defaultValue, false);
    }

    @Override
    public void loadXml(Element element) {
        super.loadXml(element);
        // candidates
        var nodes = element.getChildNodes();
        var candidates = new ArrayList<String>();
        for (int i = 0; i < nodes.getLength(); i++) {
            var node = nodes.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && node instanceof Element childElement &&
                    childElement.getTagName().equals("candidate")) {
                candidates.add(XmlUtils.getContent(childElement, true));
            }
        }
        if (!candidates.isEmpty()) {
            setCandidates((List)candidates);
        }
        // default value
        if (element.hasAttribute("default-value")) {
            setDefaultValue(element.getAttribute("default-value"));
        }
    }

    @LDLRegisterClient(name = "selector", registry = "ldlib2:ui_element_renderer")
    public static final class SelectorRenderer extends DelegatingUIElementRenderer<Selector<?>, SelectorRenderer> {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Class<Selector<?>> type() {
            return (Class<Selector<?>>) (Class) Selector.class;
        }

        @Override
        public void drawBackgroundOverlay(Selector<?> selector, IGUIContext context) {
            if (!(context instanceof GUIContext guiContext)) {
                drawParentBackgroundOverlay(selector, context);
                return;
            }
            if (selector.isSelfOrChildHover() || selector.isFocused()) {
                guiContext.drawTexture(selector.getSelectorStyle().focusOverlay(),
                        selector.getPositionX(), selector.getPositionY(),
                        selector.getSizeWidth(), selector.getSizeHeight());
            }
            drawParentBackgroundOverlay(selector, context);
        }
    }
}
