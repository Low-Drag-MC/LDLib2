package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.Style;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Consumer;

@ParametersAreNonnullByDefault
@Accessors(chain = true)
@KJSBindings
@LDLRegister(name = "scroller-view", group = "container", registry = "ldlib2:ui_element")
public class ScrollerView extends UIElement {
    @Configurable(name = "ScrollerViewStyle")
    public class ScrollerViewStyle extends Style {
        private static final Property<?>[] PROPERTIES = new Property[] {
                PropertyRegistry.SCROLLER_VIEW_MARGIN,
                PropertyRegistry.SCROLLER_VIEW_MODE,
                PropertyRegistry.SCROLLER_VERTICAL_DISPLAY,
                PropertyRegistry.SCROLLER_HORIZONTAL_DISPLAY,
                PropertyRegistry.ADAPTIVE_WIDTH,
                PropertyRegistry.ADAPTIVE_HEIGHT,
                PropertyRegistry.MIN_SCROLL_PIXEL,
                PropertyRegistry.MAX_SCROLL_PIXEL,
        };

        public ScrollerViewStyle() {
            super(ScrollerView.this);
        }

        public static void init() {
            PropertyRegistry.SCROLLER_VIEW_MARGIN.addListener(ScrollerViewStyle::onPropertyChanged);
            PropertyRegistry.SCROLLER_VIEW_MODE.addListener(ScrollerViewStyle::onPropertyChanged);
            PropertyRegistry.SCROLLER_VERTICAL_DISPLAY.addListener(ScrollerViewStyle::onPropertyChanged);
            PropertyRegistry.SCROLLER_HORIZONTAL_DISPLAY.addListener(ScrollerViewStyle::onPropertyChanged);
            PropertyRegistry.ADAPTIVE_WIDTH.addListener(ScrollerViewStyle::onPropertyChanged);
            PropertyRegistry.ADAPTIVE_HEIGHT.addListener(ScrollerViewStyle::onPropertyChanged);
        }

        private static <T> void onPropertyChanged(UIElement element, Property<T> property, @Nullable T oldValue, @Nullable T newValue) {
            if (element instanceof ScrollerView scrollerView) {
                scrollerView.updateScrollers();
            }
        }

        @Override
        protected Property<?>[] getProperties() {
            return PROPERTIES;
        }

        public float scrollerViewMargin() {
            return getValueSave(PropertyRegistry.SCROLLER_VIEW_MARGIN);
        }

        public ScrollerViewStyle scrollerViewStyle(float scrollerViewMargin) {
            set(PropertyRegistry.SCROLLER_VIEW_MARGIN, scrollerViewMargin);
            return this;
        }

        public ScrollerMode mode() {
            return getValueSave(PropertyRegistry.SCROLLER_VIEW_MODE);
        }

        public ScrollerViewStyle mode(ScrollerMode mode) {
            set(PropertyRegistry.SCROLLER_VIEW_MODE, mode);
            return this;
        }

        public ScrollDisplay verticalScrollDisplay() {
            return getValueSave(PropertyRegistry.SCROLLER_VERTICAL_DISPLAY);
        }

        public ScrollerViewStyle verticalScrollDisplay(ScrollDisplay display) {
            set(PropertyRegistry.SCROLLER_VERTICAL_DISPLAY, display);
            return this;
        }

        public ScrollDisplay horizontalScrollDisplay() {
            return getValueSave(PropertyRegistry.SCROLLER_HORIZONTAL_DISPLAY);
        }

        public ScrollerViewStyle horizontalScrollDisplay(ScrollDisplay display) {
            set(PropertyRegistry.SCROLLER_HORIZONTAL_DISPLAY, display);
            return this;
        }

        public boolean adaptiveWidth() {
            return getValueSave(PropertyRegistry.ADAPTIVE_WIDTH);
        }

        public ScrollerViewStyle adaptiveWidth(boolean adaptiveWidth) {
            set(PropertyRegistry.ADAPTIVE_WIDTH, adaptiveWidth);
            return this;
        }

        public boolean adaptiveHeight() {
            return getValueSave(PropertyRegistry.ADAPTIVE_HEIGHT);
        }

