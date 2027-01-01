package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEvent;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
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
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.utils.search.IResultHandler;
import com.lowdragmc.lowdraglib2.utils.search.ISearch;
import com.lowdragmc.lowdraglib2.utils.search.SearchEngine;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.TaffyPosition;
import lombok.Getter;
import lombok.experimental.Accessors;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;
import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import javax.annotation.ParametersAreNonnullByDefault;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@Accessors(chain = true)
@KJSBindings
@LDLRegister(name = "search-component", group = "basic", registry = "ldlib2:ui_element")
public class SearchComponent<T> extends BindableUIElement<T> {
    @Configurable(name = "SearchStyle")
    public class SearchStyle extends Style {
        private static final Property<?>[] PROPERTIES = new Property[] {
                PropertyRegistry.FOCUS_OVERLAY,
                PropertyRegistry.MAX_ITEM,
                PropertyRegistry.VIEW_HEIGHT,
                PropertyRegistry.SHOW_OVERLAY,
                PropertyRegistry.CLOSE_AFTER_SELECT,
        };

        protected SearchStyle() {
            super(SearchComponent.this);
            setDefault(PropertyRegistry.FOCUS_OVERLAY, Sprites.RECT_RD_T_SOLID);
        }

        public static void init() {
            PropertyRegistry.MAX_ITEM.addListener(SearchComponent.SearchStyle::onPropertyChanged);
            PropertyRegistry.VIEW_HEIGHT.addListener(SearchComponent.SearchStyle::onPropertyChanged);
            PropertyRegistry.SHOW_OVERLAY.addListener(SearchComponent.SearchStyle::onPropertyChanged);
        }

        private static <T> void onPropertyChanged(UIElement element, Property<T> property, @Nullable T oldValue, @Nullable T newValue) {
            if (element instanceof SearchComponent<?> searchComponent) {
                searchComponent.onSearchStyleChanged();
            }
        }

        @Override
        protected Property<?>[] getProperties() {
            return PROPERTIES;
        }

        public IGuiTexture focusOverlay() {
            return getValueSave(PropertyRegistry.FOCUS_OVERLAY);
        }

        public SearchStyle focusOverlay(IGuiTexture texture) {
            set(PropertyRegistry.FOCUS_OVERLAY, texture);
            return this;
        }

        public int maxItemCount() {
            return getValueSave(PropertyRegistry.MAX_ITEM);
        }

        public SearchStyle maxItemCount(int maxItemCount) {
            set(PropertyRegistry.MAX_ITEM, maxItemCount);
            return this;
        }

        public float scrollerViewHeight() {
            return getValueSave(PropertyRegistry.VIEW_HEIGHT);
        }

        public SearchStyle scrollerViewHeight(float height) {
            set(PropertyRegistry.VIEW_HEIGHT, height);
            return this;
        }

        public boolean showOverlay() {
            return getValueSave(PropertyRegistry.SHOW_OVERLAY);
        }

        public SearchStyle showOverlay(boolean showOverlay) {
            set(PropertyRegistry.SHOW_OVERLAY, showOverlay);
            return this;
        }

        public boolean closeAfterSelect() {
            return getValueSave(PropertyRegistry.CLOSE_AFTER_SELECT);
        }

        public SearchStyle closeAfterSelect(boolean closeAfterSelect) {
            set(PropertyRegistry.CLOSE_AFTER_SELECT, closeAfterSelect);
            return this;
        }
    }

    public final TextField textField;
    public final UIElement preview;
    public final UIElement dialog;
    public final UIElement listView;
    public final VirtualScrollerView<T> scrollerView;
    @Getter
    private final SearchStyle searchStyle = new SearchStyle();
    private UIElementProvider<T> candidateUIProvider = UIElementProvider.text(value -> value == null ?
            Component.translatable("text_field.empty").withColor(ColorPattern.LIGHT_GRAY.color) :
            Component.translatable(value.toString()));
    @Getter
    private ISearchUI<T> searchUI = ISearchUI.empty();
    @Getter
    @Nullable
    private T value = null;
    @Getter
    private boolean searchOnServer;
    // editor support

