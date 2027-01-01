package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.Popup;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The frame of a floating editor popup (the curve and gradient editors): a header to drag it by, resizing from
 * its edges and corners, kept inside the screen, and opened where and as large as that kind of popup was last
 * left. Sizes persist across sessions in {@link DialogSizeStore}; positions last for the session.
 */
public final class PopupFrame {
    /** Width (px) of the band along the popup's border that resizes it. */
    public static final float EDGE = 3;
    /** Height of the header's title line. */
    public static final float HEADER = 10;
    private static final Map<String, Vector2f> POSITIONS = new HashMap<>();
    private static final Set<WindowDragHelper.ResizeHandle> ALL_HANDLES = EnumSet.allOf(WindowDragHelper.ResizeHandle.class);
    private static final Set<WindowDragHelper.ResizeHandle> BELOW_TOP = EnumSet.complementOf(EnumSet.of(
            WindowDragHelper.ResizeHandle.TOP, WindowDragHelper.ResizeHandle.TOP_LEFT, WindowDragHelper.ResizeHandle.TOP_RIGHT));

    /** The row such a popup belongs to. A view that makes its rows anew opens it again on the one that takes its place. */
    public interface Owner {
        PopupFrame getPopupFrame();

        void show();
    }

    public final UIElement popup;
    public final UIElement header;
    public final Label title;
    private final String key;
    private final float minWidth, minHeight;
    /** The content decides the height (gradients): the size the user drags to is the least it gets. */
    private final boolean contentHeight;
    @Nullable
    private Object drag;
    @Nullable
    private Popup handle;
    private float height;

    private record Move(float left, float top) {
    }

    private record Resize(WindowDragHelper.DragResize start) {
    }