        public ScrollerViewStyle adaptiveHeight(boolean adaptiveHeight) {
            set(PropertyRegistry.ADAPTIVE_HEIGHT, adaptiveHeight);
            return this;
        }

        public float minScrollPixel() {
            return getValueSave(PropertyRegistry.MIN_SCROLL_PIXEL);
        }

        public ScrollerViewStyle minScrollPixel(float minScrollPixel) {
            set(PropertyRegistry.MIN_SCROLL_PIXEL, minScrollPixel);
            return this;
        }

        public float maxScrollPixel() {
            return getValueSave(PropertyRegistry.MAX_SCROLL_PIXEL);
        }

        public ScrollerViewStyle maxScrollPixel(float maxScrollPixel) {
            set(PropertyRegistry.MAX_SCROLL_PIXEL, maxScrollPixel);
            return this;
        }
    }

    public final UIElement verticalContainer;
    public final UIElement viewPort;
    public final UIElement viewContainer;
    public final Scroller horizontalScroller;
    public final Scroller verticalScroller;

    @Getter
    private final ScrollerViewStyle scrollerViewStyle = new ScrollerViewStyle();
    // runtime
    private float lastPortWidth = 0, lastContainerWidth = 0;
    private float lastPortHeight = 0, lastContainerHeight = 0;
    private float lastHorizontalBarHeight = 0, lastVerticalBarWidth = 0;

    public ScrollerView() {
        this.verticalContainer = new UIElement().addClass("__scroller_view_vertical-container__");
        this.viewPort = new UIElement().addClass("__scroller_view_view-port__");
        this.viewContainer = new UIElement().addClass("__scroller_view_view-container__");
        this.horizontalScroller = new Scroller.Horizontal().setRange(0, 1f).setClampNormalizedValue(this::horizontalClamp);
        this.verticalScroller = new Scroller.Vertical().setRange(0, 1f).setClampNormalizedValue(this::verticalClamp);
        this.horizontalScroller.addClass("__scroller_view_horizontal-scroller__");
        this.verticalScroller.addClass("__scroller_view_vertical-scroller__");
        this.addEventListener(UIEvents.MOUSE_WHEEL, UIEvent::stopPropagation);

        verticalContainer.layout(layout -> {
            layout.flex(1);
            layout.flexDirection(FlexDirection.ROW);
        }).addChildren(viewPort, verticalScroller);

        viewPort.layout(layout -> {
            layout.flex(1);
            layout.paddingAll(5);
        }).setOverflowVisible(false).style(style -> style.backgroundTexture(Sprites.BORDER));
        viewPort.addEventListener(UIEvents.MOUSE_WHEEL, this::onScrollWheel);
        viewPort.addChild(new UIElement() // we wrap the view container in a new element
                        .layout(layout -> layout.flex(1))
                        .addChild(viewContainer));
        viewPort.addEventListener(UIEvents.LAYOUT_CHANGED, this::onViewPortLayoutChanged);

        viewContainer.addEventListener(UIEvents.LAYOUT_CHANGED, this::onContainerLayoutChanged);

        // scroller
        verticalScroller.setOnValueChanged(this::onVerticalScroll);
        horizontalScroller.setOnValueChanged(this::onHorizontalScroll);
        addChildren(verticalContainer, horizontalScroller);
        internalSetup();
    }

    /// events
    protected void onHorizontalScroll(float value) {
        viewContainer.layout(layout -> {
            layout.left(-value * Math.max(0, getContainerWidth() - viewPort.getContentWidth()));
        });
    }

    protected void onVerticalScroll(float value) {
        viewContainer.layout(layout -> {
            layout.top(-value * Math.max(0, getContainerHeight() - viewPort.getContentHeight()));
        });
    }