    // runtime
    private SearchEngine<T> searchEngine;
    private final ConcurrentLinkedQueue<T> candidates = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean isCandidatesDirty = new AtomicBoolean(false);
    protected final Map<T, Button> candidateButtons = new HashMap<>();
    private List<T> shown = List.of();
    /** The one of {@link #shown} that Enter takes, the best once something was typed. */
    private int marked = -1;
    /** Enter came while the search was still at it. */
    private boolean confirms;
    @Nullable
    protected RPCEmitter searchEvent;
    private int delayedHideGeneration;
    private final Popup popup;
    // the anchor's on-screen position when the dialog was last positioned; used to close the dialog
    // if the component moves (e.g. an ancestor ScrollerView scrolls) so it never lingers detached.
    private float dialogAnchorX, dialogAnchorY;

    public SearchComponent(ISearchUI<T> searchUI) {
        this();
        setSearchUI(searchUI);
    }

    public SearchComponent() {
        getLayout().height(14);
        getStyle().backgroundTexture(Sprites.RECT_RD_SOLID);
        addEventListener(UIEvents.MOUSE_DOWN, this::onMouseDown);

        this.textField = new TextField();
        this.dialog = new UIElement();
        this.preview = new UIElement().layout(layout -> {
            layout.justifyContent(AlignContent.CENTER);
            layout.heightPercent(100);
            layout.flex(1);
            layout.paddingAll(2);
        }).setOverflowVisible(false);

        this.textField.addClass("__search-component_text-field__");
        this.dialog.addClass("__search-component_dialog__");
        this.preview.addClass("__search-component_preview__");

        textField.layout(layout -> {
            layout.heightPercent(100);
            layout.flex(1);
        });
        textField.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        textField.textFieldStyle(textFieldStyle -> textFieldStyle.focusOverlay(IGuiTexture.EMPTY));
        textField.setDisplay(false);
        textField.addEventListener(UIEvents.FOCUS, event -> show());
        textField.addEventListener(UIEvents.BLUR, event -> {
            if (shouldKeepDialogOpenOnTextFieldBlur(event)) return;
            hide();
        });
        textField.setTextResponder(this::onSearchWordChanged);
        textField.addEventListener(UIEvents.KEY_DOWN, this::onKeyDown);

        this.dialog
                .setId("selector#dialog")
                .layout(layout -> {
                    layout.heightAuto();
                    layout.positionType(TaffyPosition.ABSOLUTE);
                })
                .addChildren(listView = new UIElement().layout(layout -> layout.paddingAll(2)), scrollerView = new VirtualScrollerView<>())
                .style(style -> style.zIndex(1).backgroundTexture(Sprites.RECT_DARK))
                .addEventListener(UIEvents.LAYOUT_CHANGED, e -> this.updateDialogPosition())
                .stopInteractionEventsPropagation();

        popup = Popup.tracked(textField, this::hide, () -> true).with(dialog);
        listView.addClass("__search-component_list-view__");
        scrollerView.addClass("__search-component_scroller-view__");

        scrollerView.verticalScroller.headButton.setDisplay(false);
        scrollerView.verticalScroller.tailButton.setDisplay(false);
        scrollerView.horizontalScroller.headButton.setDisplay(false);
        scrollerView.horizontalScroller.tailButton.setDisplay(false);
        scrollerView.viewPort.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        scrollerView.viewPort.layout(layout -> layout.paddingAll(2));
        scrollerView.layout(layout -> layout.setFlexGrow(1));
        scrollerView.setItemUIProvider(this::createItemUI);
        scrollerView.setBeforeMountItems(candidateButtons::clear);
        scrollerView.setDisplay(false);
        scrollerView.viewContainer.addEventListener(UIEvents.LAYOUT_CHANGED, this::onScrollViewLayoutChanged);
        addChildren(preview, textField);

        searchEngine = new SearchEngine<>(searchUI, this::onResultFound);
        internalSetup();
        dialog.markAsInternal();
    }

    @Override
    protected void onRemoved() {
        hide();
        super.onRemoved();
    }

    protected void onMouseDown(UIEvent event) {
        if (event.button == 0 && isActiveInHierarchy()) {
            textField.focus();
        }
    }