    /**
     * @param key           what the size and position are remembered by, one per kind of popup
     * @param title         translation key of the header text
     * @param contentHeight true when the content sizes the popup's height and the user's height is only a minimum
     */
    public PopupFrame(UIElement popup, String key, String title, float minWidth, float minHeight, boolean contentHeight) {
        this.popup = popup;
        this.key = key;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
        this.contentHeight = contentHeight;

        this.title = new Label();
        this.title.textStyle(style -> style.textAlignVertical(Vertical.CENTER).adaptiveWidth(true)).setText(title);
        this.title.layout(layout -> layout.height(HEADER));
        this.title.addClass("__popup-frame_title__").moveInlineAsDefault();
        // over the popup's top padding, so the content keeps its own flow whatever its direction
        this.header = new UIElement().addClass("__popup-frame_header__");
        this.header.layout(layout -> {
            layout.positionType(TaffyPosition.ABSOLUTE);
            layout.left(0);
            layout.top(0);
            layout.widthPercent(100);
            layout.height(HEADER + 2);
            layout.paddingLeft(4);
            layout.paddingTop(2);
            layout.flexDirection(FlexDirection.ROW);
        }).style(style -> style.tooltips("ldlib.gui.popup.drag_hint")).addChild(this.title).moveInlineAsDefault();
        popup.addChildAt(header, 0);
        popup.layout(layout -> layout.paddingTop(HEADER + 4));
        popup.style(style -> style.overlayTexture(this::drawResizeCue));

        header.addEventListener(UIEvents.MOUSE_DOWN, this::onHeaderDown);
        header.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onDragUpdate);
        header.addEventListener(UIEvents.DRAG_END, e -> endDrag());
        popup.addEventListener(UIEvents.MOUSE_DOWN, this::onEdgeDown, true);
        popup.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onDragUpdate);
        popup.addEventListener(UIEvents.DRAG_END, e -> endDrag());
        popup.addEventListener(UIEvents.LAYOUT_CHANGED, e -> {
            if (e.target == popup) fitToScreen();
        });
    }

    /**
     * Adds the popup to {@code root}, where and as large as this kind was last left, or below {@code anchor}
     * with the default size the first time. A press on the anchor closes it again if whatever opened it does so.
     */
    public void open(UIElement root, UIElement anchor, float defaultWidth, float defaultHeight) {
        if (handle != null) handle.toggledBy(anchor);
        var size = DialogSizeStore.get(key);
        var width = size != null ? size.x : defaultWidth;
        var height = size != null ? size.y : defaultHeight;
        var position = POSITIONS.get(key);
        var below = root.worldToLocalLayoutOffset(anchor.localToWorld(new Vector2f(anchor.getPositionX(), anchor.getPositionY() + anchor.getSizeHeight() + 1)));
        var left = position != null ? position.x : below.x;
        var top = position != null ? position.y : below.y;
        popup.layout(layout -> {
            layout.positionType(TaffyPosition.ABSOLUTE);
            layout.maxWidthAuto();
            layout.maxHeightAuto();
        });
        apply(left, top, Math.max(minWidth, width), Math.max(minHeight, height));
        root.addChild(popup);
    }

    public boolean isOpen() {
        return popup.getParent() != null;
    }

    /** Closes it by Esc and by a click beside it, unless {@code keepOpen}. */
    public PopupFrame closeOnBlur(BooleanSupplier keepOpen, Runnable close) {
        handle = Popup.of(popup, () -> {
            if (!keepOpen.getAsBoolean()) close.run();
        });
        return this;
    }

    private void onHeaderDown(UIEvent e) {
        if (e.button != 0) return;
        drag = new Move(popup.getLayoutX(), popup.getLayoutY());
        header.startDrag(drag, Icons.MOVE).setDragTexture(-6, -6, 12, 12);
        e.stopPropagation();
    }

    private void onEdgeDown(UIEvent e) {
        if (e.button != 0) return;
        var edge = WindowDragHelper.detectResizeHandle(popup, e.x, e.y, EDGE, handles());
        if (edge == null) return;
        drag = new Resize(new WindowDragHelper.DragResize(popup.getLayoutX(), popup.getLayoutY(),
                popup.getSizeWidth(), popup.getSizeHeight(), edge));
        var icon = edge.icon;
        popup.startDrag(drag, icon).setDragTexture(-icon.spriteSize.width / 2f, -icon.spriteSize.height / 2f,
                icon.spriteSize.width, icon.spriteSize.height);
        e.stopPropagation();
    }

    private void onDragUpdate(UIEvent e) {
        if (e.dragHandler == null || e.dragHandler.draggingObject != drag || drag == null) return;
        var delta = popup.getLocalMouseNormal(e.x - e.dragStartX, e.y - e.dragStartY);
        if (drag instanceof Move(var left, var top)) {
            apply(left + delta.x, top + delta.y, popup.getSizeWidth(), requestedHeight());
        } else if (drag instanceof Resize(var start)) {
            var rect = WindowDragHelper.computeResizeRect(start, delta.x, delta.y,
                    new Vector2f(minWidth, minHeight), new Vector2f(Float.MAX_VALUE));
            // dragged by a side, the content is still what sets the height
            apply(rect.x, rect.y, rect.z, contentHeight && rect.w == start.startH() ? height : rect.w);
        }
        e.stopPropagation();
    }

    private void endDrag() {
        if (drag == null) return;
        var resized = drag instanceof Resize;
        drag = null;
        // closed while it was dragged
        if (popup.getModularUI() == null) return;
        POSITIONS.put(key, new Vector2f(popup.getLayoutX(), popup.getLayoutY()));
        if (resized) DialogSizeStore.put(key, popup.getSizeWidth(), requestedHeight());
    }

    /** The height the user asked for: the laid-out one, or the minimum a content-sized popup was given. */
    private float requestedHeight() {
        return contentHeight ? height : popup.getSizeHeight();
    }

    private void apply(float left, float top, float width, float height) {
        this.height = height;
        popup.layout(layout -> {
            layout.left(left);
            layout.top(top);
            layout.width(width);
            if (contentHeight) {
                layout.heightAuto();
                layout.minHeight(height);
            } else {
                layout.height(height);
            }
        });
    }

    private void fitToScreen() {
        var mui = popup.getModularUI();
        if (mui == null) return;
        if (popup.getSizeWidth() > mui.getScreenWidth() + 0.5f) {
            popup.layout(layout -> layout.width(Math.max(minWidth, mui.getScreenWidth())));
        }
        if (!contentHeight && popup.getSizeHeight() > mui.getScreenHeight() + 0.5f) {
            popup.layout(layout -> layout.height(Math.max(minHeight, mui.getScreenHeight())));
        }
        // one higher than the screen shows its top
        float dx = Math.clamp(popup.getPositionX(), 0, Math.max(0, mui.getScreenWidth() - popup.getSizeWidth())) - popup.getPositionX();
        float dy = Math.clamp(popup.getPositionY(), 0, Math.max(0, mui.getScreenHeight() - popup.getSizeHeight())) - popup.getPositionY();
        if (dx != 0 || dy != 0) popup.layout(layout -> layout.left(popup.getLayoutX() + dx).top(popup.getLayoutY() + dy));
    }

    /** A popup its content sizes cannot be shortened from the top: the drag would only move it. */
    private Set<WindowDragHelper.ResizeHandle> handles() {
        return contentHeight ? BELOW_TOP : ALL_HANDLES;
    }

    private void drawResizeCue(GuiGraphics graphics, float mouseX, float mouseY, float x, float y, float width, float height, float partialTicks) {
        if (drag != null || !popup.isHover()) return;
        var edge = WindowDragHelper.detectResizeHandle(popup, mouseX, mouseY, EDGE, handles());
        if (edge == null) return;
        var w = edge.icon.spriteSize.width;
        var h = edge.icon.spriteSize.height;
        edge.icon.draw(graphics, mouseX, mouseY, mouseX - w / 2f, mouseY - h / 2f, w, h, partialTicks);
    }
}