    /**
     * Routes the wheel to whichever scroller it belongs to, with shift swapping the two axes.
     *
     * <p>Almost no mouse has a horizontal wheel, so without the swap the only way to move a
     * both-directions view sideways is to drag its scroll bar — and shift is what every desktop
     * application uses for this.
     *
     * <p>Only in {@link ScrollerMode#BOTH}. A horizontal-only view already takes the ordinary wheel,
     * and a vertical-only one has nothing to swap onto: honouring shift there would turn shift+wheel
     * from "scroll this list" into "do nothing", which is a regression rather than a feature.
     */
    protected void onScrollWheel(UIEvent event) {
        switch (scrollerViewStyle.mode()) {
            case VERTICAL -> verticalScroller.scrollByWheel(event.deltaY);
            // Through the scroller's own handler, so its "fall back to the vertical wheel" rule stays
            // in the one place that owns it.
            case HORIZONTAL -> horizontalScroller.onScrollWheel(event);
            case BOTH -> {
                var swapped = event.isShiftDown();
                verticalScroller.scrollByWheel(swapped ? event.deltaX : event.deltaY);
                horizontalScroller.scrollByWheel(swapped ? event.deltaY : event.deltaX);
            }
        }
    }

    protected float horizontalClamp(float normalizedValue) {
        var containerWidth = getContainerWidth() - viewPort.getContentWidth();
        return scrollClamp(normalizedValue, scrollerViewStyle.minScrollPixel() / containerWidth, scrollerViewStyle.maxScrollPixel() / containerWidth);
    }

    protected float verticalClamp(float normalizedValue) {
        var containerHeight = getContainerHeight() - viewPort.getContentHeight();
        return scrollClamp(normalizedValue, scrollerViewStyle.minScrollPixel() / containerHeight, scrollerViewStyle.maxScrollPixel() / containerHeight);
    }

    /**
     * Clamps the magnitude to {@code [min, max]}, keeping the sign. Unlike {@link Math#clamp} it tolerates the reversed
     * or NaN bounds that content no bigger than the view gives.
     */
    static float scrollClamp(float normalizedValue, float min, float max) {
        float magnitude = Math.abs(normalizedValue);
        magnitude = magnitude < min ? min : Math.min(magnitude, max);
        return magnitude * (normalizedValue > 0 ? 1 : -1);
    }

    protected void onViewPortLayoutChanged(UIEvent event) {
        updateScrollers();
    }

    protected void onContainerLayoutChanged(UIEvent event) {
        updateScrollers();
    }

    public float getContainerWidth() {
        // cause we are using a flexbox, the width of the view container is not the same as the width of the view port
        // so we need to calculate the width ourselves
        var width = viewContainer.getSizeWidth();
        for (UIElement child : viewContainer.getChildren()) {
            if (child.isDisplayed()) {
                width = Math.max(width, child.getSizeWidth() + child.getTaffyLayout().location().x);
            }
        }
        return width;
    }

    public float getContainerHeight() {
        var height = viewContainer.getSizeHeight();
        for (UIElement child : viewContainer.getChildren()) {
            if (child.isDisplayed()) {
                height = Math.max(height, child.getSizeHeight() + child.getTaffyLayout().location().y);
            }
        }
        return height;
    }