    public SearchComponent<T> setCandidateUIProvider(UIElementProvider<T> candidateUIProvider) {
        this.candidateUIProvider = candidateUIProvider;
        refreshDialog();
        setSelected(this.value, false, true);
        return this;
    }

    public SearchComponent<T> setSearchUI(ISearchUI<T> searchUI) {
        this.searchUI = searchUI;
        this.searchEngine.dispose();
        this.searchEngine = new SearchEngine<>(searchUI, this::onResultFound);
        return this;
    }

    private void onResultFound(T t) {
        candidates.add(t);
        isCandidatesDirty.set(true);
    }

    public SearchComponent<T> setSearchOnServer(Class<T[]> clazz) {
        this.searchOnServer = true;
        this.searchEvent = addRPCEvent(RPCEventBuilder.simple(String.class, clazz, word -> {
            var result = new ArrayList<T>();
            searchUI.search(word, result::add);
            return result.toArray((T[]) Array.newInstance(clazz.getComponentType(), result.size()));
        }));
        return this;
    }

    @Override
    public void screenTick() {
        super.screenTick();
        updateCandidatesUI();
        // Close the dropdown if the component moved on screen since it was opened (e.g. an ancestor
        // ScrollerView scrolled). The dialog is anchored to root and isn't clipped by the scroller, so
        // rather than let it float detached we dismiss it. Scrolling inside the dropdown's own list does
        // not move the component, so it stays open then.
        if (isOpen() && (Math.abs(getPositionX() - dialogAnchorX) > 0.5f || Math.abs(getPositionY() - dialogAnchorY) > 0.5f)) {
            hide();
        }
    }

    protected void onSearchWordChanged(String word) {
        candidates.clear();
        scrollerView.scrollToTop();
        marked = word.isBlank() ? -1 : 0;
        confirms = false;
        isCandidatesDirty.set(true);
        if (searchOnServer) {
            if (searchEvent != null) {
                searchEvent.<T[]>send(values -> {
                    candidates.addAll(Arrays.asList(values));
                    isCandidatesDirty.set(true);
                }, word);
            }
        } else {
            searchEngine.searchWord(word);
        }
    }

    protected void updateCandidatesUI() {
        boolean searches = searchEngine.isSearching();
        if (isCandidatesDirty.compareAndSet(true, false)) {
            refreshDialog();
        }
        if (confirms && !searches) confirm();
    }

    protected void onKeyDown(UIEvent event) {
        if (!isOpen()) return;
        switch (event.keyCode) {
            case GLFW.GLFW_KEY_DOWN -> mark(marked + 1);
            case GLFW.GLFW_KEY_UP -> mark(marked - 1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (marked < 0) return;
                confirms = true;
                updateCandidatesUI();
            }
            default -> {
                return;
            }
        }
        event.stopPropagation();
    }

    private void mark(int index) {
        if (shown.isEmpty()) return;
        var before = marked;
        marked = Math.clamp(index, 0, shown.size() - 1);
        if (scrollerView.isDisplayed()) scrollerView.scrollToItem(marked);
        if (before >= 0 && before < shown.size()) updateButton(shown.get(before));
        updateButton(shown.get(marked));
    }

    private void confirm() {
        confirms = false;
        if (marked < 0 || marked >= shown.size()) return;
        setSelected(shown.get(marked));
        if (searchStyle.closeAfterSelect()) hide();
    }

    private void updateButton(@Nullable T candidate) {
        var button = candidateButtons.get(candidate);
        if (button == null) return;
        boolean stands = Objects.equals(candidate, value) || marked >= 0 && marked < shown.size() && Objects.equals(candidate, shown.get(marked));
        button.buttonStyle(style -> style.baseTexture(stands && searchStyle.showOverlay() ? ColorPattern.T_GRAY.rectTexture() : IGuiTexture.EMPTY));
    }