    private void updateScrollers() {
        if (!isDisplayed()) return;   // avoid adaptive broken
        // Ancestor display:none (or first frame before layout) leaves our own size at 0x0.
        // Reverse-deriving chrome from getSizeHeight() - viewPort.getContentHeight() would
        // collapse to 0 and bake a zero-chrome important override into our height/width.
        // Only one axis at 0 is a laid-out scroller that is simply empty along it — a tab strip
        // created before its first tab — and padding is a floor on size, so its chrome really is 0.
        if (getSizeWidth() <= 0 && getSizeHeight() <= 0) return;
        var lastContainerWidth = getContainerWidth();
        var lastContainerHeight = getContainerHeight();
        var mode = scrollerViewStyle.mode();
        var showHorizontal = false;
        var showVertical = false;
        if (mode == ScrollerMode.HORIZONTAL || mode == ScrollerMode.BOTH) {
            // cause we are using a flexbox, the width of the view container is not the same as the width of the view port
            // so we need to calculate the width ourselves
            var vp = Math.min(1, viewPort.getContentWidth() / lastContainerWidth);
            horizontalScroller.setScrollBarSize(vp * 100);
            showHorizontal = (scrollerViewStyle.horizontalScrollDisplay() == ScrollDisplay.AUTO && vp < 1) || scrollerViewStyle.horizontalScrollDisplay() == ScrollDisplay.ALWAYS;
        }
        horizontalScroller.setDisplay(showHorizontal);

        if (mode == ScrollerMode.VERTICAL || mode == ScrollerMode.BOTH) {
            var hp = Math.min(1, viewPort.getContentHeight() / lastContainerHeight);
            verticalScroller.setScrollBarSize(hp * 100);
            showVertical = (scrollerViewStyle.verticalScrollDisplay() == ScrollDisplay.AUTO && hp < 1) || scrollerViewStyle.verticalScrollDisplay() == ScrollDisplay.ALWAYS;
        }
        verticalScroller.setDisplay(showVertical);

        if (horizontalScroller.getTaffyStyle().style.display == TaffyDisplay.FLEX) {
            horizontalScroller.layout(layout -> Style.importantPipeline(layout, l ->
                    l.marginRight(verticalScroller.isDisplayed() ? scrollerViewStyle.scrollerViewMargin() : 0)));
        }

        var reloadValue = false;
        var lastPortWidth = viewPort.getSizeWidth();
        var lastPortHeight = viewPort.getSizeHeight();
        if (lastPortWidth != this.lastPortWidth || lastPortHeight != this.lastPortHeight) {
            this.lastPortWidth = lastPortWidth;
            this.lastPortHeight = lastPortHeight;
            reloadValue = true;
        }
        // The sizes at hand are from before the scroll bars were shown or hidden above: a bar hidden just now
        // still has its place in them, and one shown just now gets its place in the next layout. isDisplayed()
        // is no help either, it only changes with the next style pass.
        var laidOutBarHeight = horizontalScroller.getSizeHeight() + horizontalScroller.getMarginTop() + horizontalScroller.getMarginBottom();
        var laidOutBarWidth = verticalScroller.getSizeWidth() + verticalScroller.getMarginLeft() + verticalScroller.getMarginRight();
        var barHeight = showHorizontal ? laidOutBarHeight : 0;
        var barWidth = showVertical ? laidOutBarWidth : 0;
        var containerChanged = lastContainerWidth != this.lastContainerWidth || lastContainerHeight != this.lastContainerHeight;
        if (containerChanged || barHeight != lastHorizontalBarHeight || barWidth != lastVerticalBarWidth) {
            this.lastContainerWidth = lastContainerWidth;
            this.lastContainerHeight = lastContainerHeight;
            this.lastHorizontalBarHeight = barHeight;
            this.lastVerticalBarWidth = barWidth;
            reloadValue |= containerChanged;
            if (scrollerViewStyle.adaptiveWidth()) {
                var chrome = getSizeWidth() - viewPort.getContentWidth() - (laidOutBarWidth - barWidth);
                Style.importantPipeline(getLayout(), layout -> layout.width(lastContainerWidth + chrome));
            }
            if (scrollerViewStyle.adaptiveHeight()) {
                var chrome = getSizeHeight() - viewPort.getContentHeight() - (laidOutBarHeight - barHeight);
                Style.importantPipeline(getLayout(), layout -> layout.height(lastContainerHeight + chrome));
            }
        }
        if (reloadValue) {
            onHorizontalScroll(horizontalScroller.value);
            onVerticalScroll(verticalScroller.value);
        }
    }

    /// data
    public ScrollerView scrollerStyle(Consumer<ScrollerViewStyle> style) {
        style.accept(scrollerViewStyle);
        return this;
    }

    /// structure
    public ScrollerView viewContainer(Consumer<UIElement> view) {
        view.accept(viewContainer);
        return this;
    }

    public ScrollerView viewPort(Consumer<UIElement> view) {
        view.accept(viewPort);
        return this;
    }

    public ScrollerView verticalContainer(Consumer<UIElement> view) {
        view.accept(verticalContainer);
        return this;
    }

    public ScrollerView horizontalScroller(Consumer<Scroller> view) {
        view.accept(horizontalScroller);
        return this;
    }

    public ScrollerView verticalScroller(Consumer<Scroller> view) {
        view.accept(verticalScroller);
        return this;
    }

    public boolean hasScrollViewChild(UIElement child) {
        return viewContainer.hasChild(child);
    }