    protected void refreshDialog() {
        var candidates = new ArrayList<>(this.candidates);
        shown = candidates;
        candidateButtons.clear();
        listView.clearAllChildren();
        scrollerView.setItems(List.of());
        if (candidates.size() <= searchStyle.maxItemCount()) {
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
            scrollerView.setItems(candidates);
            var room = getModularUI() == null ? 120 : Popup.roomBeside(this);
            var given = searchStyle.scrollerViewHeight();
            var height = Math.max(20, Math.min(room, given > 0 ? given : scrollerView.getTotalVirtualHeight() + 4));
            scrollerView.layout(layout -> layout.height(height));
            scrollerView.refreshVisibleItems(0, height);
        }
    }

    private UIElement createItemUI(T candidate) {
        var candidateUI = new UIElement().layout(layout -> layout.widthPercent(100));
        var overlayButton = new Button();
        overlayButton.buttonStyle(style -> style
                        .hoverTexture(searchStyle.showOverlay() ? ColorPattern.T_GRAY.rectTexture() : IGuiTexture.EMPTY)
                        .pressedTexture(searchStyle.showOverlay() ? ColorPattern.T_GRAY.rectTexture() : IGuiTexture.EMPTY))
                .setOnClick(e -> {
                    setSelected(candidate);
                    if (searchStyle.closeAfterSelect()) {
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
        updateButton(candidate);
        return candidateUI;
    }

    public SearchComponent<T> setSelected(T value) {
        return setSelected(value, true);
    }

    public SearchComponent<T> setSelected(T value, boolean notify) {
        return setSelected(value, notify, false);
    }

    private SearchComponent<T> setSelected(@Nullable T value, boolean notify, boolean force) {
        if (!force && this.value == value) return this;
        return setValue(value, notify);
    }

    @Override
    public SearchComponent<T> setValue(@Nullable T value, boolean notify) {
        var before = this.value;
        this.value = value;
        updateButton(before);
        updateButton(value);

        // update preview
        this.preview.clearAllChildren();
        if (value != null) {
            var candidateUI = candidateUIProvider.apply(value);
            Style.defaultPipeline(candidateUI.getLayout(), layout -> layout.maxWidthPercent(100));
            this.preview.addChild(candidateUI);
        }
        // ⚠️ Only notifies when the CALLER is notifying. The text field's value listener is what
        // drives the search, and SearchEngine drops the results of any search that is no longer the
        // current one — so a display sync that notified (a passive update from the value's supplier,
        // of which there is one per tick when a configurator forces updates) silently superseded
        // whatever search was in flight and left the dropdown holding that one entry, or nothing.
        textField.setText(value == null ? "" : searchUI.resultText(value), notify);

        // notify
        if (notify) {
            notifyListeners();
            searchUI.onResultSelected(value);
        }
        return this;
    }

    public SearchComponent<T> setOnValueChanged(Consumer<T> onValueChanged) {
        registerValueListener(onValueChanged);
        return this;
    }

    protected void onScrollViewLayoutChanged(UIEvent event) {

    }

    private boolean shouldKeepDialogOpenOnTextFieldBlur(UIEvent event) {
        if (event.relatedTarget != null && dialog.isAncestorOf(event.relatedTarget)) {
            return true;
        }

        var mui = getModularUI();
        if (mui == null || !isOpen() || !dialog.isMouseOver(mui.getLastMouseDownX(), mui.getLastMouseDownY())) {
            return false;
        }
        if (mui.getLastMouseDownButton() == 0) {
            return true;
        }
        hideAfterDialogTick();
        return true;
    }

    private void hideAfterDialogTick() {
        var generation = ++delayedHideGeneration;
        dialog.addEventListener(UIEvents.TICK, event -> {
            dialog.removeEventListener(UIEvents.TICK, event.currentListener);
            if (generation == delayedHideGeneration && isOpen() && !textField.isFocused()) {
                hide();
            }
        });
    }

    public SearchComponent<T> searchStyle(Consumer<SearchStyle> style) {
        style.accept(searchStyle);
        return this;
    }

    protected void onSearchStyleChanged() {
        refreshDialog();
        setSelected(this.value, false, true);
    }

    /// Logic
    public boolean isOpen() {
        return this.dialog.getParent() != null;
    }

    protected void updateDialogPosition() {
        var mui = getModularUI();
        if (mui != null) {
            Popup.dropDown(dialog, this, 80);
            this.dialogAnchorX = getPositionX();
            this.dialogAnchorY = getPositionY();
        }
    }

    /**
     * Opens the dropdown <b>on the whole catalogue</b>, with the chosen value's text selected.
     *
     * <p>⚠️ The search is driven by the text field's value listener and by nothing else, so a box
     * that has just been opened has never searched: its dialog holds whatever the last query left,
     * which — because {@link #hide} writes the chosen value back into the field, and that write
     * searches — is the single entry matching the value already chosen. On a fresh box it is nothing
     * at all. Either way what the author sees is an empty or one-line dropdown on a list of
     * hundreds, and the only way out is to type a character; that is what was reported.
     *
     * <p>Nothing here touches the <b>value</b>, and the text is left as it was: selecting it is what
     * makes the first keystroke replace the old name instead of appending to it, which is how every
     * other type-to-filter box behaves. Closing without picking anything restores the text
     * ({@link #hide}), so opening a box to see what there is costs the author nothing.
     */
    public void show() {
        if (this.isOpen()) {
            return;
        }
        delayedHideGeneration++;
        var mui = getModularUI();
        if (mui != null) {
            var root = mui.ui.rootElement;
            root.addChild(dialog);
            updateDialogPosition();
        }
        preview.setDisplay(false);
        textField.setDisplay(true);
        textField.setSelection(0, textField.getValue().length());
        onSearchWordChanged("");
    }

    public void hide() {
        delayedHideGeneration++;
        var parent = this.dialog.getParent();
        if (parent != null) {
            parent.removeChild(this.dialog);
        }
        textField.setText(value == null ? "" : searchUI.resultText(value));
        preview.setDisplay(true);
        // before it is hidden: whoever had the focus gets it back
        popup.closed();
        textField.setDisplay(false);
    }

    public interface ISearchUI<T> extends ISearch<T> {
        class Empty<T> implements ISearchUI<T> {
            @Override
            public String resultText(T value) {
                return value.toString();
            }

            @Override
            public void onResultSelected(@Nullable T value) {}

            @Override
            public void search(String word, IResultHandler<T> find) {}
        }

        Empty EMPTY = new Empty<>();

        static <T> ISearchUI<T> empty() {
            return EMPTY;
        }

        /**
         * Displays the result representation of a given value of type {@code T}.
         * This method is used to convert an object into its string representation
         * for display purposes in the UI.
         *
         * @param value the object of type {@code T} whose result representation is to be displayed.
         * @return a {@code String} representation of the given object.
         */
        String resultText(T value);

        /**
         * Invoked when a result is selected from the search or selection process.
         *
         * @param value the selected result of type {@code T}, or {@code null} if no result is selected*/
        void onResultSelected(@Nullable T value);
    }

    /// Editor Support
    // TODO add supports for editor quick actions
//    public enum EditorMode {
//        BLOCK,
//        ITEM,
//        FLUID,
//        ITEM_STACK,
//        FLUID_STACK,
//        BIOME,
//        ENTITY_TYPE,
//        POTION,
//    }

    @LDLRegisterClient(name = "search_component", registry = "ldlib2:ui_element_renderer")
    public static final class SearchComponentRenderer extends DelegatingUIElementRenderer<SearchComponent<?>, SearchComponentRenderer> {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Class<SearchComponent<?>> type() {
            return (Class<SearchComponent<?>>) (Class) SearchComponent.class;
        }

        @Override
        public void drawBackgroundOverlay(SearchComponent<?> searchComponent, IGUIContext context) {
            if (!(context instanceof GUIContext guiContext)) {
                drawParentBackgroundOverlay(searchComponent, context);
                return;
            }
            if (searchComponent.isSelfOrChildHover() || searchComponent.textField.isFocused()) {
                guiContext.drawTexture(searchComponent.getSearchStyle().focusOverlay(),
                        searchComponent.getPositionX(), searchComponent.getPositionY(),
                        searchComponent.getSizeWidth(), searchComponent.getSizeHeight());
            }
            drawParentBackgroundOverlay(searchComponent, context);
        }
    }
}