    /**
     * Scrolls the view to make the given element visible: a scroll view child, or an element anywhere inside one — a
     * row of a list a scroll view child lays out, say.
     * It scrolls as little as possible, so nothing happens if the element is already fully visible.
     *
     * @param child the child added by {@link #addScrollViewChild(UIElement)}, or an element inside one
     * @return false if the given element is not in a scroll view child, or if the layout has not been computed yet.
     *         In the latter case, you may want to retry after the layout is updated.
     */
    public boolean scrollToChild(@Nullable UIElement child) {
        if (child == null) return false;
        // the layout is not available yet, e.g. the scroller view has not been displayed for a frame, or the child
        // was just made and has not been laid out: where it is would read as the top.
        if (viewPort.getContentWidth() <= 0 || viewPort.getContentHeight() <= 0) return false;
        if (child.getSizeWidth() <= 0 && child.getSizeHeight() <= 0) return false;
        // where it is in the view container: each element's location is within its parent's
        float x = 0, y = 0;
        var at = child;
        while (at != null && !hasScrollViewChild(at)) {
            var location = at.getTaffyLayout().location();
            x += location.x;
            y += location.y;
            at = at.getParent();
        }
        if (at == null) return false;
        var location = at.getTaffyLayout().location();
        x += location.x;
        y += location.y;
        var mode = scrollerViewStyle.mode();
        if (mode == ScrollerMode.VERTICAL || mode == ScrollerMode.BOTH) {
            scrollAxisToChild(verticalScroller, y, child.getSizeHeight(), viewPort.getContentHeight(), getContainerHeight());
        }
        if (mode == ScrollerMode.HORIZONTAL || mode == ScrollerMode.BOTH) {
            scrollAxisToChild(horizontalScroller, x, child.getSizeWidth(), viewPort.getContentWidth(), getContainerWidth());
        }
        return true;
    }

    /**
     * Same as {@link #scrollToChild(UIElement)}, but if the layout is not available yet, e.g. the child was just
     * added, it retries as soon as the layout is updated.
     */
    public void scrollToChildDelayed(@Nullable UIElement child) {
        if (child == null || scrollToChild(child)) return;
        // the child's own: one inside a scroll view child is laid out with no change to the view container
        child.addEventListener(UIEvents.LAYOUT_CHANGED, event -> {
            event.currentElement.removeEventListener(UIEvents.LAYOUT_CHANGED, event.currentListener);
            scrollToChild(child);
        });
    }

    private static void scrollAxisToChild(Scroller scroller, float childOffset, float childSize, float portSize, float containerSize) {
        var range = containerSize - portSize;
        if (range <= 0) return; // the whole container fits into the view port, nothing to scroll
        var scrolled = scroller.getNormalizedValue() * range;
        if (Float.isNaN(scrolled)) scrolled = 0;
        var target = scrolled;
        // before the view port, or bigger than it — a row as wide as a list wider than its view: its start shown
        if (childOffset < scrolled || childSize > portSize) {
            target = childOffset;
        } else if (childOffset + childSize > scrolled + portSize) { // the child is after the view port
            target = childOffset + childSize - portSize;
        }
        scroller.setNormalizedValue(Math.clamp(target, 0, range) / range);
    }

    public ScrollerView addScrollViewChildAt(@Nullable UIElement child, int index) {
        viewContainer.addChildAt(child, index);
        return this;
    }

    public ScrollerView addScrollViewChild(@Nullable UIElement child) {
        viewContainer.addChild(child);
        return this;
    }

    public ScrollerView addScrollViewChildren(UIElement... children) {
        viewContainer.addChildren(children);
        return this;
    }

    public boolean removeScrollViewChild(@Nullable UIElement child) {
        return viewContainer.removeChild(child);
    }

    public void clearAllScrollViewChildren() {
        viewContainer.clearAllChildren();
    }

    @Override
    public UIElement getContentHost() {
        return viewContainer;
    }

    @Override
    public void addEditorChild(UIElement child, int index) {
        if (index == -1) {
            addScrollViewChild(child);
        } else {
            addScrollViewChildAt(child, index);
        }
    }
}
